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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * Everything in user-data/: small stamped JSON files, one per thing, with earlier versions kept, and the in-memory model.
 *
 * <pre>
 *   settings.json                              general choices
 *   instagram.json, youtube.json               connections (private: tokens, never versioned)
 *   projects/&lt;project-id&gt;.json
 *   project-layout.json                        order of the projects and folders in the left menu, and empty folders
 *   sites/&lt;site-id&gt;.json                       the user's own video sites
 *   audio/&lt;id&gt;.json, audio/files/          music and voiceovers (Catalog → Audios)
 *   image-library/&lt;id&gt;.json                 pictures (Catalog → Images); the pictures themselves in images/library/
 *   videos/&lt;id&gt;.json                        videos (Catalog → Videos), the files and their stills in videos/files/
 *   library/&lt;id&gt;.json                        saved captions and hashtag sets
 *   watermarks/&lt;id&gt;.json                     the owner's own watermarks (pictures in images/watermarks/)
 *   site-marks/&lt;site-id&gt;.json                  where a site puts its watermark, as the user set it (else defaults/watermarks.json)
 *   reels/&lt;reel-folder&gt;/reel.json, script.md, clips/&lt;clip-id&gt;.json, final.mp4, final--&lt;format&gt;.mp4,
 *                         publish/&lt;platform&gt;/&lt;account-id&gt;.json   (one per Instagram account / YouTube channel)
 *   accounts/&lt;platform&gt;/&lt;account-id&gt;.json, youtube-client.json   (sign-ins: private, never versioned)
 *   downloads/                                 inbox (the browser saves here)
 *   downloads/&lt;site&gt;/&lt;reel-folder&gt;/          originals
 *   versions/&lt;path&gt;/&lt;time&gt;.json              earlier versions of each file
 * </pre>
 *
 * <p>Saving: a page edit sent with the header {@code X-Defer: 1} (typing a title, a caption, a clip idea, pinning…) changes the
 * model at once but its files wait in {@link #PENDING} until the user presses Save, autosave runs, or any real action
 * (create, build, upload, delete, …) arrives: that saves everything waiting first. Background work (downloads, uploads,
 * sign-ins) and API calls without the header write straight away. Private files never wait.
 *
 * <p>Changes: every change bumps {@link #REV}; {@code GET /api/outline?since=<rev>} uses it to send only what changed.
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
    /** The Idea Board: id -> idea (user-data/work/ideas/<id>.json). */
    public static final Map<String, Map<String, Object>> IDEAS = new LinkedHashMap<>();
    /** {folders: [names in menu order, empty ones too], order: [project ids in menu order]}; the folder itself is on each project. */
    public static final Map<String, Object> LAYOUT = new LinkedHashMap<>();
    /** site id -> the watermark areas the user set for it: [{label, x, y, w, h}] in % of the picture. */
    public static final Map<String, List<Object>> SITE_MARKS = new LinkedHashMap<>();
    /** site id -> {shape: areas} where its watermark sits elsewhere in that shape of video (a landscape download, say). */
    public static final Map<String, Map<String, Object>> SITE_SHAPE_MARKS = new LinkedHashMap<>();
    /** site id -> {start, end}: seconds the site's videos carry a mark at their start / end (an intro logo, an end card). */
    public static final Map<String, Map<String, Object>> SITE_TRIMS = new LinkedHashMap<>();
    /** The owner's own watermarks (Brand): id -> {id, name, kind, image, text, color, created}. */
    public static final Map<String, Map<String, Object>> WATERMARKS = new LinkedHashMap<>();
    /** The watermark folders in order, empty ones too (user-data/branding/watermark-folders.json); the folder itself is on each watermark. */
    public static final List<Object> WM_FOLDERS = new ArrayList<>();
    /** Sites: site id -> the owner's own limit and icon (Sites), and -> {times: [epoch seconds]} of what came from it. */
    public static final Map<String, Map<String, Object>> SITE_SETTINGS = new LinkedHashMap<>(), SITE_USAGE = new LinkedHashMap<>();
    /** The caption &amp; hashtag library (Extras): id -> {id, kind, name, text}. */
    public static final Map<String, Map<String, Object>> LIBRARY = new LinkedHashMap<>();
    /** The owner's audio and pictures in Connections (Library): id -> entry. */
    public static final Map<String, Map<String, Object>> AUDIO = new LinkedHashMap<>(), IMAGES = new LinkedHashMap<>(), VIDEOS = new LinkedHashMap<>();
    public static Path siteMarksPath(String siteId) { return Layout.dir("site-marks").resolve(siteId + ".json"); }
    public static Path layoutPath() { return Layout.dir("project-layout.json"); }
    public static void saveLayout() { writeJson(layoutPath(), LAYOUT); }

    private static final DateTimeFormatter VERSION_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    public static final Map<String, Object> DEFAULT_SETTINGS =
            U.obj("watch_folders", new ArrayList<>(), "ffmpeg_threads", 2L, "accept_unknown_source", true, "autosave", 60L);

    // ------------------------------------------------------------ paths
    public static Path ud() { return Config.UD; }
    public static Path settingsPath() { return Layout.dir("settings.json"); }
    public static Path projectPath(String id) { return Layout.dir("projects").resolve(fileId(id) + ".json"); }
    public static Path customSitePath(String id) { return Layout.dir("sites").resolve(fileId(id) + ".json"); }
    /** An id that names a file: letters, digits, - and _ only (code review 2026-12-02 #12: an id like ../../settings/settings
     *  wrote outside its folder). Anything else is refused here, whoever asked. */
    /** A scene as it is in the studio now, found again by id, or null when it (or its video) was deleted: for a long job
     *  saving its result after working outside the lock (code review 2026-12-02 #13: a video deleted meanwhile was
     *  written back, and came back). Its result goes into this copy. Under the lock. */
    public static Map<String, Object> sceneNow(String rid, String cid) {
        Map<String, Object> reel = REELS.get(rid);
        return reel == null ? null : Model.findClip(reel, cid);
    }
    public static boolean okId(String id) { return id != null && id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,99}"); }
    static String fileId(String id) {
        if (!okId(id)) throw new IllegalArgumentException("Not a usable id: " + U.cut(String.valueOf(id), 40));
        return id;
    }
    public static Path reelDir(Map<String, Object> reel) { return Layout.dir("reels").resolve(U.str(reel, "folder")); }
    public static Path clipPath(Map<String, Object> reel, String cid) { return reelDir(reel).resolve("clips").resolve(cid + ".json"); }
    public static Path publishPath(Map<String, Object> reel, String p, String accountId) {
        return reelDir(reel).resolve("publish").resolve(p).resolve(accountId + ".json");
    }

    public static String reelSiteId(Map<String, Object> reel) {
        String s = U.str(Model.project(reel), "site");   // the site this video was made on (kept if the project's changed later)
        return s.isEmpty() ? "unknown-site" : s;
    }

    /** Inbox = user-data/downloads/; a reel's originals = user-data/downloads/&lt;site&gt;/&lt;reel-folder&gt;/. */
    public static Path downloadsDir(Map<String, Object> reel) {
        Path inbox = ud().resolve("downloads");
        return reel == null ? inbox : inbox.resolve(reelSiteId(reel)).resolve(U.str(reel, "folder"));
    }

    public static String udRel(Path p) { return ud().relativize(p.toAbsolutePath().normalize()).toString().replace('\\', '/'); }

    // ------------------------------------------------------------ files
    // ------------------------------------------------------------ change counter (for GET /api/outline?since=)
    /** Starts at the start time, so a page that saw an earlier run always gets everything again. */
    public static final long START = System.currentTimeMillis() * 100;
    public static final AtomicLong REV = new AtomicLong(START);
    private static final Map<String, Long> TOUCHED = new HashMap<>();   // "reel:<folder>" -> rev of its last change
    private static volatile long globalRev = START;                      // last change to projects, sites, accounts or settings

    /** Note a change to this file: reels are tracked one by one, ideas are always sent whole, the rest means "send everything". */
    public static void touch(Path p) {
        synchronized (LOCK) {
            long rev = REV.incrementAndGet();
            String rel = udRel(p);
            rel = Layout.oldRel(rel);   // compared in the old layout's names
            if (rel.startsWith("reels/")) {
                String[] bits = rel.split("/");
                if (bits.length > 1) TOUCHED.put("reel:" + bits[1], rev);
            } else if (!rel.startsWith("ideas/") && !rel.startsWith("images/ideas/") && !rel.startsWith("versions/")) {
                globalRev = rev;
            }
        }
    }
    public static void touchReel(Map<String, Object> reel) {
        synchronized (LOCK) { TOUCHED.put("reel:" + U.str(reel, "folder"), REV.incrementAndGet()); }
    }
    public static long reelRev(Map<String, Object> reel) {
        synchronized (LOCK) { return TOUCHED.getOrDefault("reel:" + U.str(reel, "folder"), START); }
    }
    public static long globalRev() { return globalRev; }

    // ------------------------------------------------------------ saving now, or on Save / autosave
    /** True while handling a page edit that should wait for Save (header X-Defer: 1). */
    public static final ThreadLocal<Boolean> DEFER = ThreadLocal.withInitial(() -> false);
    private record Pending(boolean json, Object body, long since) {}
    private static final Map<Path, Pending> PENDING = new LinkedHashMap<>();   // guarded by LOCK
    /** What each file last held (body without stamps), so unchanged writes are skipped without reading the file back. */
    private static final Map<Path, String> LAST = new HashMap<>();
    private static volatile String savedAt = "";

    public static int unsaved() { synchronized (LOCK) { return PENDING.size(); } }
    public static String savedAt() { return savedAt; }

    /** Write every file that is waiting. Returns how many were written. */
    public static int flush() {
        synchronized (LOCK) {
            if (PENDING.isEmpty()) return 0;
            int n = 0;
            for (var e : new ArrayList<>(PENDING.entrySet())) {
                try {
                    Pending pd = e.getValue();
                    if (pd.json()) writeJsonNow(e.getKey(), U.map(pd.body()), false);
                    else writeTextNow(e.getKey(), (String) pd.body());
                    PENDING.remove(e.getKey());
                    n++;
                } catch (RuntimeException | IOException ex) {
                    System.err.println("Couldn't save " + e.getKey() + ": " + ex.getMessage());   // stays waiting; tried again next save
                }
            }
            savedAt = U.stamp();
            REV.incrementAndGet();
            return n;
        }
    }

    /** Autosave: every second, save if the oldest waiting change is older than settings.autosave seconds (0 = off). */
    public static void startAutosave() {
        U.daemon(() -> {
            while (true) {
                U.sleep(1);
                long oldest;
                synchronized (LOCK) { oldest = PENDING.values().stream().mapToLong(Pending::since).min().orElse(0); }
                if (oldest == 0) continue;
                long every = autosaveSeconds();
                if (every > 0 && System.currentTimeMillis() - oldest >= every * 1000) flush();
            }
        });
    }
    public static long autosaveSeconds() { return (long) U.num(loadSettings(), "autosave"); }

    // ------------------------------------------------------------ reading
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

    /** Saved versions oldest first: by their stamp (to the second), then by when their content was written (kept by the
     *  copy). Names alone put two versions of one second in a random order (their suffix is random). */
    static final java.util.Comparator<Path> VERSION_ORDER = java.util.Comparator
            .comparing((Path f) -> f.getFileName().toString().substring(0, Math.min(15, f.getFileName().toString().length())))
            .thenComparing(f -> { try { return Files.getLastModifiedTime(f).toInstant(); } catch (IOException e) { return java.time.Instant.EPOCH; } })
            .thenComparing(f -> f.getFileName().toString());

    /** The newest saved version of a file that reads as JSON, or null. */
    static Map<String, Object> latestVersion(Path p) {
        Path vdir = ud().resolve("versions").resolve(udRel(p));
        if (!Files.isDirectory(vdir)) return null;
        List<Path> all;
        try (Stream<Path> s = Files.list(vdir)) { all = new ArrayList<>(s.sorted(VERSION_ORDER).toList()); } catch (IOException e) { return null; }
        for (int i = all.size() - 1; i >= 0; i--) { Map<String, Object> m = readJson(all.get(i)); if (m != null) return m; }
        return null;
    }

    private static void keepVersion(Path p, String suffix) throws IOException {
        Path vdir = ud().resolve("versions").resolve(udRel(p));
        Files.createDirectories(vdir);
        Files.copy(p, vdir.resolve(LocalDateTime.now().format(VERSION_NAME) + "-" + U.hex(2) + suffix),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        List<Path> all;
        try (Stream<Path> s = Files.list(vdir)) { all = new ArrayList<>(s.sorted(VERSION_ORDER).toList()); }
        for (int i = 0; i < all.size() - KEEP_VERSIONS; i++) Files.deleteIfExists(all.get(i));
    }

    /** Atomic write with a stamp; the previous version goes to user-data/versions/ (never for private files). */
    public static void writeJson(Path p, Map<String, Object> obj, boolean priv) {
        synchronized (LOCK) {
            Map<String, Object> body = U.clean(obj);
            touch(p);
            if (DEFER.get() && !priv) {   // wait for Save: keep a copy as it is now
                Pending old = PENDING.get(p);
                PENDING.put(p, new Pending(true, Json.parse(Json.write(body)), old == null ? System.currentTimeMillis() : old.since()));
                return;
            }
            PENDING.remove(p);   // this write already holds everything the waiting copy had
            try {
                writeJsonNow(p, body, priv);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static void writeJsonNow(Path p, Map<String, Object> body, boolean priv) throws IOException {
        String text = Json.write(body);
        String last = LAST.get(p);
        boolean exists = Files.isRegularFile(p);
        if (last == null && exists) { Map<String, Object> old = readJson(p); if (old != null) last = Json.write(U.clean(old)); }
        if (exists && text.equals(last)) return;   // nothing changed
        if (exists && !priv) keepVersion(p, ".json");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("_v", (long) FORMAT);
        out.put("_at", U.stamp());
        out.putAll(body);
        atomicWrite(p, Json.pretty(out), priv);
        LAST.put(p, text);
    }

    public static void writeJson(Path p, Map<String, Object> obj) { writeJson(p, obj, false); }

    /** Plain-text twin of writeJson: atomic, previous version kept in user-data/versions/. */
    public static void writeText(Path p, String text) {
        synchronized (LOCK) {
            touch(p);
            if (DEFER.get()) {
                Pending old = PENDING.get(p);
                PENDING.put(p, new Pending(false, text, old == null ? System.currentTimeMillis() : old.since()));
                return;
            }
            PENDING.remove(p);
            try {
                writeTextNow(p, text);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static void writeTextNow(Path p, String text) throws IOException {
        boolean exists = Files.isRegularFile(p);
        String last = LAST.get(p);
        if (last == null && exists) last = Files.readString(p);
        if (exists && text.equals(last)) return;
        if (exists) {
            String name = p.getFileName().toString();
            keepVersion(p, name.contains(".") ? name.substring(name.lastIndexOf('.')) : "");
        }
        atomicWrite(p, text, false);
        LAST.put(p, text);
    }

    /** A whole file written at once (to a .tmp beside it, then moved over it), its folder made if needed. Not versioned. */
    static void writeFileNow(Path p, String text) throws IOException { atomicWrite(p, text, false); }

    private static void atomicWrite(Path p, String text, boolean priv) throws IOException {
        Files.createDirectories(p.getParent());
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(tmp, java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE)) {
            ch.write(java.nio.ByteBuffer.wrap(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            ch.force(true);   // (code review 2026-12-02 #15) on the disk before it replaces the file
        }
        if (priv) Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
        try {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Forget what's waiting to be saved under this path (it's being deleted or moved away). */
    public static void forget(Path p) {
        synchronized (LOCK) {   // nothing waiting may bring a deleted file back
            PENDING.keySet().removeIf(k -> k.startsWith(p));
            LAST.keySet().removeIf(k -> k.startsWith(p));
            REV.incrementAndGet();
        }
    }

    public static void deleteTree(Path p) {
        forget(p);
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(U::deleteQuietly);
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
        LAYOUT.clear();
        SITE_MARKS.clear();
        SITE_SHAPE_MARKS.clear();
        SITE_TRIMS.clear();
        WATERMARKS.clear();
        WM_FOLDERS.clear();
        SITE_SETTINGS.clear();
        SITE_USAGE.clear();
        loadDir(Layout.dir("site-settings"), "site", SITE_SETTINGS, null);
        loadDir(Layout.dir("site-usage"), "site", SITE_USAGE, null);
        LIBRARY.clear();
        AUDIO.clear();
        IMAGES.clear();
        VIDEOS.clear();
        loadDir(Layout.dir("videos"), VIDEOS);
        loadDir(Layout.dir("audio"), AUDIO);
        loadDir(Layout.dir("image-library"), IMAGES);
        Library.dropSourceTags(IMAGES, (id) -> Library.imageDir().resolve(id + ".json"));   // where it came from is its source now, not a tag
        Library.dropSourceTags(AUDIO, (id) -> Library.audioDir().resolve(id + ".json"));
        Library.dropSourceTags(VIDEOS, (id) -> Videos.dir().resolve(id + ".json"));
        Cutout.dropRemoverTags();   // a cut-out says who made it in its source, not a tag
        loadDir(Layout.dir("library"), LIBRARY);
        loadDir(Layout.dir("watermarks"), WATERMARKS);
        for (Path f : sortedJson(Layout.dir("site-marks"))) {
            Map<String, Object> m = readJson(f);
            if (m != null && U.truthy(m, "site")) {
                if (m.containsKey("areas")) SITE_MARKS.put(U.str(m, "site"), U.list(m.get("areas")));
                if (m.get("by_shape") instanceof Map<?, ?> by && !by.isEmpty()) SITE_SHAPE_MARKS.put(U.str(m, "site"), U.map(by));
                if (m.containsKey("times")) SITE_TRIMS.put(U.str(m, "site"), U.obj("times", U.list(m.get("times"))));
                else if (m.containsKey("trim_start") || m.containsKey("trim_end"))
                    SITE_TRIMS.put(U.str(m, "site"), U.obj("start", U.num(m, "trim_start"), "end", U.num(m, "trim_end")));
            }
        }
        Map<String, Object> wmf = readJson(Layout.dir("watermark-folders.json"));
        if (wmf != null) WM_FOLDERS.addAll(U.list(wmf.get("folders")));
        Map<String, Object> lay = readJson(layoutPath());
        if (lay != null) LAYOUT.putAll(U.clean(lay));
        loadDir(Layout.dir("ideas"), IDEAS);
        for (Path f : sortedJson(Layout.dir("sites"))) {
            Map<String, Object> s = readJson(f);
            if (s != null && U.truthy(s, "id") && !Config.BUILTIN_SITES.containsKey(U.str(s, "id"))) {
                Map<String, Object> site = U.clean(s);
                Layout.renameKeys(site, "site");
                site.put("custom", true);
                CUSTOM_SITES.put(U.str(s, "id"), site);
            }
        }
        for (Path f : sortedJson(Layout.dir("projects"))) {
            Map<String, Object> p = readJson(f);
            if (p != null && U.truthy(p, "id")) { Map<String, Object> x = U.clean(p); Layout.renameKeys(x, "project"); PROJECTS.put(U.str(p, "id"), x); }
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Layout.dir("reels"))) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = readReel(folder);
            if (r != null) REELS.put(U.str(r, "id"), r);
        }
        Cards.migrate();   // older lists of Catalog videos → video cards
        Story.refsToImagesAll();   // "In this scene" ticks → each scene's Images
    }

    /** One video from its folder (reel.json, its clips in order, script and posting state), or null. */
    static Map<String, Object> readReel(Path folder) {
        Map<String, Object> r = readJson(folder.resolve("reel.json"));
        if (r == null || !U.truthy(r, "id")) return null;
        r = U.clean(r);
        r.put("folder", folder.getFileName().toString());
        if (!U.truthy(r, "project")) r.put("project", U.str(r, "style"));   // older files said "style"
        r.remove("style");
        List<Object> clips = new ArrayList<>(), damaged = new ArrayList<>();
        for (Object cid : U.list(r.get("clip_order"))) {
            Path cf = folder.resolve("clips").resolve(cid + ".json");
            Map<String, Object> c = readJson(cf);
            if (c == null && Files.exists(cf)) {   // (code review 2026-12-02 #15) damaged: its latest saved version that reads
                c = latestVersion(cf);
                System.err.println("Scene file " + udRel(cf) + " couldn't be read: " + (c != null ? "using its latest saved version" : "no saved version reads either; its id is kept in the video's order"));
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
        for (String p : PLATFORMS) {
            Map<String, Object> byAcc = new LinkedHashMap<>();
            for (Path f : sortedJson(folder.resolve("publish").resolve(p)))
                byAcc.put(f.getFileName().toString().replaceFirst("\\.json$", ""), U.clean(readJson(f, Map.of())));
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
        Map<String, Object> x = readJson(f);
        if (x != null && U.truthy(x, key)) into.put(U.str(x, key), U.clean(x));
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
            U.deleteQuietly(legacy);
        }
        if (changedReel) saveReel(r);
        U.deleteQuietly(statsFile);
    }

    // ------------------------------------------------------------ saving
    public static void saveProject(Map<String, Object> p) { writeJson(projectPath(U.str(p, "id")), p); }

    public static void saveScript(Map<String, Object> reel) { writeText(reelDir(reel).resolve("script.md"), U.str(reel, "script")); }

    public static void saveReel(Map<String, Object> reel) {
        for (Map<String, Object> c : ClipNames.fill(reel)) saveClip(reel, c);   // (2026-12-08) a new clip keeps a name of its own: moving it never renames it
        Map<String, Object> body = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!List.of("clips", "folder", "script", "publish", "damaged_clips").contains(k)) body.put(k, v); });
        List<Object> order = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) order.add(c.get("id"));
        for (Object d : U.list(reel.get("damaged_clips"))) if (!order.contains(d)) order.add(d);   // scenes whose file couldn't be read (2026-12-02)
        body.put("clip_order", order);
        writeJson(reelDir(reel).resolve("reel.json"), body);
    }

    public static void saveClip(Map<String, Object> reel, Map<String, Object> clip) {
        if (U.str(clip, "name").isBlank()) for (Map<String, Object> c : ClipNames.fill(reel)) if (c != clip) writeJson(clipPath(reel, U.str(c, "id")), c);   // (2026-12-08) never left unnamed
        writeJson(clipPath(reel, U.str(clip, "id")), clip);
    }

    public static void savePublish(Map<String, Object> reel, String platform, String accountId) {
        writeJson(publishPath(reel, platform, accountId), U.map(U.map(U.map(reel.get("publish")).get(platform)).get(accountId)));
    }

    /** First run: create user-data/ with the example projects. */
    public static void seedDefaults() throws IOException {
        Path styles = ud().resolve("styles"), projects = ud().resolve("projects");
        if (Files.isDirectory(styles) && !Files.exists(projects) && !Files.exists(Layout.dir("projects"))) Files.move(styles, projects);   // "styles" were renamed "projects"
        Layout.migrate();   // an older user-data/ moves into folders (settings, work, branding, media, catalog)
        if (Config.tool()) {   // one tool on its own: its settings only; its own folders are made when it saves
            if (!Files.exists(settingsPath())) writeJson(settingsPath(), DEFAULT_SETTINGS);
            return;
        }
        for (String d : List.of("projects", "sites", "reels", "downloads", "versions", "images", "ideas")) Files.createDirectories(Layout.dir(d));
        if (!Files.exists(settingsPath())) writeJson(settingsPath(), DEFAULT_SETTINGS);
        // examples in Captions & hashtags, once (removing them doesn't bring them back)
        Map<String, Object> st = U.clean(readJson(settingsPath(), Map.of()));
        if (!U.truthy(st, "library_examples")) {
            for (Object o : U.list(U.map(readJson(Config.DEFAULTS.resolve("library.json"), Map.of())).get("items"))) {
                Map<String, Object> x = new LinkedHashMap<>(U.map(o));
                Path f = Layout.dir("library").resolve(U.str(x, "id") + ".json");
                if (Files.exists(f)) continue;
                x.put("demo", true);
                x.put("created", U.stamp());
                writeJson(f, x);
            }
            st.put("library_examples", true);
            writeJson(settingsPath(), st);
        }
        // example projects, once, and only into an empty projects folder (code review 2026-12-02 #1: this used to
        // look in the old user-data/projects/, find nothing, and write the examples over the owner's on every start)
        if (!U.truthy(st, "project_examples")) {
            if (sortedJson(Layout.dir("projects")).isEmpty()) {
                for (Path f : sortedJson(Config.DEFAULTS.resolve("projects"))) {
                    Map<String, Object> p = readJson(f);
                    if (p != null) writeJson(projectPath(U.str(p, "id")), U.clean(p));
                }
            }
            st.put("project_examples", true);
            writeJson(settingsPath(), st);
        }
    }
}
