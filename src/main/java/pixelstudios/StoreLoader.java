package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/** Loading everything at start. */
public final class StoreLoader {
    // ------------------------------------------------------------ settings and connections
    public static Map<String, Object> loadSettings() {
        Map<String, Object> s = new LinkedHashMap<>(Store.DEFAULT_SETTINGS);
        s.putAll(U.clean(StoreFiles.readJson(Store.settingsPath(), Map.of())));
        return s;
    }





    // ------------------------------------------------------------ loading the model
    public static void loadAll() {
        Store.PROJECTS.clear();
        Store.REELS.clear();
        Store.CUSTOM_SITES.clear();
        Store.IDEAS.clear();
        Store.LAYOUT.clear();
        Store.SITE_MARKS.clear();
        Store.SITE_SHAPE_MARKS.clear();
        Store.SITE_TRIMS.clear();
        Store.WATERMARKS.clear();
        Store.WM_FOLDERS.clear();
        Store.SITE_SETTINGS.clear();
        Store.SITE_USAGE.clear();
        loadDir(Layout.dir("site-settings"), "site", Store.SITE_SETTINGS, null);
        loadDir(Layout.dir("site-usage"), "site", Store.SITE_USAGE, null);
        Store.LIBRARY.clear();
        Store.AUDIO.clear();
        Store.IMAGES.clear();
        Store.VIDEOS.clear();
        loadDir(Layout.dir("videos"), Store.VIDEOS);
        loadDir(Layout.dir("audio"), Store.AUDIO);
        loadDir(Layout.dir("image-library"), Store.IMAGES);
        MediaDetails.dropSourceTags(Store.IMAGES, (id) -> Library.imageDir().resolve(id + ".json"));   // where it came from is its source now, not a tag
        MediaDetails.dropSourceTags(Store.AUDIO, (id) -> Library.audioDir().resolve(id + ".json"));
        MediaDetails.dropSourceTags(Store.VIDEOS, (id) -> Videos.dir().resolve(id + ".json"));
        Cutout.dropRemoverTags();   // a cut-out says who made it in its source, not a tag
        loadDir(Layout.dir("library"), Store.LIBRARY);
        loadDir(Layout.dir("watermarks"), Store.WATERMARKS);
        for (Path f : sortedJson(Layout.dir("site-marks"))) {
            Map<String, Object> m = StoreFiles.readJson(f);
            if (m != null && U.truthy(m, "site")) {
                if (m.containsKey("areas")) Store.SITE_MARKS.put(U.str(m, "site"), U.list(m.get("areas")));
                if (m.get("by_shape") instanceof Map<?, ?> by && !by.isEmpty()) Store.SITE_SHAPE_MARKS.put(U.str(m, "site"), U.map(by));
                if (m.containsKey("times")) Store.SITE_TRIMS.put(U.str(m, "site"), U.obj("times", U.list(m.get("times"))));
                else if (m.containsKey("trim_start") || m.containsKey("trim_end"))
                    Store.SITE_TRIMS.put(U.str(m, "site"), U.obj("start", U.num(m, "trim_start"), "end", U.num(m, "trim_end")));
            }
        }
        Map<String, Object> wmf = StoreFiles.readJson(Layout.dir("watermark-folders.json"));
        if (wmf != null) Store.WM_FOLDERS.addAll(U.list(wmf.get("folders")));
        Map<String, Object> lay = StoreFiles.readJson(Store.layoutPath());
        if (lay != null) Store.LAYOUT.putAll(U.clean(lay));
        loadDir(Layout.dir("ideas"), Store.IDEAS);
        for (Path f : sortedJson(Layout.dir("sites"))) {
            Map<String, Object> s = StoreFiles.readJson(f);
            if (s != null && U.truthy(s, "id") && !Config.BUILTIN_SITES.containsKey(U.str(s, "id"))) {
                Map<String, Object> site = U.clean(s);
                Layout.renameKeys(site, "site");
                site.put("custom", true);
                Store.CUSTOM_SITES.put(U.str(s, "id"), site);
            }
        }
        for (Path f : sortedJson(Layout.dir("projects"))) {
            Map<String, Object> p = StoreFiles.readJson(f);
            if (p != null && U.truthy(p, "id")) { Map<String, Object> x = U.clean(p); Layout.renameKeys(x, "project"); Store.PROJECTS.put(U.str(p, "id"), x); }
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Layout.dir("reels"))) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = readReel(folder);
            if (r != null) Store.REELS.put(U.str(r, "id"), r);
        }
        Cards.migrate();   // older lists of Catalog videos → video cards
        Story.refsToImagesAll();   // "In this scene" ticks → each scene's Images
    }

    /** One video from its folder (reel.json, its clips in order, script and posting state), or null. */
    public static Map<String, Object> readReel(Path folder) {
        Map<String, Object> r = StoreFiles.readJson(folder.resolve("reel.json"));
        if (r == null || !U.truthy(r, "id")) return null;
        r = U.clean(r);
        r.put("folder", folder.getFileName().toString());
        if (!U.truthy(r, "project")) r.put("project", U.str(r, "style"));   // older files said "style"
        r.remove("style");
        List<Object> clips = new ArrayList<>(), damaged = new ArrayList<>();
        for (Object cid : U.list(r.get("clip_order"))) {
            Path cf = folder.resolve("clips").resolve(cid + ".json");
            Map<String, Object> c = StoreFiles.readJson(cf);
            if (c == null && Files.exists(cf)) {   // (code review 2026-12-02 #15) damaged: its latest saved version that reads
                c = StoreFiles.latestVersion(cf);
                System.err.println("Scene file " + Store.udRel(cf) + " couldn't be read: " + (c != null ? "using its latest saved version" : "no saved version reads either; its id is kept in the video's order"));
            }
            if (c != null) { Map<String, Object> x = U.clean(c); Layout.renameKeys(x, "clip"); clips.add(x); }
            else if (Files.exists(cf)) damaged.add(String.valueOf(cid));   // kept, so a later save doesn't drop it from the video
        }
        Layout.renameKeys(r, "reel");
        r.put("clips", clips);
        if (damaged.isEmpty()) r.remove("damaged_clips"); else r.put("damaged_clips", damaged);
        try {
            r.put("script", Files.isRegularFile(folder.resolve("script.md")) ? Files.readString(folder.resolve("script.md")) : "");
        } catch (IOException e) {
            r.put("script", "");
        }
        r.putIfAbsent("stage", "making");
        Map<String, Object> publish = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            Map<String, Object> byAcc = new LinkedHashMap<>();
            for (Path f : sortedJson(folder.resolve("publish").resolve(p)))
                byAcc.put(f.getFileName().toString().replaceFirst("\\.json$", ""), U.clean(StoreFiles.readJson(f, Map.of())));
            publish.put(p, byAcc);
        }
        r.put("publish", publish);
        migrateOldPublish(r, folder);
        return r;
    }

    /**
     * Every *.json in a folder, in file-name order, put into a map by its {@code key} field (cleaned); files without it are
     * skipped and a missing folder is no files. If {@code what} is given, a folder that can't be read says "Couldn't read what: …".
     */
    static void loadDir(Path dir, String key, Map<String, Map<String, Object>> into, String what) {
        List<Path> fs = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) { ds.forEach(fs::add); }
            catch (IOException e) { if (what != null) System.err.println("Couldn't read " + what + ": " + e.getMessage()); return; }
        }
        fs.sort(null);
        for (Path f : fs) loadFile(f, key, into);
    }

    /** {@link #loadDir(Path, String, Map, String)} by "id", quietly. */
    static void loadDir(Path dir, Map<String, Map<String, Object>> into) { loadDir(dir, "id", into, null); }

    /** One *.json file put into a map by its {@code key} field (cleaned), if it has one. */
    static void loadFile(Path f, String key, Map<String, Map<String, Object>> into) {
        Map<String, Object> x = StoreFiles.readJson(f);
        if (x != null && U.truthy(x, key)) into.put(U.str(x, key), U.clean(x));
    }

    static List<Path> sortedJson(Path dir) {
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
            Map<String, Object> rec = U.clean(StoreFiles.readJson(legacy, Map.of()));
            if (p.equals("instagram") && (oldKeys.stream().anyMatch(r::containsKey) || Files.exists(statsFile))) {
                if (U.truthy(r, "caption")) rec.putIfAbsent("caption", r.get("caption"));
                String status = U.str(r, "post_status");
                rec.putIfAbsent("status", status.equals("posted") ? "posted" : status.isEmpty() ? "" : "error");
                String[][] pairs = {{"post_error", "error"}, {"ig_media_id", "media_id"}, {"ig_permalink", "permalink"}, {"posted_at", "posted_at"}};
                for (String[] kv : pairs) if (U.truthy(r, kv[0])) rec.putIfAbsent(kv[1], r.get(kv[0]));
                Map<String, Object> stats = U.clean(StoreFiles.readJson(statsFile, Map.of()));
                if (!stats.isEmpty()) rec.putIfAbsent("stats", stats);
                oldKeys.forEach(r::remove);
                changedReel = true;
            }
            boolean meaningful = rec.values().stream().anyMatch(U::truthy);
            if (meaningful) {
                String acc = Accounts.legacyTarget(p);
                Map<String, Object> byAcc = U.map(U.map(r.get("publish")).get(p));
                Map<String, Object> merged = new LinkedHashMap<>(rec);
                merged.putAll(U.map(byAcc.get(acc)));
                byAcc.put(acc, merged);
                StoreFiles.writeJson(folder.resolve("publish").resolve(p).resolve(acc + ".json"), merged);
            }
            U.deleteQuietly(legacy);
        }
        if (changedReel) StoreSaves.saveReel(r);
        U.deleteQuietly(statsFile);
    }
}
