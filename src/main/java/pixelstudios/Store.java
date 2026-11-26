package pixelstudios;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Everything in user-data/: small stamped JSON files, one per thing, with earlier versions kept, and the in-memory model.
 *
 * <pre>
 *   settings.json                              general choices
 *   instagram.json, youtube.json               connections (private: tokens, never versioned)
 *   projects/&lt;project-id&gt;.json
 *   sites/&lt;site-id&gt;.json                       the user's own video sites
 *   reels/&lt;reel-folder&gt;/reel.json, script.md, clips/&lt;clip-id&gt;.json, cropped/&lt;clip-id&gt;.mp4, final.mp4,
 *                         publish/&lt;platform&gt;/&lt;account-id&gt;.json   (one per Instagram account / YouTube channel)
 *   accounts/&lt;platform&gt;/&lt;account-id&gt;.json, youtube-client.json   (sign-ins: private, never versioned)
 *   downloads/                                 inbox (the browser saves here)
 *   downloads/&lt;site&gt;/&lt;reel-folder&gt;/          originals
 *   versions/&lt;path&gt;/&lt;time&gt;.json              earlier versions of each file
 * </pre>
 */
public final class Store {
    private Store() {}

    public static final int FORMAT = 1;          // written into every JSON file as "_v"
    public static final int KEEP_VERSIONS = 20;  // earlier versions kept per file
    public static final List<String> PLATFORMS = List.of("instagram", "youtube");
    /** One lock for the whole model, like the original's single RLock (Java monitors are re-entrant). */
    public static final Object LOCK = new Object();

    public static final Map<String, Map<String, Object>> PROJECTS = new LinkedHashMap<>();
    /** id -> reel; reel.clips = list of clips in order, reel.publish = {platform: {account id: record}}, plus folder and script. */
    public static final Map<String, Map<String, Object>> REELS = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> CUSTOM_SITES = new LinkedHashMap<>();
    /** The Idea Board: id -> idea (user-data/ideas/<id>.json). */
    public static final Map<String, Map<String, Object>> IDEAS = new LinkedHashMap<>();

    private static final DateTimeFormatter VERSION_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    public static final Map<String, Object> DEFAULT_SETTINGS =
            U.obj("watch_folders", new ArrayList<>(), "ffmpeg_threads", 2L, "accept_unknown_source", true);

    // ------------------------------------------------------------ paths
    public static Path ud() { return Config.UD; }
    public static Path settingsPath() { return ud().resolve("settings.json"); }
    public static Path projectPath(String id) { return ud().resolve("projects").resolve(id + ".json"); }
    public static Path customSitePath(String id) { return ud().resolve("sites").resolve(id + ".json"); }
    public static Path reelDir(Map<String, Object> reel) { return ud().resolve("reels").resolve(U.str(reel, "folder")); }
    public static Path clipPath(Map<String, Object> reel, String cid) { return reelDir(reel).resolve("clips").resolve(cid + ".json"); }
    public static Path publishPath(Map<String, Object> reel, String p, String accountId) {
        return reelDir(reel).resolve("publish").resolve(p).resolve(accountId + ".json");
    }

    public static String reelSiteId(Map<String, Object> reel) {
        String s = U.str(PROJECTS.getOrDefault(U.str(reel, "project"), Map.of()), "site");
        return s.isEmpty() ? "unknown-site" : s;
    }

    /** Inbox = user-data/downloads/; a reel's originals = user-data/downloads/&lt;site&gt;/&lt;reel-folder&gt;/. */
    public static Path downloadsDir(Map<String, Object> reel) {
        Path inbox = ud().resolve("downloads");
        return reel == null ? inbox : inbox.resolve(reelSiteId(reel)).resolve(U.str(reel, "folder"));
    }

    public static String udRel(Path p) { return ud().relativize(p.toAbsolutePath().normalize()).toString().replace('\\', '/'); }

