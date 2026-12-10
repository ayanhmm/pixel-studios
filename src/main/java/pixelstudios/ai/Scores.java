package pixelstudios.ai;

import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Accuracy score: how well a picture, sound or video in the Catalog matches what it's meant to show (its name and
 * description), judged by a connection from Connections → Scoring. Kept on the item as {@code accuracy: [{by, by_name,
 * at, score?, output, sent: {title, description}}]}, newest first, at most 10.
 *
 * <ul>
 *   <li>A locally hosted scorer (role score): {@code POST /score} with JSON {kind: image | audio | video, title,
 *       description, text (title and description), file (its path on this Mac), mime} → JSON {score, scale?, details?,
 *       text?}; the studio keeps its whole answer as the output.</li>
 *   <li>A website or open API: the owner runs it in its own page (the page copies the title and description and opens
 *       it) and pastes what it said: {@code {via, output}}; a number in it is kept as the score.</li>
 * </ul>
 * Route: {@code POST /<images|audio|videos>/<id>/score {via, output?}}, outside the lock.
 */
public final class Scores {
    private Scores() {}

    static Map<String, Map<String, Object>> store(String kind) {
        return switch (kind) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; case "videos" -> Store.VIDEOS; default -> null; };
    }

    static Path recordPath(String kind, String id) {
        return (switch (kind) { case "images" -> Library.imageDir(); case "audio" -> Library.audioDir(); default -> Videos.dir(); }).resolve(id + ".json");
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(2).equals("score") || !q.method().equals("POST") || store(p.get(0)) == null) return null;
        String kind = p.get(0), id = p.get(1), via = U.str(q.body(), "via");
        Map<String, Object> item;
        synchronized (Store.LOCK) { item = store(kind).get(id); }
        if (item == null) return Resp.err(404, "Not found.");
        String title = U.str(item, "name"), description = U.str(item, "description");
        Map<String, Object> local = ModelRunner.entry(via), site = SiteData.allSites().get(via);
        String medium = kind.equals("images") ? "image" : kind.equals("audio") ? "audio" : "video";
        if (site != null && "scoring".equals(Config.siteKind(site)) && !Config.siteMedia(site).contains(medium))
            return Resp.err(400, U.str(site, "name") + " scores " + String.join(" and ", Config.siteMedia(site)) + ", not " + (medium.equals("image") ? "pictures" : medium.equals("audio") ? "sounds" : "videos") + ".");
        Map<String, Object> entry;
        if (local != null && U.str(local, "role").equals("score")) {
            Path file = Config.UD.resolve(U.str(item, "file"));
            String what = kind.equals("images") ? "image" : kind.equals("audio") ? "audio" : "video";
            Map<String, Object> ask = U.obj("kind", what, "title", title, "description", description, "text", (title + (description.isBlank() ? "" : ". " + description)).strip(),
                    "file", file.toString(), "mime", mime(file));
            try {
                byte[] r = ModelTests.callRole(via, "score", "/score", Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", 300);
                String text = new String(r, StandardCharsets.UTF_8).strip();
                Object parsed;
                try { parsed = Json.parse(text); } catch (RuntimeException e) { parsed = null; }
                Map<String, Object> m = parsed instanceof Map<?, ?> mm ? U.map(mm) : U.obj();
                entry = U.obj("by", via, "by_name", U.str(local, "name"), "at", U.stamp(), "output", U.cut(text, 4000));
                if (m.get("score") instanceof Number n) entry.put("score", n.doubleValue());
                else { Double n = firstNumber(text); if (n != null) entry.put("score", n); }
                if (m.get("scale") != null) entry.put("scale", U.str(m, "scale"));
            } catch (IllegalArgumentException e) {
                return Resp.err(400, e.getMessage());
            } catch (IOException e) {
                return Resp.err(502, "Scoring didn't work: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Resp.err(500, "Interrupted");
            }
        } else {
            if (site == null || !"scoring".equals(Config.siteKind(site))) return Resp.err(400, "Pick a connection from Connections → Scoring.");
            String output = U.str(q.body(), "output").strip();
            if (output.isEmpty()) return Resp.err(400, "Paste what " + U.str(site, "name") + " said (its score or answer).");
            entry = U.obj("by", via, "by_name", U.str(site, "name"), "at", U.stamp(), "output", U.cut(output, 4000));
            Double n = firstNumber(output);
            if (n != null) entry.put("score", n);
        }
        entry.put("sent", U.obj("title", title, "description", description));
        synchronized (Store.LOCK) {
            // Re-check under the lock (review 2026-12-08 #11): scoring can take minutes, and a deleted item mustn't be written back.
            if (store(kind).get(id) != item) return Resp.err(409, "It was deleted meanwhile, so the score wasn't saved.");
            List<Object> all = new ArrayList<>(U.list(item.get("accuracy")));
            all.add(0, entry);
            while (all.size() > 10) all.remove(all.size() - 1);
            item.put("accuracy", all);
            StoreFiles.writeJson(recordPath(kind, id), item);
            if (kind.equals("images")) MediaStore.writeIndex();
        }
        return Resp.ok(U.obj("score", entry, "accuracy", item.get("accuracy")));
    }


    static Double firstNumber(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("-?\\d+(?:\\.\\d+)?").matcher(s);
        return m.find() ? Double.valueOf(m.group()) : null;
    }

    static String mime(Path f) {
        return switch (FileTypes.ext(f)) {
            case ".png" -> "image/png"; case ".jpg", ".jpeg" -> "image/jpeg"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; case ".svg" -> "image/svg+xml";
            case ".mp3" -> "audio/mpeg"; case ".wav" -> "audio/wav"; case ".m4a", ".aac" -> "audio/mp4"; case ".ogg" -> "audio/ogg"; case ".flac" -> "audio/flac";
            case ".mp4", ".m4v" -> "video/mp4"; case ".mov" -> "video/quicktime"; case ".webm" -> "video/webm";
            default -> "application/octet-stream";
        };
    }
}
