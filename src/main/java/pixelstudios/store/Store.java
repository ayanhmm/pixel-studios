package pixelstudios.store;

import java.util.Collections;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
 *   site-marks/&lt;site-id&gt;.json                  where a site puts its watermark, as the user set it (else the site's config file)
 *   reels/&lt;reel-folder&gt;/reel.json, script.md, clips/&lt;clip-id&gt;.json, final.mp4, final--&lt;format&gt;.mp4,
 *                         publish/&lt;platform&gt;/&lt;account-id&gt;.json   (one per Instagram account / YouTube channel)
 *   accounts/&lt;platform&gt;/&lt;account-id&gt;.json, youtube-client.json   (sign-ins: private, never versioned)
 *   downloads/                                 inbox (the browser saves here)
 *   downloads/&lt;site&gt;/&lt;reel-folder&gt;/          originals
 *   versions/&lt;path&gt;/&lt;time&gt;.json              earlier versions of each file
 * </pre>
 *
 * <p>Saving: a page edit sent with the header {@code X-Defer: 1} (typing a title, a caption, a clip idea, pinning…) changes the
 * model at once but its files wait in {@code StoreChanges} until the user presses Save, autosave runs, or any real action
 * (create, build, upload, delete, …) arrives: that saves everything waiting first. Background work (downloads, uploads,
 * sign-ins) and API calls without the header write straight away. Private files never wait.
 *
 * <p>Changes: every change bumps {@link StoreChanges#rev()}; {@code GET /api/outline?since=<rev>} uses it to send only what changed.
 */
public final class Store {
    private Store() {}

    public static final int FORMAT = 1;          // written into every JSON file as "_v"
    public static final int KEEP_VERSIONS = 20;  // earlier versions kept per file
    public static final List<String> PLATFORMS = List.of("instagram", "youtube");
    /** One lock for the whole model, like the original's single RLock (Java monitors are re-entrant). */
    public static final Object LOCK = new Object();

    private static final Map<String, Map<String, Object>> projects = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> PROJECTS = Collections.unmodifiableMap(projects);
    /** id -> reel; reel.clips = list of clips in order, reel.publish = {platform: {account id: record}}, plus folder and script. */
    private static final Map<String, Map<String, Object>> reels = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> REELS = Collections.unmodifiableMap(reels);
    private static final Map<String, Map<String, Object>> customSites = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> CUSTOM_SITES = Collections.unmodifiableMap(customSites);
    /** The Idea Board: id -> idea (user-data/work/ideas/<id>.json). */
    private static final Map<String, Map<String, Object>> ideas = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> IDEAS = Collections.unmodifiableMap(ideas);
    /** {folders: [names in menu order, empty ones too], order: [project ids in menu order]}; the folder itself is on each project. */
    private static final Map<String, Object> layout = new LinkedHashMap<>();
    public static final Map<String, Object> LAYOUT = Collections.unmodifiableMap(layout);
    /** site id -> the watermark areas the user set for it: [{label, x, y, w, h}] in % of the picture. */
    private static final Map<String, List<Object>> siteMarks = new LinkedHashMap<>();
    public static final Map<String, List<Object>> SITE_MARKS = Collections.unmodifiableMap(siteMarks);
    /** site id -> {shape: areas} where its watermark sits elsewhere in that shape of video (a landscape download, say). */
    private static final Map<String, Map<String, Object>> siteShapeMarks = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> SITE_SHAPE_MARKS = Collections.unmodifiableMap(siteShapeMarks);
    /** site id -> {start, end}: seconds the site's videos carry a mark at their start / end (an intro logo, an end card). */
    private static final Map<String, Map<String, Object>> siteTrims = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> SITE_TRIMS = Collections.unmodifiableMap(siteTrims);
    /** The owner's own watermarks (Brand): id -> {id, name, kind, image, text, color, created}. */
    private static final Map<String, Map<String, Object>> watermarks = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> WATERMARKS = Collections.unmodifiableMap(watermarks);
    /** The watermark folders in order, empty ones too (user-data/branding/watermark-folders.json); the folder itself is on each watermark. */
    private static final List<Object> wmFolders = new ArrayList<>();
    public static final List<Object> WM_FOLDERS = Collections.unmodifiableList(wmFolders);
    /** Sites: site id -> the owner's own limit and icon (Sites), and -> {times: [epoch seconds]} of what came from it. */
    private static final Map<String, Map<String, Object>> siteSettings = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> SITE_SETTINGS = Collections.unmodifiableMap(siteSettings);
    private static final Map<String, Map<String, Object>> siteUsage = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> SITE_USAGE = Collections.unmodifiableMap(siteUsage);
    /** The caption &amp; hashtag library (Extras): id -> {id, kind, name, text}. */
    private static final Map<String, Map<String, Object>> library = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> LIBRARY = Collections.unmodifiableMap(library);
    /** The owner's audio and pictures in Connections (Library): id -> entry. */
    private static final Map<String, Map<String, Object>> audio = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> AUDIO = Collections.unmodifiableMap(audio);
    private static final Map<String, Map<String, Object>> images = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> IMAGES = Collections.unmodifiableMap(images);
    private static final Map<String, Map<String, Object>> videos = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> VIDEOS = Collections.unmodifiableMap(videos);
    public static Path siteMarksPath(String siteId) { return Layout.dir("site-marks").resolve(siteId + ".json"); }
    public static Path layoutPath() { return Layout.dir("project-layout.json"); }
    public static void saveLayout() { StoreFiles.writeJson(layoutPath(), LAYOUT); }

    static final DateTimeFormatter VERSION_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    static final Map<String, Object> DEFAULT_SETTINGS =
            Util.obj(Keys.WATCH_FOLDERS, new ArrayList<>(), Keys.FFMPEG_THREADS, 2L, Keys.ACCEPT_UNKNOWN_SOURCE, true, Keys.AUTOSAVE, 60L);

    // ------------------------------------------------------------ paths
    public static Path ud() { return Config.ud(); }
    public static Path settingsPath() { return Layout.dir("settings.json"); }
    public static Path projectPath(String id) { return Layout.dir("projects").resolve(fileId(id) + ".json"); }
    public static Path customSitePath(String id) { return Layout.dir("sites").resolve(fileId(id) + ".json"); }
    /** A scene as it is in the studio now, found again by id, or null when it (or its video) was deleted: for a long job
     *  saving its result after working outside the lock (code review 2026-12-02 #13: a video deleted meanwhile was
     *  written back, and came back). Its result goes into this copy. Under the lock. */
    public static Map<String, Object> sceneNow(String rid, String cid) {
        Map<String, Object> reel = REELS.get(rid);
        return reel == null ? null : Records.findClip(reel, cid);
    }
    /** An id that names a file: letters, digits, - and _ only (code review 2026-12-02 #12: an id like ../../settings/settings
     *  wrote outside its folder). Anything else is refused here, whoever asked. */
    public static boolean okId(String id) { return id != null && id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,99}"); }
    static String fileId(String id) {
        if (!okId(id)) throw new IllegalArgumentException("Not a usable id: " + Util.cut(String.valueOf(id), 40));
        return id;
    }
    public static Path reelDir(Map<String, Object> reel) { return Layout.dir("reels").resolve(Util.str(reel, Keys.FOLDER)); }
    public static Path clipPath(Map<String, Object> reel, String cid) { return reelDir(reel).resolve("clips").resolve(cid + ".json"); }
    public static Path publishPath(Map<String, Object> reel, String p, String accountId) {
        return reelDir(reel).resolve("publish").resolve(p).resolve(accountId + ".json");
    }

    public static String reelSiteId(Map<String, Object> reel) {
        String s = Util.str(Records.project(reel), Keys.SITE);   // the site this video was made on (kept if the project's changed later)
        return s.isEmpty() ? "unknown-site" : s;
    }

    /** Inbox = user-data/downloads/; a reel's originals = user-data/downloads/&lt;site&gt;/&lt;reel-folder&gt;/. */
    public static Path downloadsDir(Map<String, Object> reel) {
        Path inbox = ud().resolve("downloads");
        return reel == null ? inbox : inbox.resolve(reelSiteId(reel)).resolve(Util.str(reel, Keys.FOLDER));
    }

    public static String udRel(Path p) { return ud().relativize(p.toAbsolutePath().normalize()).toString().replace('\\', '/'); }

    // ------------------------------------------------------------ changing the model (under LOCK)
    // The collections above are read-only views (never copies) of what these change.
    public static void putProject(String id, Map<String, Object> value) { projects.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeProject(String id) { return projects.remove(id); }
    public static void putReel(String id, Map<String, Object> value) { reels.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeReel(String id) { return reels.remove(id); }
    public static void putCustomSite(String id, Map<String, Object> value) { customSites.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeCustomSite(String id) { return customSites.remove(id); }
    public static void putIdea(String id, Map<String, Object> value) { ideas.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeIdea(String id) { return ideas.remove(id); }
    public static void putWatermark(String id, Map<String, Object> value) { watermarks.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeWatermark(String id) { return watermarks.remove(id); }
    public static void putCaptionCard(String id, Map<String, Object> value) { library.put(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeCaptionCard(String id) { return library.remove(id); }
    public static void putAudio(String id, Map<String, Object> value) { audio.put(id, value); }
    /** Only if there is none yet. */
    public static void addAudio(String id, Map<String, Object> value) { audio.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeAudio(String id) { return audio.remove(id); }
    public static void putImage(String id, Map<String, Object> value) { images.put(id, value); }
    /** Only if there is none yet. */
    public static void addImage(String id, Map<String, Object> value) { images.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeImage(String id) { return images.remove(id); }
    public static void putVideo(String id, Map<String, Object> value) { videos.put(id, value); }
    /** Only if there is none yet. */
    public static void addVideo(String id, Map<String, Object> value) { videos.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeVideo(String id) { return videos.remove(id); }
    public static void putSiteMarks(String id, List<Object> value) { siteMarks.put(id, value); }
    /** Only if there is none yet. */
    public static void addSiteMarks(String id, List<Object> value) { siteMarks.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static List<Object> removeSiteMarks(String id) { return siteMarks.remove(id); }
    public static void putSiteShapeMarks(String id, Map<String, Object> value) { siteShapeMarks.put(id, value); }
    /** Only if there is none yet. */
    public static void addSiteShapeMarks(String id, Map<String, Object> value) { siteShapeMarks.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeSiteShapeMarks(String id) { return siteShapeMarks.remove(id); }
    public static void putSiteTrim(String id, Map<String, Object> value) { siteTrims.put(id, value); }
    /** Only if there is none yet. */
    public static void addSiteTrim(String id, Map<String, Object> value) { siteTrims.putIfAbsent(id, value); }
    /** What was there, or null. */
    public static Map<String, Object> removeSiteTrim(String id) { return siteTrims.remove(id); }
    public static void putSiteSettings(String id, Map<String, Object> value) { siteSettings.put(id, value); }
    /** Only if there is none yet. */
    public static void addSiteSettings(String id, Map<String, Object> value) { siteSettings.putIfAbsent(id, value); }
    public static void putSiteUsage(String id, Map<String, Object> value) { siteUsage.put(id, value); }
    public static void putLayout(String key, Object value) { layout.put(key, value); }
    public static void putAllLayout(Map<String, Object> saved) { layout.putAll(saved); }
    public static void addWatermarkFolder(String name) { wmFolders.add(name); }
    /** The whole list, in its new order. */
    public static void setWatermarkFolders(List<?> names) {
        wmFolders.clear();
        wmFolders.addAll(names);
    }
    /** Everything out of memory, before it is read again. */
    public static void clearAll() {
        projects.clear(); reels.clear(); customSites.clear(); ideas.clear(); layout.clear();
        siteMarks.clear(); siteShapeMarks.clear(); siteTrims.clear(); watermarks.clear(); wmFolders.clear();
        siteSettings.clear(); siteUsage.clear(); library.clear(); audio.clear(); images.clear(); videos.clear();
    }
}
