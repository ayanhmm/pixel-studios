package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Add-ons (2026-12-03, Ayan): bigger tools not every owner needs live in folders of their own, in
 * {@code Pixel Studios/user-additional-features/<folder>} (the voice studio, the drawing desk), or in a group folder
 * there, or in the folder an add-on there "holds" ({@code open apis/user-accessible-apis/<api>/…}). A folder in its place is
 * used; one that isn't leaves the studio without that tool (its buttons say how to get it). Read once at start: add or
 * remove a folder, then restart.
 *
 * <p>A folder has {@code addon.json}: {@code {id, name, what, holds?: "user-accessible-…", server?: "<class>", scripts?: [paths], styles?: [paths],
 * standalone?: "<path>"}}. Its {@code server/*.java} are built with the studio (run.sh) in this package; the class named
 * {@code server} implements {@link Server} (and any other interface here it offers). Its page files are served at
 * {@code /addons/<id>/<path>}, and the page loads its scripts and styles. A folder taken away leaves its built classes
 * behind until the next build: only the folder decides. A folder's own {@code settings.txt} and {@code logos/} count too.
 */
public final class AddOns {
    private AddOns() {}

    /** An add-on's server part. */
    interface Server {
        /** Its API routes (outside the studio's lock), or null when the request isn't one of them. */
        default Api.Resp route(Api.Req q) throws Exception { return null; }
        /** Run once at start. */
        default void start() {}
        /** Whether this request's body is a file to stream to disk (an upload). */
        default boolean isUpload(String method, List<String> parts) { return false; }
        /** Files of the studio's data it lets the browser fetch: extension (".glb") → the one folder they may be in. */
        default Map<String, Path> served() { return Map.of(); }
        /** Ready movements it brings to Catalog → Templates → Movements while it is installed (the 3D player's). */
        default List<Map<String, Object>> movements() { return List.of(); }
        /** Ready poses it brings to Catalog → Templates → Poses while it is installed (2026-12-09: the 3D player's). */
        default List<Map<String, Object>> poses() { return List.of(); }
        /** (2026-12-09) Fields of a video this add-on keeps (e.g. the cover maker's cover), and what's wrong with a value of
         *  one (null: fine). The studio keeps such a field wherever the video goes (import, duplicate, backup). */
        default java.util.Set<String> videoFields() { return java.util.Set.of(); }
        default String videoFieldError(String field, Object v) { return null; }
        /** The field as a video document writes it (ids of the video's pictures and scenes as names and numbers, so a copy
         *  in another video or studio finds its own), and back: problems get what was left out, and why. checking: a
         *  document being checked, its pictures and scenes may not be made yet. */
        default Object videoFieldOut(String field, Object v, Map<String, Object> reel) { return v; }
        default Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) { return v; }
        /** Movable aspects it brings to Catalog → Templates → Movable aspects (the 3D player's fingers, toes, face shapes). */
        default List<Map<String, Object>> aspects() { return List.of(); }
        /** What it adds to the studio's config as the page gets it. */
        default Map<String, Object> config() { return Map.of(); }
        /** (2026-12-08) Its own files of a studio video, which go into Recently deleted with the video (and come back with it). */
        default List<Path> reelFiles(Map<String, Object> reel) { return List.of(); }
        /** (2026-12-09) Folders of the add-on's own catalog in user-data (the cover maker's templates), kept in a full backup
         *  like Catalog → Templates and brought back where the add-on is installed (never over a file that's there). */
        default List<Path> backupDirs() { return List.of(); }
    }

    /**
     * An open API (2026-12-03, Ayan): a free online library in a folder of its own (user-additional-features/open apis/).
     * Its page part adds its card under ＋ Add → Online libraries; here are its routes and what Generate can fetch from it.
     */
    interface OpenApi {
        /** Its routes, answered outside the studio's lock (a search waits on the site), or null when it isn't one of them. */
        Api.Resp ask(Api.Req q);
        /** What Generate can fetch: [{id (its Connections entry), medium: image | video, order, things_only?, things_only_why?, options}]. */
        List<Map<String, Object>> searches();
        /** A search's starting query for a card's slot (place, characters.0…), and what stays whatever the options say. */
        default Map<String, String> starting(String via, String key) { return Map.of(); }
        default Map<String, String> fixed(String via) { return Map.of(); }
        /** Runs a search: {results: [...]}. */
        Api.Resp search(String via, Map<String, String> q);
        /** Another slot word to try when nothing was found (a looser search), or null. */
        default String wider(String via, String key, Map<String, Object> opts) { return null; }
        /** A result's file to look at. */
        default Found file(String via, Map<String, Object> x) throws IOException {
            String url = U.str(x, "thumb"), low = url.toLowerCase(java.util.Locale.ROOT);
            return new Found(url, U.str(x, "name"), low.contains(".png") ? ".png" : low.contains(".svg") ? ".svg" : ".jpg");
        }
        /** Saves a result into the Catalog the way its own Save does: {image: …} or {video: …}. */
        Api.Resp keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts);
    }

    record Found(String url, String name, String ext) {}

    /** What the studio asks of a platform videos are posted to (2026-12-04, Ayan): a folder of its own in the publishing
     *  add-on (publishing/user-accessible-dashboards/<platform>/). Without it the studio keeps the platform's name, its
     *  accounts and what was posted; everything else there says {@link #NO_PUBLISH}. */
    interface Platform {
        /** Which one: an id of {@link Store#PLATFORMS}. */
        String platform();
        /** A post record's own settings (its caption, title…): kept when the post is forgotten or marked by hand. */
        List<String> recordFields();
        /** What would be sent for a video to one account. */
        Map<String, Object> details(Map<String, Object> reel, String accountId);
        /** The part of those that lists of videos carry (GET /api/outline). */
        default Map<String, Object> brief(Map<String, Object> details) { return Map.of(); }
        /** Why this built video can't go there, or "". */
        default String unsuitable(Map<String, Object> reel) { return ""; }
        /** What it adds to a video as the page gets it (out, its publish records already in it). */
        default void decorate(Map<String, Object> reel, Map<String, Object> out) {}
        /** What the page may see of one of its accounts (never tokens or secrets), added to the studio's names for it. */
        default void account(Map<String, Object> account, Map<String, Object> out) {}
        /** What it adds to the state the page gets. */
        default Map<String, Object> state() { return Map.of(); }
        /** Its settings of a project, and those of them that are text. */
        default List<String> projectFields() { return List.of(); }
        default List<String> projectText() { return List.of(); }
        /** The studio's project setting they're written after (a project's file keeps one order). */
        default String projectFieldsAfter() { return "thumb_pool"; }
        /** Why its settings in a New/Edit project body can't be used (the whole message), or null. */
        default String projectError(Map<String, Object> body) { return null; }
        /** Its settings from a project document into the body, each checked; note(key, what's wrong) for one left out. */
        default void importProject(Map<String, Object> in, Map<String, Object> body, BiConsumer<String, String> note) {}
        /** An outside sign-in sent the browser back (/?state=…): the page to show, or null when it isn't its own. */
        default byte[] signInReturn(Map<String, String> query) { return null; }
    }

    /** The publishing add-on's: a post scheduled for the studio is due (the schedule is already taken off its record;
     *  call under the lock; the record is saved after). */
    interface Scheduler { void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now); }

    /** What a missing publishing add-on, or a missing platform of it, says (2026-12-04, Ayan). */
    static final String NO_PUBLISH = "Publishing cannot connect. Ask the administrator.";

    /** The watermarks add-on's (user-additional-features/watermarks/): the owner's own watermarks. The studio keeps the
     *  saved files and the settings that name them ({@link Brand}); everything else about them is the add-on's, and
     *  without it says {@link #NO_WATERMARKS}. */
    interface Watermarks {
        /** What to add to one clip's picture in a build: its watermarks in turn, turning [in] into [out]. Pictures need
         *  inputs of their own (added to inputs, the first one's number is next); temp: files to delete after. */
        String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException;
        /** The watermark folders in order, empty ones too. */
        List<String> folders();
        /** A picture picked up from downloads for a watermark that was waiting for one. */
        void attachPicture(Map<String, Object> mark, Path src) throws IOException;
    }

    /** What a missing watermarks add-on says (2026-12-04, Ayan). */
    static final String NO_WATERMARKS = "Watermarks cannot connect. Ask the administrator.";

    /** The installed watermarks add-on, or null. */
    static Watermarks watermarks() { return as("watermarks", Watermarks.class); }

    /** The installed platforms (none without the publishing add-on itself). */
    static List<Platform> platforms() {
        List<Platform> out = new ArrayList<>();
        if (has("publishing")) for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof Platform p) out.add(p);
        return out;
    }

    /** That platform's add-on, or null when it (or publishing) isn't installed. */
    static Platform platform(String id) {
        for (Platform p : platforms()) if (p.platform().equals(id)) return p;
        return null;
    }

    /** The installed open APIs' searches, in their order. */
    static List<Map<String, Object>> searches() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o) out.addAll(o.searches());
        out.sort(java.util.Comparator.comparingDouble((Map<String, Object> m) -> U.num(m, "order")));
        return out;
    }

    /** The installed open API that has this search, or null. */
    static OpenApi searching(String via) {
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o)
            for (Map<String, Object> s : o.searches()) if (U.str(s, "id").equals(via)) return o;
        return null;
    }

    static Api.Resp openApi(Api.Req q) {
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o) {
            Api.Resp r = o.ask(q);
            if (r != null) return r;
        }
        return null;
    }

    /** The 3D player's: a scene about to be rendered gets what its 3D characters need (the runtime, three.js, the models) put inside it. */
    interface SceneHtml { String expand(String html) throws IOException; }

    /** The voice studio's: a made voice with a voice card's effects on it (a new WAV). */
    interface VoiceEffects { Path apply(Path wav, Map<String, Object> fx) throws IOException, InterruptedException; }

    record AddOn(String id, String name, Path folder, Map<String, Object> manifest, Server server, String problem) {}

    static final Map<String, AddOn> ON = new LinkedHashMap<>();

    /** Where they live (tests point it elsewhere: PIXEL_STUDIOS_ADDONS). */
    static Path dir() {
        String env = System.getenv("PIXEL_STUDIOS_ADDONS");
        return env != null && !env.isBlank() ? Path.of(env) : Config.APP.resolve("user-additional-features");
    }

    /** The folders that are add-ons, only in their proper places: directly in user-additional-features/ with an
     *  addon.json; or, where such an add-on names a folder of its own in "holds" (user-accessible-…), directly in that
     *  one (and so on down). A folder put anywhere else is ignored (run.sh builds by the same rule). */
    public static List<Path> folders() {
        List<Path> out = new ArrayList<>();
        for (Path f : inside(dir())) collect(f, 0, out);
        out.sort(null);   // an outer folder before the ones inside it
        return out;
    }

    private static void collect(Path f, int depth, List<Path> out) {
        if (depth > 4 || !Files.isRegularFile(f.resolve("addon.json"))) return;
        out.add(f);
        String holds;
        try { holds = U.str(U.map(Json.parse(Files.readString(f.resolve("addon.json")))), "holds"); }
        catch (IOException | RuntimeException e) { return; }   // (load() says its addon.json can't be read)
        if (holds.matches("user-accessible-[a-z-]{1,40}")) for (Path g : inside(f.resolve(holds))) collect(g, depth + 1, out);
    }

    private static List<Path> inside(Path d) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) { for (Path f : ds) if (Files.isDirectory(f)) out.add(f); }
        catch (IOException e) { System.err.println("Add-ons: " + e.getMessage()); }
        return out;
    }

    /** An installed add-on's logo for a Connections entry (its logos/<id>.png) as the page asks for it, or "". */
    static String logo(String id) {
        for (AddOn a : ON.values()) if (a.problem() == null && Files.isRegularFile(a.folder().resolve("logos").resolve(id + ".png"))) return "/addons/" + a.id() + "/logos/" + id + ".png";
        return "";
    }

    /** Each folder with an addon.json, its server part made. */
    static synchronized void load() {
        ON.clear();
        for (Path f : folders()) {
            Map<String, Object> m;
            try { m = U.map(Json.parse(Files.readString(f.resolve("addon.json")))); }
            catch (IOException | RuntimeException e) { System.err.println("Add-on " + f.getFileName() + ": its addon.json can't be read: " + e.getMessage()); continue; }
            String id = U.str(m, "id");
            if (!id.matches("[a-z0-9][a-z0-9-]{1,40}")) { System.err.println("Add-on " + f.getFileName() + ": its id must be lower-case letters, digits and -"); continue; }
            Server server = null;
            String problem = null;
            if (U.truthy(m, "server")) {
                try {
                    Object o = Class.forName(U.str(m, "server")).getDeclaredConstructor().newInstance();
                    if (o instanceof Server s) server = s; else problem = "its server class isn't an add-on";
                } catch (ReflectiveOperationException | LinkageError e) { problem = "its server part isn't built (the studio's run.sh builds it)"; }
            }
            if (problem != null) System.err.println("Add-on " + id + ": " + problem);
            ON.put(id, new AddOn(id, U.truthy(m, "name") ? U.str(m, "name") : id, f, m, server, problem));
        }
        if (!ON.isEmpty()) System.out.println("Add-ons: " + String.join(", ", ON.values().stream().map(AddOn::name).toList()));
    }

    static void start() { for (AddOn a : ON.values()) if (a.server() != null) try { a.server().start(); } catch (RuntimeException e) { System.err.println("Add-on " + a.id() + ": " + e.getMessage()); } }

    /** What a missing agent-autopilot add-on says (2026-12-03, Ayan). */
    static final String NO_AGENT = "Agent autopilot cannot connect. With it, an AI agent can write your scripts, build your videos and manage your library for you. Ask the administrator.";

    /** The instructions AI agents read (the agent autopilot add-on's agents/ folder), or null when it isn't installed. */
    static Path agentDocs() { return has("agent-autopilot") ? folder("agent-autopilot").resolve("agents") : null; }

    static boolean has(String id) { AddOn a = ON.get(id); return a != null && a.problem() == null; }

    /** An installed add-on's folder (its own files: the drawing desk's ready-made shapes…), or a path that isn't there. */
    static Path folder(String id) { AddOn a = ON.get(id); return a != null ? a.folder() : dir().resolve(id); }

    /** What an installed add-on's server part offers as kind, or null. */
    static <T> T as(String id, Class<T> kind) {
        AddOn a = ON.get(id);
        return a != null && a.problem() == null && kind.isInstance(a.server()) ? kind.cast(a.server()) : null;
    }

    static Api.Resp route(Api.Req q) throws Exception {
        for (AddOn a : ON.values()) if (a.server() != null) { Api.Resp r = a.server().route(q); if (r != null) return r; }
        return null;
    }

    /** The folder an installed add-on lets files of this extension be fetched from (/user-data/…), or null. */
    static Path served(String ext) {
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) { Path p = a.server().served().get(ext); if (p != null) return p; }
        return null;
    }

    /** What the installed add-ons keep of this video outside its folder. */
    public static List<Path> reelFiles(Map<String, Object> reel) {
        List<Path> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.server() != null) out.addAll(a.server().reelFiles(reel));
        return out;
    }

    public static List<Path> backupDirs() {
        List<Path> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().backupDirs());
        return out;
    }
    /** The user-data paths (relative, "/") under which an installed add-on's backed-up catalog may be written back. */
    public static List<String> backupRels() {
        Path ud = Config.UD.toAbsolutePath().normalize();
        List<String> out = new ArrayList<>();
        for (Path p : backupDirs()) { Path n = p.toAbsolutePath().normalize(); if (n.startsWith(ud) && !n.equals(ud)) out.add(ud.relativize(n).toString().replace('\\', '/') + "/"); }
        return out;
    }
    /** (2026-12-08) The top folders of user-data the installed add-ons keep their files in (from what they serve), e.g. "film-editor". */
    public static java.util.Set<String> dataRoots() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        Path ud = Config.UD.toAbsolutePath().normalize();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null)
            for (Path p : a.server().served().values()) {
                Path n = p.toAbsolutePath().normalize();
                if (n.startsWith(ud) && !n.equals(ud)) out.add(ud.relativize(n).getName(0).toString());
            }
        return out;
    }

    static Map<String, Object> config() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.putAll(a.server().config());
        return out;
    }

    /** The movable aspects the installed add-ons bring. */
    static List<Map<String, Object>> aspects() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().aspects());
        return out;
    }

    /** The movements the installed add-ons bring. */
    static List<Map<String, Object>> movements() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().movements());
        return out;
    }

    /** (2026-12-09) The video fields the installed add-ons keep (cover…). */
    static java.util.Set<String> videoFields() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().videoFields());
        return out;
    }
    /** What's wrong with an add-on's video field (null: fine, or no installed add-on knows it: then it's kept as it is). */
    static String videoFieldError(String field, Object v) {
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null && a.server().videoFields().contains(field)) return a.server().videoFieldError(field, v);
        return null;
    }
    private static Server fieldOwner(String field) {
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null && a.server().videoFields().contains(field)) return a.server();
        return null;
    }
    static Object videoFieldOut(String field, Object v, Map<String, Object> reel) { Server o = fieldOwner(field); return o == null ? v : o.videoFieldOut(field, v, reel); }
    static Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        Server o = fieldOwner(field); return o == null ? v : o.videoFieldIn(field, v, reel, sceneIds, checking, problems);
    }
    /** The poses the installed add-ons bring. */
    static List<Map<String, Object>> poses() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().poses());
        return out;
    }

    static boolean isUpload(String method, List<String> parts) {
        for (AddOn a : ON.values()) if (a.server() != null && a.server().isUpload(method, parts)) return true;
        return false;
    }

    /** For the page: each one, its scripts and styles to load. */
    static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (AddOn a : ON.values()) {
            List<Object> scripts = new ArrayList<>(), styles = new ArrayList<>();
            for (Object s : U.list(a.manifest().get("scripts"))) scripts.add("/addons/" + a.id() + "/" + s);
            for (Object s : U.list(a.manifest().get("styles"))) styles.add("/addons/" + a.id() + "/" + s);
            Map<String, Object> o = U.obj("id", a.id(), "name", a.name(), "folder", dir().relativize(a.folder()).toString(), "what", U.str(a.manifest(), "what"), "scripts", scripts, "styles", styles);
            if (a.problem() != null) o.put("problem", a.problem());
            out.add(o);
        }
        return out;
    }

    /** A page file of an add-on (/addons/<id>/<path>), inside its folder only (never its server code or its user-data/); null when there's none. */
    static Path file(String id, String rel) {
        AddOn a = ON.get(id);
        if (a == null || rel.isBlank()) return null;
        Path f = a.folder().resolve(rel).normalize();
        if (!f.startsWith(a.folder().normalize()) || !Files.isRegularFile(f)) return null;
        for (Path part : a.folder().normalize().relativize(f)) if (part.toString().equals("server") || part.toString().equals("user-data")) return null;   // (its own, or an add-on's inside it)
        return f;
    }
}
