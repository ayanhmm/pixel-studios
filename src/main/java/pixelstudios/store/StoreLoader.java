package pixelstudios.store;

import pixelstudios.util.Log;
import java.util.function.BiConsumer;
import pixelstudios.util.Keys;
import pixelstudios.store.Accounts;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loading everything at start. */
public final class StoreLoader {
    // ------------------------------------------------------------ settings and connections
    public static Map<String, Object> loadSettings() {
        Map<String, Object> s = new LinkedHashMap<>(Store.DEFAULT_SETTINGS);
        s.putAll(Util.clean(StoreFiles.readJson(Store.settingsPath(), Map.of())));
        return s;
    }





    // ------------------------------------------------------------ loading the model

    /** One video from its folder (reel.json, its clips in order, script and posting state), or null. */
    public static Map<String, Object> readReel(Path folder) {
        Map<String, Object> r = StoreFiles.readJson(folder.resolve("reel.json"));
        if (r == null || !Util.truthy(r, Keys.ID)) return null;
        r = Util.clean(r);
        r.put(Keys.FOLDER, folder.getFileName().toString());
        if (!Util.truthy(r, Keys.PROJECT)) r.put(Keys.PROJECT, Util.str(r, Keys.STYLE));   // older files said "style"
        r.remove(Keys.STYLE);
        List<Object> clips = new ArrayList<>(), damaged = new ArrayList<>();
        for (Object cid : Util.list(r.get(Keys.CLIP_ORDER))) {
            Path cf = folder.resolve("clips").resolve(cid + ".json");
            Map<String, Object> c = StoreFiles.readJson(cf);
            if (c == null && Files.exists(cf)) {   // (code review 2026-12-02 #15) damaged: its latest saved version that reads
                c = StoreFiles.latestVersion(cf);
                Log.warn("Scene file " + Store.udRel(cf) + " couldn't be read: " + (c != null ? "using its latest saved version" : "no saved version reads either; its id is kept in the video's order"));
            }
            if (c != null) { Map<String, Object> x = Util.clean(c); Layout.renameKeys(x, "clip"); clips.add(x); }
            else if (Files.exists(cf)) damaged.add(String.valueOf(cid));   // kept, so a later save doesn't drop it from the video
        }
        Layout.renameKeys(r, "reel");
        r.put(Keys.CLIPS, clips);
        if (damaged.isEmpty()) r.remove(Keys.DAMAGED_CLIPS); else r.put(Keys.DAMAGED_CLIPS, damaged);
        try {
            boolean written = Files.isRegularFile(folder.resolve("script.md"));
            if (written) ReadCounter.count();
            r.put(Keys.SCRIPT, written ? Files.readString(folder.resolve("script.md")) : "");
        } catch (IOException e) {
            r.put(Keys.SCRIPT, "");
        }
        r.putIfAbsent(Keys.STAGE, "making");
        Map<String, Object> publish = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            Map<String, Object> byAcc = new LinkedHashMap<>();
            for (Path f : sortedJson(folder.resolve("publish").resolve(p)))
                byAcc.put(f.getFileName().toString().replaceFirst("\\.json$", ""), Util.clean(StoreFiles.readJson(f, Map.of())));
            publish.put(p, byAcc);
        }
        r.put(Keys.PUBLISH, publish);
        migrateOldPublish(r, folder);
        return r;
    }

    /**
     * Every *.json in a folder, in file-name order, put into a map by its {@code key} field (cleaned); files without it are
     * skipped and a missing folder is no files. If {@code what} is given, a folder that can't be read says "Couldn't read what: …".
     */
    public static void loadDir(Path dir, String key, Map<String, Map<String, Object>> into, String what) { loadDir(dir, key, into::put, what); }

    /** The same, each one handed to {@code put} (a collection that is changed only through its owner's methods). */
    public static void loadDir(Path dir, String key, BiConsumer<String, Map<String, Object>> put, String what) {
        List<Path> fs = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) { ds.forEach(fs::add); }
            catch (IOException e) { if (what != null) Log.warn("Couldn't read " + what + ": " + e.getMessage()); return; }
        }
        fs.sort(null);
        for (Path f : fs) loadFile(f, key, put);
    }

    /** {@link #loadDir(Path, String, Map, String)} by "id", quietly. */
    public static void loadDir(Path dir, Map<String, Map<String, Object>> into) { loadDir(dir, "id", into, null); }

    public static void loadDir(Path dir, BiConsumer<String, Map<String, Object>> put) { loadDir(dir, "id", put, null); }

    /** One *.json file handed to {@code put} under its {@code key} field (cleaned), if it has one. */
    public static void loadFile(Path f, String key, BiConsumer<String, Map<String, Object>> put) {
        Map<String, Object> x = StoreFiles.readJson(f);
        if (x != null && Util.truthy(x, key)) put.accept(Util.str(x, key), Util.clean(x));
    }

    public static List<Path> sortedJson(Path dir) {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) { ds.forEach(out::add); } catch (IOException ignored) { /* none */ }
        out.sort(null);
        return out;
    }

    /**
     * Older layouts, moved to the per-account one:
     * before 2026-11-26 (morning) the Instagram post state sat in reel.json (+ stats.json); until 2026-11-26 (evening) each
     * platform had one record, publish/&lt;platform&gt;.json. Such a record goes to the account the old single connection became
     * (or an "Earlier posts" placeholder account, so nothing posted is forgotten).
     */
    private static void migrateOldPublish(Map<String, Object> r, Path folder) {
        List<String> oldKeys = List.of("caption", "post_status", "post_error", "ig_media_id", "ig_permalink", "posted_at");
        Path statsFile = folder.resolve("stats.json");
        boolean changedReel = false;
        for (String p : Store.PLATFORMS) {
            Path legacy = folder.resolve("publish").resolve(p + ".json");
            Map<String, Object> rec = Util.clean(StoreFiles.readJson(legacy, Map.of()));
            if (p.equals("instagram") && (oldKeys.stream().anyMatch(r::containsKey) || Files.exists(statsFile))) {
                if (Util.truthy(r, Keys.CAPTION)) rec.putIfAbsent(Keys.CAPTION, r.get(Keys.CAPTION));
                String status = Util.str(r, Keys.POST_STATUS);
                rec.putIfAbsent(Keys.STATUS, status.equals("posted") ? "posted" : status.isEmpty() ? "" : "error");
                String[][] pairs = {{"post_error", "error"}, {"ig_media_id", "media_id"}, {"ig_permalink", "permalink"}, {"posted_at", "posted_at"}};
                for (String[] kv : pairs) if (Util.truthy(r, kv[0])) rec.putIfAbsent(kv[1], r.get(kv[0]));
                Map<String, Object> stats = Util.clean(StoreFiles.readJson(statsFile, Map.of()));
                if (!stats.isEmpty()) rec.putIfAbsent(Keys.STATS, stats);
                oldKeys.forEach(r::remove);
                changedReel = true;
            }
            boolean meaningful = rec.values().stream().anyMatch(Util::truthy);
            if (meaningful) {
                String acc = Accounts.legacyTarget(p);
                Map<String, Object> byAcc = Util.map(Util.map(r.get(Keys.PUBLISH)).get(p));
                Map<String, Object> merged = new LinkedHashMap<>(rec);
                merged.putAll(Util.map(byAcc.get(acc)));
                byAcc.put(acc, merged);
                StoreFiles.writeJson(folder.resolve("publish").resolve(p).resolve(acc + ".json"), merged);
            }
            Util.deleteQuietly(legacy);
        }
        if (changedReel) StoreSaves.saveReel(r);
        Util.deleteQuietly(statsFile);
    }
}
