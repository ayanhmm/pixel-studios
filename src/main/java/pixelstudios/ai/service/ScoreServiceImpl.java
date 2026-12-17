package pixelstudios.ai.service;

import pixelstudios.util.Keys;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.Scores;
import pixelstudios.ai.api.ScoreService;
import pixelstudios.catalog.Accuracy;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scoring an item with a scorer on this Mac, keeping what the owner pasted from a site, or (2026-12-17) the owner's own
 *  score; leaving a score out or removing it. */
public final class ScoreServiceImpl implements ScoreService {
    /** At most this many scores on an item, newest first (2026-12-17: was 10; the owner may give several of their own). */
    static final int MAX_SCORES = 20;

    private static Map<String, Map<String, Object>> store(String kind) {
        return switch (kind) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; case "videos" -> Store.VIDEOS; default -> null; };
    }

    private static Path recordPath(String kind, String id) {
        return (switch (kind) { case "images" -> Library.imageDir(); case "audio" -> Library.audioDir(); default -> Videos.dir(); }).resolve(id + ".json");
    }

    @Override public Response score(String kind, String id, Map<String, Object> body) {
        String via = Util.str(body, Keys.VIA);
        Map<String, Object> item;
        synchronized (Store.LOCK) { item = store(kind).get(id); }
        if (item == null) return Response.err(404, "Not found.");
        String title = Util.str(item, Keys.NAME), description = Util.str(item, Keys.DESCRIPTION);
        Map<String, Object> local = Models.entry(via, ModelRole.SCORE), site = SiteData.allSites().get(via);
        if (site == null && local == null && !Models.installed() && via.startsWith("lm-")) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) a scorer on this Mac, without the locally hosted models add-on
        if (via.equals(Accuracy.USER)) {   // (2026-12-17, owner) the owner's own score, 0 to 100; several are kept
            if (!(body.get(Keys.SCORE) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 100) return Response.err(400, "Your score is a number from 0 to 100.");
            String note = Util.str(body, CatalogKeys.NOTE).strip();
            if (note.length() > 2000) return Response.err(400, "A note is at most 2000 characters.");
            Map<String, Object> mine = Util.obj(Keys.BY, Accuracy.USER, Keys.BY_NAME, "Your score", Keys.AT, Util.stamp(), Keys.SCORE, n.doubleValue(), Keys.SCALE, "0-100", Keys.OUTPUT, note.isEmpty() ? "Your score: " + n : note);
            return keep(kind, id, item, mine, title, description);
        }
        String medium = kind.equals("images") ? "image" : kind.equals("audio") ? "audio" : "video";
        if (site != null && "scoring".equals(Config.siteKind(site)) && !Config.siteMedia(site).contains(medium))
            return Response.err(400, Util.str(site, Keys.NAME) + " scores " + String.join(" and ", Config.siteMedia(site)) + ", not " + (medium.equals("image") ? "pictures" : medium.equals("audio") ? "sounds" : "videos") + ".");
        Map<String, Object> entry;
        if (local != null) {
            Path file = Config.ud().resolve(Util.str(item, Keys.FILE));
            String what = kind.equals("images") ? "image" : kind.equals("audio") ? "audio" : "video";
            Map<String, Object> ask = Util.obj(Keys.KIND, what, Keys.TITLE, title, Keys.DESCRIPTION, description, Keys.TEXT, (title + (description.isBlank() ? "" : ". " + description)).strip(),
                    Keys.FILE, file.toString(), Keys.MIME, Scores.mime(file));
            try {
                byte[] r = Models.call(via, ModelRole.SCORE, Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", 300);
                String text = new String(r, StandardCharsets.UTF_8).strip();
                Object parsed;
                try { parsed = Json.parse(text); } catch (RuntimeException e) { parsed = null; }
                Map<String, Object> m = parsed instanceof Map<?, ?> mm ? Util.map(mm) : Util.obj();
                entry = Util.obj(Keys.BY, via, Keys.BY_NAME, Util.str(local, Keys.NAME), Keys.AT, Util.stamp(), Keys.OUTPUT, Util.cut(text, 4000));
                if (m.get(Keys.SCORE) instanceof Number n) entry.put(Keys.SCORE, n.doubleValue());
                else { Double n = Scores.firstNumber(text); if (n != null) entry.put(Keys.SCORE, n); }
                if (m.get(Keys.SCALE) != null) entry.put(Keys.SCALE, Util.str(m, Keys.SCALE));
            } catch (IllegalArgumentException e) {
                return Response.err(400, e.getMessage());
            } catch (IOException e) {
                return Response.err(502, "Scoring didn't work: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Response.err(500, "Interrupted");
            }
        } else {
            if (site == null || !"scoring".equals(Config.siteKind(site))) return Response.err(400, "Pick a connection from Connections → Scoring.");
            String output = Util.str(body, Keys.OUTPUT).strip();
            if (output.isEmpty()) return Response.err(400, "Paste what " + Util.str(site, Keys.NAME) + " said (its score or answer).");
            entry = Util.obj(Keys.BY, via, Keys.BY_NAME, Util.str(site, Keys.NAME), Keys.AT, Util.stamp(), Keys.OUTPUT, Util.cut(output, 4000));
            Double n = Scores.firstNumber(output);
            if (n != null) entry.put(Keys.SCORE, n);
        }
        return keep(kind, id, item, entry, title, description);
    }

    private static Response keep(String kind, String id, Map<String, Object> item, Map<String, Object> entry, String title, String description) {
        entry.put(Keys.ID, Util.newId("sc"));   // (2026-12-17) to leave it out or remove it later
        entry.put(Keys.SENT, Util.obj(Keys.TITLE, title, Keys.DESCRIPTION, description));
        synchronized (Store.LOCK) {
            // Re-check under the lock (review 2026-12-08 #11): scoring can take minutes, and a deleted item mustn't be written back.
            if (store(kind).get(id) != item) return Response.err(409, "It was deleted meanwhile, so the score wasn't saved.");
            List<Object> all = new ArrayList<>(Util.list(item.get(Keys.ACCURACY)));
            all.add(0, entry);
            while (all.size() > MAX_SCORES) all.remove(all.size() - 1);
            item.put(Keys.ACCURACY, all);
            save(kind, id, item);
        }
        return Response.ok(Util.obj(Keys.SCORE, entry, Keys.ACCURACY, item.get(Keys.ACCURACY), CatalogKeys.ACCURACY_SCORE, Accuracy.value(item, null)));
    }

    private static void save(String kind, String id, Map<String, Object> item) {
        StoreFiles.writeJson(recordPath(kind, id), item);
        if (kind.equals("images")) MediaStore.writeIndex();
    }

    @Override public Response change(String kind, String id, String key, Map<String, Object> body, boolean remove) {
        if (store(kind) == null) return Response.err(404, "Not found.");
        if (!remove && !(body.get(CatalogKeys.INVALID) instanceof Boolean)) return Response.err(400, "Send {invalid: true} to leave the score out, or {invalid: false} to count it again.");
        synchronized (Store.LOCK) {
            Map<String, Object> item = store(kind).get(id);
            if (item == null) return Response.err(404, "Not found.");
            List<Object> all = new ArrayList<>(Util.list(item.get(Keys.ACCURACY)));
            int at = -1;
            for (int i = 0; i < all.size(); i++) {
                Map<String, Object> e = Util.map(all.get(i));
                if (key.equals(Util.str(e, Keys.ID)) || (Util.str(e, Keys.ID).isEmpty() && key.equals(Util.str(e, Keys.AT)))) { at = i; break; }
            }
            if (at < 0) return Response.err(404, "That score isn't on it any more.");
            if (remove) all.remove(at);
            else {
                Map<String, Object> e = new java.util.LinkedHashMap<>(Util.map(all.get(at)));
                if (Boolean.TRUE.equals(body.get(CatalogKeys.INVALID))) e.put(CatalogKeys.INVALID, true); else e.remove(CatalogKeys.INVALID);
                all.set(at, e);
            }
            if (all.isEmpty()) item.remove(Keys.ACCURACY); else item.put(Keys.ACCURACY, all);
            save(kind, id, item);
            return Response.ok(Util.obj(Keys.ACCURACY, all, CatalogKeys.ACCURACY_SCORE, Accuracy.value(item, null)));
        }
    }
}
