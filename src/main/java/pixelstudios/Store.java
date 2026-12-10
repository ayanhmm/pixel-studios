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
    public static void saveLayout() { StoreFiles.writeJson(layoutPath(), LAYOUT); }

    static final DateTimeFormatter VERSION_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    public static final Map<String, Object> DEFAULT_SETTINGS =
            U.obj("watch_folders", new ArrayList<>(), "ffmpeg_threads", 2L, "accept_unknown_source", true, "autosave", 60L);

    // ------------------------------------------------------------ paths
    public static Path ud() { return Config.UD; }
    public static Path settingsPath() { return Layout.dir("settings.json"); }
    public static Path projectPath(String id) { return Layout.dir("projects").resolve(fileId(id) + ".json"); }
    public static Path customSitePath(String id) { return Layout.dir("sites").resolve(fileId(id) + ".json"); }
    /** A scene as it is in the studio now, found again by id, or null when it (or its video) was deleted: for a long job
     *  saving its result after working outside the lock (code review 2026-12-02 #13: a video deleted meanwhile was
     *  written back, and came back). Its result goes into this copy. Under the lock. */
    public static Map<String, Object> sceneNow(String rid, String cid) {
        Map<String, Object> reel = REELS.get(rid);
        return reel == null ? null : Model.findClip(reel, cid);
    }
    /** An id that names a file: letters, digits, - and _ only (code review 2026-12-02 #12: an id like ../../settings/settings
     *  wrote outside its folder). Anything else is refused here, whoever asked. */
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
}