    // ------------------------------------------------------------ files
    public static Map<String, Object> readJson(Path p) {
        try {
            if (!Files.isRegularFile(p)) return null;
            Object v = Json.parse(Files.readString(p));
            return v instanceof Map ? U.map(v) : null;
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    public static Map<String, Object> readJson(Path p, Map<String, Object> dflt) {
        Map<String, Object> m = readJson(p);
        return m == null ? dflt : m;
    }

    private static void keepVersion(Path p, String suffix) throws IOException {
        Path vdir = ud().resolve("versions").resolve(udRel(p));
        Files.createDirectories(vdir);
        Files.copy(p, vdir.resolve(LocalDateTime.now().format(VERSION_NAME) + "-" + U.hex(2) + suffix),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        List<Path> all;
        try (Stream<Path> s = Files.list(vdir)) { all = new ArrayList<>(s.sorted().toList()); }
        for (int i = 0; i < all.size() - KEEP_VERSIONS; i++) Files.deleteIfExists(all.get(i));
    }

    /** Atomic write with a stamp; the previous version goes to user-data/versions/ (never for private files). */
    public static void writeJson(Path p, Map<String, Object> obj, boolean priv) {
        try {
            Map<String, Object> body = U.clean(obj);
            Map<String, Object> old = readJson(p);
            if (old != null && Json.write(U.clean(old)).equals(Json.write(body))) return;   // nothing changed
            if (old != null && !priv) keepVersion(p, ".json");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("_v", (long) FORMAT);
            out.put("_at", U.stamp());
            out.putAll(body);
            atomicWrite(p, Json.pretty(out), priv);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void writeJson(Path p, Map<String, Object> obj) { writeJson(p, obj, false); }

    /** Plain-text twin of writeJson: atomic, previous version kept in user-data/versions/. */
    public static void writeText(Path p, String text) {
        try {
            if (Files.exists(p)) {
                if (Files.readString(p).equals(text)) return;
                String name = p.getFileName().toString();
                keepVersion(p, name.contains(".") ? name.substring(name.lastIndexOf('.')) : "");
            }
            atomicWrite(p, text, false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void atomicWrite(Path p, String text, boolean priv) throws IOException {
        Files.createDirectories(p.getParent());
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        Files.writeString(tmp, text);
        if (priv) Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
        try {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void deleteTree(Path p) {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(x -> {
                try { Files.deleteIfExists(x); } catch (IOException ignored) { /* best effort */ }
            });
        } catch (IOException ignored) { /* best effort */ }
    }

    // ------------------------------------------------------------ settings and connections
    public static Map<String, Object> loadSettings() {
        Map<String, Object> s = new LinkedHashMap<>(DEFAULT_SETTINGS);
        s.putAll(U.clean(readJson(settingsPath(), Map.of())));
        return s;
    }





    // ------------------------------------------------------------ loading the model
    public static void loadAll() {
        PROJECTS.clear();
        REELS.clear();
        CUSTOM_SITES.clear();
        IDEAS.clear();
        for (Path f : sortedJson(ud().resolve("ideas"))) {
            Map<String, Object> i = readJson(f);
            if (i != null && U.truthy(i, "id")) IDEAS.put(U.str(i, "id"), U.clean(i));
        }
        for (Path f : sortedJson(ud().resolve("sites"))) {
            Map<String, Object> s = readJson(f);
            if (s != null && U.truthy(s, "id") && !Config.BUILTIN_SITES.containsKey(U.str(s, "id"))) {
                Map<String, Object> site = U.clean(s);
                site.put("custom", true);
                CUSTOM_SITES.put(U.str(s, "id"), site);
            }
        }
        for (Path f : sortedJson(ud().resolve("projects"))) {
            Map<String, Object> p = readJson(f);
            if (p != null && U.truthy(p, "id")) PROJECTS.put(U.str(p, "id"), U.clean(p));
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(ud().resolve("reels"))) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = readJson(folder.resolve("reel.json"));
            if (r == null || !U.truthy(r, "id")) continue;
            r = U.clean(r);
            r.put("folder", folder.getFileName().toString());
            if (!U.truthy(r, "project")) r.put("project", U.str(r, "style"));   // older files said "style"
            r.remove("style");
            List<Object> clips = new ArrayList<>();
            for (Object cid : U.list(r.get("clip_order"))) {
                Map<String, Object> c = readJson(folder.resolve("clips").resolve(cid + ".json"));
                if (c != null) clips.add(U.clean(c));
            }
            r.put("clips", clips);
            try {
                r.put("script", Files.isRegularFile(folder.resolve("script.md")) ? Files.readString(folder.resolve("script.md")) : "");
            } catch (IOException e) {
                r.put("script", "");
            }
            r.putIfAbsent("stage", "making");
            Map<String, Object> publish = new LinkedHashMap<>();
            for (String p : PLATFORMS) {
                Map<String, Object> byAcc = new LinkedHashMap<>();
                for (Path f : sortedJson(folder.resolve("publish").resolve(p)))
                    byAcc.put(f.getFileName().toString().replaceFirst("\\.json$", ""), U.clean(readJson(f, Map.of())));
                publish.put(p, byAcc);
            }
            r.put("publish", publish);
            migrateOldPublish(r, folder);
            REELS.put(U.str(r, "id"), r);
        }
    }

    private static List<Path> sortedJson(Path dir) {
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
        for (String p : PLATFORMS) {
            Path legacy = folder.resolve("publish").resolve(p + ".json");
            Map<String, Object> rec = U.clean(readJson(legacy, Map.of()));
            if (p.equals("instagram") && (oldKeys.stream().anyMatch(r::containsKey) || Files.exists(statsFile))) {
                if (U.truthy(r, "caption")) rec.putIfAbsent("caption", r.get("caption"));
                String status = U.str(r, "post_status");
                rec.putIfAbsent("status", status.equals("posted") ? "posted" : status.isEmpty() ? "" : "error");
                String[][] pairs = {{"post_error", "error"}, {"ig_media_id", "media_id"}, {"ig_permalink", "permalink"}, {"posted_at", "posted_at"}};
                for (String[] kv : pairs) if (U.truthy(r, kv[0])) rec.putIfAbsent(kv[1], r.get(kv[0]));
                Map<String, Object> stats = U.clean(readJson(statsFile, Map.of()));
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
                writeJson(folder.resolve("publish").resolve(p).resolve(acc + ".json"), merged);
            }
            try { Files.deleteIfExists(legacy); } catch (IOException ignored) { /* tried */ }
        }
        if (changedReel) saveReel(r);
        try { Files.deleteIfExists(statsFile); } catch (IOException ignored) { /* harmless */ }
    }

    // ------------------------------------------------------------ saving
    public static void saveProject(Map<String, Object> p) { writeJson(projectPath(U.str(p, "id")), p); }

    public static void saveScript(Map<String, Object> reel) { writeText(reelDir(reel).resolve("script.md"), U.str(reel, "script")); }

    public static void saveReel(Map<String, Object> reel) {
        Map<String, Object> body = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!List.of("clips", "folder", "script", "publish").contains(k)) body.put(k, v); });
        List<Object> order = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) order.add(c.get("id"));
        body.put("clip_order", order);
        writeJson(reelDir(reel).resolve("reel.json"), body);
    }

    public static void saveClip(Map<String, Object> reel, Map<String, Object> clip) { writeJson(clipPath(reel, U.str(clip, "id")), clip); }

    public static void savePublish(Map<String, Object> reel, String platform, String accountId) {
        writeJson(publishPath(reel, platform, accountId), U.map(U.map(U.map(reel.get("publish")).get(platform)).get(accountId)));
    }

    /** First run: create user-data/ with the example projects. */
    public static void seedDefaults() throws IOException {
        Path styles = ud().resolve("styles"), projects = ud().resolve("projects");
        if (Files.isDirectory(styles) && !Files.exists(projects)) Files.move(styles, projects);   // "styles" were renamed "projects"
        for (String d : List.of("projects", "sites", "reels", "downloads", "versions", "images", "ideas")) Files.createDirectories(ud().resolve(d));
        if (!Files.exists(settingsPath())) writeJson(settingsPath(), DEFAULT_SETTINGS);
        if (sortedJson(projects).isEmpty()) {
            for (Path f : sortedJson(Config.DEFAULTS.resolve("projects"))) {
                Map<String, Object> p = readJson(f);
                if (p != null) writeJson(projectPath(U.str(p, "id")), U.clean(p));
            }
        }
    }
}
