package pixelstudios.ai.service;

import pixelstudios.ai.ModelRunner;
import pixelstudios.ai.ModelTests;
import pixelstudios.ai.Scores;
import pixelstudios.ai.api.ScoreService;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scoring an item with a scorer on this Mac, or keeping what the owner pasted from a site. */
public final class ScoreServiceImpl implements ScoreService {
    private static Map<String, Map<String, Object>> store(String kind) {
        return switch (kind) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; case "videos" -> Store.VIDEOS; default -> null; };
    }

    private static Path recordPath(String kind, String id) {
        return (switch (kind) { case "images" -> Library.imageDir(); case "audio" -> Library.audioDir(); default -> Videos.dir(); }).resolve(id + ".json");
    }

    @Override public Resp score(String kind, String id, Map<String, Object> body) {
        String via = U.str(body, "via");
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
                    "file", file.toString(), "mime", Scores.mime(file));
            try {
                byte[] r = ModelTests.callRole(via, "score", "/score", Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", 300);
                String text = new String(r, StandardCharsets.UTF_8).strip();
                Object parsed;
                try { parsed = Json.parse(text); } catch (RuntimeException e) { parsed = null; }
                Map<String, Object> m = parsed instanceof Map<?, ?> mm ? U.map(mm) : U.obj();
                entry = U.obj("by", via, "by_name", U.str(local, "name"), "at", U.stamp(), "output", U.cut(text, 4000));
                if (m.get("score") instanceof Number n) entry.put("score", n.doubleValue());
                else { Double n = Scores.firstNumber(text); if (n != null) entry.put("score", n); }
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
            String output = U.str(body, "output").strip();
            if (output.isEmpty()) return Resp.err(400, "Paste what " + U.str(site, "name") + " said (its score or answer).");
            entry = U.obj("by", via, "by_name", U.str(site, "name"), "at", U.stamp(), "output", U.cut(output, 4000));
            Double n = Scores.firstNumber(output);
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
}
