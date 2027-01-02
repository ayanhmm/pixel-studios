package pixelstudios.addons;

import pixelstudios.util.Log;
import java.util.Collections;
import pixelstudios.util.Keys;
import pixelstudios.config.AddOnFolders;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Add-ons (2026-12-03, owner): bigger tools not every owner needs live in folders of their own, in
 * {@code Pixel Studios/user-additional-features/<folder>} (the voice studio, the drawing desk), or in a group folder
 * there, or in the folder an add-on there "holds" ({@code open apis/user-accessible-apis/<api>/…}). A folder in its place is
 * used; one that isn't leaves the studio without that tool (its buttons say how to get it). Read once at start: add or
 * remove a folder, then restart.
 *
 * <p>A folder has {@code addon.json}: {@code {id, name, what, holds?: "user-accessible-…", server?: "<class>", scripts?: [paths], styles?: [paths],
 * standalone?: "<path>"}}. Its {@code server/*.java} are built with the studio (run.sh) in this package; the class named
 * {@code server} implements {@link Server} (and any other interface here it offers). Its page files are served at
 * {@code /addons/<id>/<path>}, and the page loads its scripts and styles. A folder taken away leaves its built classes
 * behind until the next build: only the folder decides. A folder's own {@code resources/configs/} and {@code logos/} count too.
 */
public final class AddOns {
    private AddOns() {}

    /** An add-on's server part. */
    public interface Server {
        /** Its API routes (outside the studio's lock), or null when the request isn't one of them. */
        default Response route(Request q) throws Exception { return null; }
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
     * An open API (2026-12-03, owner): a free online library in a folder of its own (user-additional-features/open apis/).
     * Its page part adds its card under ＋ Add → Online libraries; here are its routes and what Generate can fetch from it.
     */
    public interface OpenApi {
        /** Its routes, answered outside the studio's lock (a search waits on the site), or null when it isn't one of them. */
        Response ask(Request q);
        /** What Generate can fetch: [{id (its Connections entry), medium: image | video, order, things_only?, things_only_why?, options}]. */
        List<Map<String, Object>> searches();
        /** A search's starting query for a card's slot (place, characters.0…), and what stays whatever the options say. */
        default Map<String, String> starting(String via, String key) { return Map.of(); }
        default Map<String, String> fixed(String via) { return Map.of(); }
        /** Runs a search: {results: [...]}. */
        Response search(String via, Map<String, String> q);
        /** Another slot word to try when nothing was found (a looser search), or null. */
        default String wider(String via, String key, Map<String, Object> opts) { return null; }
        /** A result's file to look at. */
        default Found file(String via, Map<String, Object> x) throws IOException {
            String url = Util.str(x, Keys.THUMB), low = url.toLowerCase(java.util.Locale.ROOT);
            return new Found(url, Util.str(x, Keys.NAME), low.contains(".png") ? ".png" : low.contains(".svg") ? ".svg" : ".jpg");
        }
        /** The API's own server (as set in its config: the real site, a mirror or a stand-in), the one place Generate may
         *  download a result's file from over plain http or a private address (Net.fetchFile); null for none. */
        default String server(String via) { return null; }
        /** Saves a result into the Catalog the way its own Save does: {image: …} or {video: …}. */
        Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts);
    }

    public record Found(String url, String name, String ext) {}

    /** What the studio asks of a platform videos are posted to (2026-12-04, owner): a folder of its own in the publishing
     *  add-on (publishing/user-accessible-dashboards/<platform>/). Without it the studio keeps the platform's name, its
     *  accounts and what was posted; everything else there says {@link #NO_PUBLISH}. */
    public interface Platform {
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
    public interface Scheduler { void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now); }

    /** What a missing publishing add-on, or a missing platform of it, says (2026-12-04, owner). */
    public static final String NO_PUBLISH = "Publishing cannot connect. Ask the administrator.";

    /** The watermarks add-on's (user-additional-features/watermarks/): the owner's own watermarks. The studio keeps the
     *  saved files and the settings that name them ({@link Brand}); everything else about them is the add-on's, and
     *  without it says {@link #NO_WATERMARKS}. */
    public interface Watermarks {
        /** What to add to one clip's picture in a build: its watermarks in turn, turning [in] into [out]. Pictures need
         *  inputs of their own (added to inputs, the first one's number is next); temp: files to delete after. */
        String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException;
        /** The watermark folders in order, empty ones too. */
        List<String> folders();
        /** A picture picked up from downloads for a watermark that was waiting for one. */
        void attachPicture(Map<String, Object> mark, Path src) throws IOException;
    }

    /** What a missing watermarks add-on says (2026-12-04, owner). */
    public static final String NO_WATERMARKS = "Watermarks cannot connect. Ask the administrator.";

    /** The installed watermarks add-on, or null. */
    public static Watermarks watermarks() { return as("watermarks", Watermarks.class); }

    /** The installed platforms (none without the publishing add-on itself). */
    public static List<Platform> platforms() {
        List<Platform> out = new ArrayList<>();
        if (has("publishing")) for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof Platform p) out.add(p);
        return out;
    }

    /** That platform's add-on, or null when it (or publishing) isn't installed. */
    public static Platform platform(String id) {
        for (Platform p : platforms()) if (p.platform().equals(id)) return p;
        return null;
    }

    /** The installed open APIs' searches, in their order. */
    public static List<Map<String, Object>> searches() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o) out.addAll(o.searches());
        out.sort(java.util.Comparator.comparingDouble((Map<String, Object> m) -> Util.num(m, Keys.ORDER)));
        return out;
    }

    /** The installed open API that has this search, or null. */
    public static OpenApi searching(String via) {
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o)
            for (Map<String, Object> s : o.searches()) if (Util.str(s, Keys.ID).equals(via)) return o;
        return null;
    }

    public static Response openApi(Request q) {
        for (AddOn a : ON.values()) if (a.problem() == null && a.server() != null && a.server() instanceof OpenApi o) {
            Response r = o.ask(q);
            if (r != null) return r;
        }
        return null;
    }

    /** The semantic search add-on's (2026-12-13, owner): Catalog items found by what they mean, through an embedder chosen
     *  in Connections → AI agents → Semantic index. The studio's one Catalog search ({@code catalog.CatalogSearch}) asks
     *  it and falls back to words without it; Auto-pilot asks that search, never the add-on. */
    public interface Meaning {
        /** Whether an embedder is chosen, so searches can be by meaning. */
        boolean ready();
        /** The items closest in meaning to the words, best first: [{id, kind (a source id: images, audio, videos or another the owner chose to index), score 0–1}]. Items
         *  changed since they were read are read again first (only those). */
        List<Map<String, Object>> nearest(String words, List<String> kinds, int most) throws IOException;
        /** The score from which a match is close enough to use as it is, rather than make a near copy. */
        default double close() { return 0.75; }
        /** (2026-12-16) The sources (ids, {@link IndexSource}) the owner chose to index; a search of any other source is
         *  by words. An older add-on indexes the Catalog's three lists. */
        default List<String> indexed() { return List.of("images", "audio", "videos"); }
        /** (2026-12-29) A note for a search's answer while new items are still being read ("Still reading new items"),
         *  else "". An older add-on says nothing. */
        default String reading() { return ""; }
    }

    /** What a missing semantic search add-on says. */
    public static final String NO_MEANING = "Search by meaning cannot connect. Ask the administrator.";

    /** The installed semantic search add-on, or null. */
    public static Meaning meaning() { return as("semantic-search", Meaning.class); }

    /** (2026-12-16, owner) An add-on whose own things can be searched and indexed (the drawing desk's ready-made shapes):
     *  its server class offers them as sources. The studio lists them beside its own ({@code search.SearchSources}). */
    public interface Indexable {
        /** Its kinds of things to search; each source's id is unique in the studio. */
        List<IndexSource> indexSources();
    }

    /** The sources the installed add-ons offer, in add-on order; one that fails to answer is left out. */
    public static List<IndexSource> addOnSources() {
        List<IndexSource> out = new ArrayList<>();
        for (AddOn a : ON.values())
            if (a.problem() == null && a.server() instanceof Indexable ix)
                try { out.addAll(ix.indexSources()); } catch (RuntimeException e) { Log.warn("Add-on " + a.id() + ": its search sources: " + e.getMessage()); }
        return out;
    }

    /** The locally hosted models add-on's (user-additional-features/locally hosted models/, 2026-12-13): the models on
     *  this Mac, started, stopped and asked by role. The studio reaches it only through {@link pixelstudios.ai.Models};
     *  without it there are no local models, and every place that would use one says {@link pixelstudios.ai.Models#NO_MODELS}. */
    public interface ModelHost {
        /** An entry, as saved (a copy), or null. */
        Map<String, Object> entry(String id);
        /** Every entry, in order (copies). */
        List<Map<String, Object>> entries();
        /** Start it (if it isn't answering already) and wait for its health check: null when it's up, else why not. */
        String ensure(String id);
        /** (2027-01-01) Let go of its memory now, when nothing asks it anything: another model needs the room. */
        default void rest(String id) {}
        /** It was just used (its idle time starts again). */
        void used(String id);
        /** Its state on its card: running, busy, stopped, error (with why). */
        void status(String id, String status, String error);
        /** POST to its host: its answer. Outside the lock. */
        java.net.http.HttpResponse<byte[]> post(Map<String, Object> entry, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException;
        /** The same, broken off (null) as soon as stop says so. */
        java.net.http.HttpResponse<byte[]> postStoppable(Map<String, Object> entry, String path, byte[] data, String type, int timeout, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException;
        /** What one heavy job at a time holds while it runs (a test, a render, a call). */
        Object job();
        /** Each entry that makes something, as a site of its Connections kind (id → site). */
        Map<String, Map<String, Object>> asSites();
        /** The entries as the page gets them (with their state). */
        List<Object> list();
        /** Read the entries again (one came back from Recently deleted). */
        void reload();
        /** (2027-01-02) The short names of the models that come with the app for a role (its id), in order: for the studio's messages. */
        default List<String> offered(String role) { return List.of(); }
    }

    /** The 3D player's: a scene about to be rendered gets what its 3D characters need (the runtime, three.js, the models) put inside it. */
    public interface SceneHtml { String expand(String html) throws IOException; }

    /** The voice studio's: a made voice with a voice card's effects on it (a new WAV). */
    public interface VoiceEffects { Path apply(Path wav, Map<String, Object> fx) throws IOException, InterruptedException; }

    /** (2026-12-18) The voice studio's equaliser: the ffmpeg filters of the equaliser with this id, or null (off, flat or
     *  not found). The text holds only a-z, 0-9 and = : . , _ | - (the audio mix refuses anything else). */
    public interface Equaliser {
        String filters(String id);
        /** (2026-12-18) Auto-ducking: the ffmpeg filter that lowers the music under the voice (its first input the music, its
         *  second the voice that drives it, as sidechaincompress), or null (an add-on without it). The same characters as
         *  filters(). A default, so an equaliser made before it still loads. */
        default String ducking() { return null; }
    }

    public record AddOn(String id, String name, Path folder, Map<String, Object> manifest, Server server, String problem) {}

    /** Every add-on built this run (the file allows it), by its folder, switched on or not. */
    private static final Map<Path, AddOn> built = new LinkedHashMap<>();
    /** The ones on now, by id, in order: replaced as a whole when a switch moves, so readers never see it half-changed. */
    private static volatile Map<String, AddOn> on = Map.of();
    private static final java.util.Set<String> started = new java.util.HashSet<>();
    /** The add-ons that are on, by id, in order (read-only; it follows the person's switches while the studio runs). */
    public static final Map<String, AddOn> ON = Collections.unmodifiableMap(new java.util.AbstractMap<String, AddOn>() {
        // (Collections.unmodifiableMap keeps the first views it is given, so these views look at the current map each time)
        @Override public java.util.Set<Map.Entry<String, AddOn>> entrySet() {
            return new java.util.AbstractSet<>() {
                @Override public java.util.Iterator<Map.Entry<String, AddOn>> iterator() { return on.entrySet().iterator(); }
                @Override public int size() { return on.size(); }
            };
        }
        @Override public java.util.Collection<AddOn> values() {
            return new java.util.AbstractCollection<>() {
                @Override public java.util.Iterator<AddOn> iterator() { return on.values().iterator(); }
                @Override public int size() { return on.size(); }
            };
        }
        @Override public java.util.Set<String> keySet() {
            return new java.util.AbstractSet<>() {
                @Override public java.util.Iterator<String> iterator() { return on.keySet().iterator(); }
                @Override public int size() { return on.size(); }
            };
        }
        @Override public AddOn get(Object k) { return on.get(k); }
        @Override public boolean containsKey(Object k) { return on.containsKey(k); }
        @Override public int size() { return on.size(); }
    });






    /** The folders of static/graphics/ a logo is looked for in, after the add-ons' own (2027-01-02). */
    public static final List<String> LOGO_FOLDERS = List.of("company-logos", "site-logos");

    /** (2027-01-02, the owner: "One shared server function finds the picture, in this order: … the add-on's logos/,
     *  static/graphics/company-logos/, static/graphics/site-logos/…") A logo by its short name (a Connections entry's "logo"),
     *  as the page asks for it, or "" when none has it. connections.Logos puts the owner's own icon first. */
    public static String logo(String name) {
        if (name == null || !name.matches("[a-z0-9-]+")) return "";
        for (AddOn a : ON.values()) if (a.problem() == null && Files.isRegularFile(a.folder().resolve("logos").resolve(name + ".png"))) return "/addons/" + a.id() + "/logos/" + name + ".png";
        for (String folder : LOGO_FOLDERS)
            if (Files.isRegularFile(pixelstudios.config.Config.staticDir().resolve("graphics").resolve(folder).resolve(name + ".png"))) return "/graphics/" + folder + "/" + name + ".png";
        return "";
    }

    /** Each folder with an addon.json, its server part made. A folder this install turns off (server.json "addons",
     *  {@link pixelstudios.config.AddOnSwitches}) never gets here: AddOnFolders leaves it out before Class.forName. */
    public static synchronized void load() {
        built.clear(); started.clear(); on = Map.of();
        for (Path f : AddOnFolders.folders()) {
            Map<String, Object> m;
            try { m = Util.map(Json.parse(Files.readString(f.resolve("addon.json")))); }
            catch (IOException | RuntimeException e) { Log.warn("Add-on " + f.getFileName() + ": its addon.json can't be read: " + e.getMessage()); continue; }
            String id = Util.str(m, Keys.ID);
            if (!id.matches("[a-z0-9][a-z0-9-]{1,40}")) { Log.warn("Add-on " + f.getFileName() + ": its id must be lower-case letters, digits and -"); continue; }
            Server server = null;
            String problem = null;
            if (Util.truthy(m, Keys.SERVER)) {
                try {
                    Object o = Class.forName(Util.str(m, Keys.SERVER)).getDeclaredConstructor().newInstance();
                    if (o instanceof Server s) server = s; else problem = "its server class isn't an add-on";
                } catch (ReflectiveOperationException | LinkageError e) { problem = "its server part isn't built (the studio's run.sh builds it)"; }
            }
            if (problem != null) Log.warn("Add-on " + id + ": " + problem);
            built.put(f, new AddOn(id, Util.truthy(m, Keys.NAME) ? Util.str(m, Keys.NAME) : id, f, m, server, problem));
        }
        applySwitches(false);
        if (!ON.isEmpty()) Log.info("Add-ons: " + String.join(", ", ON.values().stream().map(AddOn::name).toList()));
        if (!AddOnFolders.switches().all() || !AddOnFolders.flags().userOff().isEmpty() || AddOnFolders.flags().listedAll().containsValue(false)) {   // (2026-12-16) server.json "addons" (2026-12-21: and the feature flags): the ones turned off, as if missing
            List<Path> every = AddOnFolders.folders(AddOnFolders.dir(), pixelstudios.config.AddOnSwitches.ALL);
            every.removeAll(AddOnFolders.folders());
            if (!every.isEmpty()) Log.info("Add-ons turned off here (server.json \"addons\" or Feature flags): " + String.join(", ", every.stream().map(p -> AddOnFolders.dir().relativize(p).toString()).toList()));
        }
    }

    public static synchronized void start() { startNew(); }

    /** Starts the server part of each add-on that is on and was not started yet. */
    private static void startNew() {
        for (AddOn a : ON.values()) if (a.server() != null && started.add(a.id())) try { a.server().start(); } catch (RuntimeException e) { Log.warn("Add-on " + a.id() + ": " + e.getMessage()); }
    }

    /** Which built add-ons are on: the file allowed them all (they are built), the person's switches decide, an add-on
     *  switched off takes the features inside it with it. */
    private static void applySwitches(boolean live) {
        pixelstudios.config.FeatureFlags now = AddOnFolders.flagsNow();
        Map<Path, List<String>> chains = new LinkedHashMap<>();
        for (AddOnFolders.Entry e : AddOnFolders.every(AddOnFolders.dir())) chains.put(e.folder(), e.chain());
        Map<String, AddOn> next = new LinkedHashMap<>();
        for (AddOn a : built.values()) { List<String> chain = chains.get(a.folder()); if (chain == null || now.on(chain)) next.put(a.id(), a); }
        on = Collections.unmodifiableMap(next);
        if (live) startNew();
    }

    /** (2026-12-24, owner) A switch in Site Settings → Feature flags moved: it takes effect now. An add-on switched off stops
     *  answering and drops out of every list; one switched on again (or on for the first time since the studio started) is back,
     *  its server part started if it was not yet. The pages on screen change when they are reloaded. What a switched-off add-on's
     *  server part already began (a thread, a schedule, a working Auto-pilot chat or run) is not stopped: it finishes, or goes on,
     *  until the studio next restarts; it takes no new requests. */
    public static synchronized void refresh() { applySwitches(true); }

    /** What a missing agent-autopilot add-on says (2026-12-03, owner). */
    public static final String NO_AGENT = "Agent autopilot cannot connect. With it, an AI agent can write your scripts, build your videos and manage your library for you. Ask the administrator.";

    /** The instructions AI agents read (the agent autopilot add-on's agents/ folder), or null when it isn't installed. */
    public static Path agentDocs() { return has("agent-autopilot") ? folder("agent-autopilot").resolve("agents") : null; }

    public static boolean has(String id) { AddOn a = ON.get(id); return a != null && a.problem() == null; }

    /** An installed add-on's folder (its own files: the drawing desk's ready-made shapes…), or a path that isn't there. */
    public static Path folder(String id) { AddOn a = ON.get(id); return a != null ? a.folder() : AddOnFolders.dir().resolve(id); }

    /** What an installed add-on's server part offers as kind, or null. */
    public static <T> T as(String id, Class<T> kind) {
        AddOn a = ON.get(id);
        return a != null && a.problem() == null && kind.isInstance(a.server()) ? kind.cast(a.server()) : null;
    }

    public static Response route(Request q) throws Exception {
        for (AddOn a : ON.values()) if (a.server() != null) { Response r = a.server().route(q); if (r != null) return r; }
        return null;
    }










}
