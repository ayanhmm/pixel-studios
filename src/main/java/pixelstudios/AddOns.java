package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Add-ons (2026-12-03, Ayan): bigger tools not every owner needs live in folders of their own, in
 * {@code Pixel Studios/user-additional-features/<folder>} (the voice studio, the drawing desk). A folder that's there is
 * used; one that isn't leaves the studio without that tool (its buttons say how to get it). Read once at start: add or
 * remove a folder, then restart.
 *
 * <p>A folder has {@code addon.json}: {@code {id, name, what, server?: "<class>", scripts?: [paths], styles?: [paths],
 * standalone?: "<path>"}}. Its {@code server/*.java} are built with the studio (run.sh) in this package; the class named
 * {@code server} implements {@link Server} (and any other interface here it offers). Its page files are served at
 * {@code /addons/<id>/<path>}, and the page loads its scripts and styles. A folder taken away leaves its built classes
 * behind until the next build: only the folder decides.
 */
final class AddOns {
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
        /** Movable aspects it brings to Catalog → Templates → Movable aspects (the 3D player's fingers, toes, face shapes). */
        default List<Map<String, Object>> aspects() { return List.of(); }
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

    /** Each folder with an addon.json, its server part made. */
    static synchronized void load() {
        ON.clear();
        Path d = dir();
        if (!Files.isDirectory(d)) return;
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) { for (Path f : ds) if (Files.isRegularFile(f.resolve("addon.json"))) folders.add(f); }
        catch (IOException e) { System.err.println("Add-ons: " + e.getMessage()); }
        folders.sort(null);
        for (Path f : folders) {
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
            Map<String, Object> o = U.obj("id", a.id(), "name", a.name(), "folder", a.folder().getFileName().toString(), "what", U.str(a.manifest(), "what"), "scripts", scripts, "styles", styles);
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
        return f.startsWith(a.folder().normalize()) && !f.startsWith(a.folder().resolve("server").normalize()) && !f.startsWith(a.folder().resolve("user-data").normalize()) && Files.isRegularFile(f) ? f : null;
    }
}
