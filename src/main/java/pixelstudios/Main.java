package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Pixel Studios: a small local web app for making AI videos from free sites and publishing them
 * to Instagram (Reels) and YouTube (Shorts and normal videos).
 *
 * <p>Run ./run.sh (builds on first start), then open http://127.0.0.1:&lt;port from settings.txt&gt;.
 * Needs only Java 21+ and ffmpeg/ffprobe (Homebrew). No libraries.
 */
public final class Main {
    private Main() {}

    public static final Set<String> VIDEO_EXT = Set.of(".mp4", ".mov", ".webm", ".m4v");
    private static final Map<String, String> TYPES = Map.ofEntries(Map.entry(".html", "text/html"), Map.entry(".js", "text/javascript"),
            Map.entry(".css", "text/css"), Map.entry(".json", "application/json"), Map.entry(".svg", "image/svg+xml"),
            Map.entry(".png", "image/png"), Map.entry(".jpg", "image/jpeg"), Map.entry(".jpeg", "image/jpeg"),
            Map.entry(".mp4", "video/mp4"), Map.entry(".mov", "video/quicktime"), Map.entry(".webm", "video/webm"),
            Map.entry(".m4v", "video/x-m4v"));

    /** Where an upload is written while it arrives: downloads/, or for one tool on its own (Config.TOOL) media/.uploads/
     *  (2026-12-03: its user-data/ keeps only what it uses). */
    static Path uploadsDir() { return Config.tool() ? Config.UD.resolve("media").resolve(".uploads") : Config.UD.resolve("downloads"); }

    /** (code review 2026-12-02 #33) upload parts left when the studio stopped mid-upload: unfinished copies, never a whole file. */
    static void dropStaleUploads() {
        Path dir = uploadsDir();
        if (!Files.isDirectory(dir)) return;
        try (var ds = Files.newDirectoryStream(dir, ".incoming-*.part")) {
            for (Path p : ds) Files.deleteIfExists(p);
        } catch (IOException e) { System.err.println("Couldn't tidy unfinished uploads: " + e.getMessage()); }
    }

    public static void main(String[] args) throws Exception {
        Config.load();
        for (String tool : List.of("ffmpeg", "ffprobe")) {
            if (U.run(tool, "-version").code() != 0) {
                System.err.println(tool + " not found. Install it with:  brew install ffmpeg");
                System.exit(1);
            }
        }
        StoreSaves.seedDefaults();
        if (!Config.tool()) Accounts.migrateSingleConnections();   // one Instagram/YouTube connection each -> accounts
        Config.UD = Config.UD.toRealPath();   // the true path (macOS /var is a link to /private/var)
        StoreLoader.loadAll();
        dropStaleUploads();
        AddOns.load();   // (2026-12-03) the add-ons in user-additional-features/ (the voice studio, the drawing desk)
        AddOns.start();
        if (!Config.tool()) synchronized (Store.LOCK) {   // (one tool on its own: none of this applies)
            Media.dropCroppedCopies();   // cropping now happens at Build
            Variants.fromCutouts();   // (2026-12-03) pictures without their background are a variant of their picture now
            Templates.load();
            Facing.convert();   // (2026-12-03) the second character's automatic turn written out, once, so nothing turns
            ClipNames.migrate();   // (2026-12-08) unnamed clips keep the label they showed, once, so reordering never renames them
            for (Map<String, Object> reel : Store.REELS.values()) Media.ensureProbed(reel);   // length and size of every clip, saved
            for (Map<String, Object> reel : Store.REELS.values()) if (VoiceRetime.dropFingerprintWords(reel)) StoreSaves.saveReel(reel);   // (2026-12-02) wrong subtitle timings from a bug
            for (Map<String, Object> reel : Store.REELS.values())
                for (Map<String, Object> clip : U.maps(reel.get("clips")))
                    if (U.str(clip, "status").equals("processing") && U.truthy(clip, "original")) Media.reprocess(reel, clip);   // interrupted last time: redo
        }
        if (Config.tool()) {   // (2026-12-03) one tool on its own (its start.sh): what it uses, nothing written at start
            synchronized (Store.LOCK) { Movements.load(); Aspects.load(); Poses.load(); }
            if (Config.TOOL.equals("drawing-desk")) Transparency.start();
            System.out.println("Only " + Config.TOOL + " (its own user-data/ keeps only what it uses)");
        } else {
        synchronized (Store.LOCK) { Accounts.linkMigrated(); }
        Posts.markInterrupted();
        Sites.startClock();
        synchronized (Store.LOCK) { MediaStore.writeIndex(); }   // user-data/media/image-index.json, up to date from the start
        synchronized (Store.LOCK) { Instructions.load(); Styles.load(); Guides.load(); Movements.load(); Aspects.load(); Poses.load(); }   // and user-data/work/user-instructions.md, up to date
        synchronized (Store.LOCK) { Movements.splitTypes(); }   // (once, 2026-12-03) 2D and 3D movements part ways
        LocalModels.load();
        ModelRunner.startWatching();
        Posts.startClock();   // scheduled posts: sent by the publishing add-on, or marked failed without it
        Watcher.start();
        Builder.start();   // the build queue: a build stopped by the last quit goes first in line again
        Transparency.start();   // saved pictures not yet looked at: with or without a background (once)
        }
        StoreChanges.startAutosave();
        Runtime.getRuntime().addShutdownHook(new Thread(StoreChanges::flush));   // Ctrl+C or a normal stop saves what's waiting
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", Config.PORT), 0);
        // (code review 2026-12-08 #44) Requests that change something (POST and the rest) can wait a long time (a build
        // with wait=1, a scene rendering, a voice or score waiting its turn on a model, the folder window): they run on
        // their own pool, which grows as needed, so the 16 threads for reading (the page's state, files) are never all
        // taken, and Save or Cancel always gets a thread. The answers are the same.
        java.util.concurrent.ExecutorService changes = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "request"); t.setDaemon(true); return t; });
        server.createContext("/", ex -> {
            String m = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            if (m.equals("GET") || m.equals("HEAD")) handle(ex); else changes.execute(() -> handle(ex));
        });
        server.setExecutor(Executors.newFixedThreadPool(16, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        String url = Config.siteUrl();
        System.out.println("Pixel Studios running at " + url + "   user data: " + Config.UD + "   (Ctrl+C to stop)");
        if (List.of(args).contains("--open")) U.daemon(() -> { U.sleep(0.8); U.run("open", url); });
    }

    // ------------------------------------------------------------ requests
    private static void handle(HttpExchange ex) {
        try (ex) {
            String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            URI uri = ex.getRequestURI();
            String rawPath = uri.getRawPath() == null ? "/" : uri.getRawPath();
            String path = decode(rawPath);
            if (!knownHost(ex)) { sendJson(ex, 403, U.obj("error", "Open Pixel Studios at " + Config.siteUrl())); return; }   // DNS-rebinding guard
            if (path.startsWith("/api/")) { api(ex, method, rawPath); return; }
            if (!method.equals("GET") && !method.equals("HEAD")) { sendJson(ex, 404, U.obj("error", "Not found")); return; }
            Map<String, String> query = query(uri.getRawQuery());
            if (path.equals("/") && query.containsKey("state")) { signInReturn(ex, query); return; }   // back from Google sign-in
            if (path.startsWith("/user-data/")) {
                // only videos inside reels/ and downloads/, and pictures in the picture folders (Images.pictureRoots), are ever served; never JSON, settings or tokens
                if (!localOnly(ex)) { sendJson(ex, 403, U.obj("error", "Local use only.")); return; }
                Path target = Config.UD.resolve(path.substring("/user-data/".length()));
                Path own = AddOns.served(ext(target));   // (2026-12-08) inside an add-on's own folder (the film editor's files): its kinds only
                if (own != null && target.toAbsolutePath().normalize().startsWith(own.toAbsolutePath().normalize())) file(ex, target, List.of(own));
                else if (VIDEO_EXT.contains(ext(target))) file(ex, target, List.of(Layout.dir("reels"), Config.UD.resolve("downloads"), LocalModels.testsDir(), Videos.filesDir()));
                else if (ext(target).equals(".png") && target.normalize().startsWith(LocalModels.testsDir().normalize())) file(ex, target, List.of(LocalModels.testsDir()));   // a background remover's Test result
                else if (Images.served(target)) file(ex, target, Images.pictureRoots());
                else if (SavedAnimations.served(target)) file(ex, target, List.of(SavedAnimations.dir()));   // saved LottieFiles animations (their JSON, nothing else)
                else if (Library.AUDIO_EXT.contains(ext(target))) file(ex, target, List.of(Layout.dir("audio").resolve("files"), LocalModels.testsDir()));
                else if (AddOns.served(ext(target)) != null) file(ex, target, List.of(AddOns.served(ext(target))));   // an add-on's files (the 3D player's models)
                else sendJson(ex, 403, U.obj("error", "Forbidden"));
                return;
            }
            // clean addresses: /intro is the intro page, /index.html and /intro.html move to them, and every other
            // address without a file extension (/home, /inbox, /<project>/<video>) is a page of the app itself
            if (path.startsWith("/addons/")) {   // (2026-12-03) an add-on's page files, from its own folder
                if (!localOnly(ex)) { sendJson(ex, 403, U.obj("error", "Local use only.")); return; }
                String rest = path.substring("/addons/".length()), id = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
                Path f = AddOns.file(id, rest.contains("/") ? decode(rest.substring(rest.indexOf('/') + 1)) : "");
                if (f == null) { sendJson(ex, 404, U.obj("error", "Not found")); return; }
                file(ex, f, List.of(f.getParent()));
                return;
            }
            if (path.equals("/index.html")) { redirect(ex, "/"); return; }
            if (path.equals("/intro.html")) { redirect(ex, "/intro"); return; }
            String name = path.equals("/") ? "index.html" : path.equals("/intro") || path.equals("/intro/") ? "intro.html" : path.substring(1);
            Path target = Config.STATIC.resolve(name);
            if (!Files.isRegularFile(target) && ext(target).isEmpty()) target = Config.STATIC.resolve("index.html");
            file(ex, target, List.of(Config.STATIC));
        } catch (Exception e) {
            e.printStackTrace();
            try { sendJson(ex, 500, U.obj("error", String.valueOf(e.getMessage()))); } catch (IOException ignored) { /* client gone */ }
        }
    }

    private static void api(HttpExchange ex, String method, String rawPath) throws IOException {
        if (!localOnly(ex)) { sendJson(ex, 403, U.obj("error", "Local use only.")); return; }
        List<String> parts = new ArrayList<>();
        for (String p : rawPath.split("/")) if (!p.isEmpty()) parts.add(decode(p));
        parts = parts.subList(1, parts.size());
        String ctype = String.valueOf(ex.getRequestHeaders().getFirst("Content-Type"));
        byte[] raw = new byte[0];
        Path upload = null;
        String filename = decode(String.valueOf(ex.getRequestHeaders().getFirst("X-Filename")).equals("null") ? "upload.mp4"
                : ex.getRequestHeaders().getFirst("X-Filename"));
        String last = parts.isEmpty() ? "" : parts.get(parts.size() - 1);
        boolean isUpload = method.equals("POST") && (
                (parts.size() == 5 && parts.get(0).equals("reels") && parts.get(2).equals("clips") && last.equals("upload"))   // a clip's video
                || (parts.size() == 3 && parts.get(0).equals("projects") && last.equals("picture"))                          // a project's picture
                || (parts.size() == 3 && parts.get(0).equals("ideas") && last.equals("images"))                              // an idea's picture
                || (parts.size() == 3 && parts.get(0).equals("watermarks") && last.equals("image"))                            // the watermarks add-on's (without it: its sentence, not "send JSON")
                || (parts.size() == 4 && parts.get(0).equals("reels") && parts.get(2).equals("thumbnail") && last.equals("upload"))   // a thumbnail
                || (parts.size() == 3 && parts.get(0).equals("projects") && last.equals("thumbnail"))
                || (parts.size() == 2 && List.of("audio", "images", "videos").contains(parts.get(0)) && last.equals("upload"))       // Catalog → Audios / Images / Videos
                || (parts.size() == 4 && parts.get(0).equals("reels") && parts.get(2).equals("captions") && last.equals("upload"))   // a captioned version
                || (parts.size() == 4 && parts.get(0).equals("images") && parts.get(2).equals("cutout") && last.equals("upload"))   // a picture without its background
                || (parts.size() == 4 && parts.get(0).equals("images") && parts.get(2).equals("variants") && last.equals("upload"))   // a variant from the Mac (2026-12-03)
                || (parts.size() == 3 && parts.get(0).equals("sites") && last.equals("icon"))                                    // a site's own icon
                || (parts.size() == 2 && parts.get(0).equals("backup") && last.equals("inspect"))                                // a backup to bring back
                || AddOns.isUpload(method, parts)                                                                               // an add-on's (the voice studio's takes)
                || (parts.size() == 6 && parts.get(0).equals("reels") && parts.get(4).equals("voice") && last.equals("upload"))  // a scene's voice from the Mac (2026-12-02)
                || (parts.size() == 5 && List.of("reels", "projects").contains(parts.get(0)) && List.of("images", "story").contains(parts.get(2)) && last.equals("image")));   // a character, place or thing's picture
        if (isUpload) {   // stream files straight to disk instead of into memory
            Path dir = uploadsDir();
            Files.createDirectories(dir);
            upload = dir.resolve(".incoming-" + U.hex(6) + ".part");
            try (InputStream in = ex.getRequestBody()) { Files.copy(in, upload, StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException e) { Files.deleteIfExists(upload); throw e; }   // (code review 2026-12-02 #33) a broken-off upload leaves no part behind
        } else {
            try (InputStream in = ex.getRequestBody()) { raw = in.readAllBytes(); }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        // (code review 2026-12-02 #10) a body is JSON sent as JSON: "text/plain; x=json", which any web page may send
        // without asking, used to be read as JSON too
        boolean json = ctype.split(";")[0].strip().equalsIgnoreCase("application/json");
        if (raw.length > 0 && !json) { sendJson(ex, 415, U.obj("error", "Send JSON as Content-Type: application/json.")); return; }
        if (raw.length > 0 && json) {
            try {
                body = Json.parseObject(new String(raw, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                sendJson(ex, 400, U.obj("error", "Bad JSON"));
                return;
            }
        }
        try {
            Api.Resp r = Api.handle(new Api.Req(method, parts, body, raw, upload, filename, query(ex.getRequestURI().getRawQuery()),
                    "1".equals(ex.getRequestHeaders().getFirst("X-Defer"))));
            sendJson(ex, r.status(), r.body());
        } finally {
            if (upload != null) Files.deleteIfExists(upload);
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> q = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return q;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            q.putIfAbsent(k, eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return q;
    }

    /** An outside sign-in sends the browser back here (Google, after YouTube's): its platform's page. */
    private static void signInReturn(HttpExchange ex, Map<String, String> q) throws IOException {
        if (!localOnly(ex)) { sendJson(ex, 403, U.obj("error", "Local use only.")); return; }
        for (AddOns.Platform p : AddOns.platforms()) {
            byte[] page = p.signInReturn(q);
            if (page != null) { send(ex, 200, "text/html; charset=utf-8", page); return; }
        }
        send(ex, 404, "text/html; charset=utf-8", ("<!doctype html><meta charset=utf-8><title>Sign-in</title><p>" + AddOns.NO_PUBLISH + "</p>"
                + "<p><a href='" + Config.siteUrl() + "'>Back to Pixel Studios</a></p>").getBytes(StandardCharsets.UTF_8));
    }

    /** Refuse requests other websites could make through the browser (DNS rebinding / CSRF). */
    private static boolean ourName(String host) {
        return host != null && (host.equals("127.0.0.1") || host.equals("localhost") || host.equalsIgnoreCase(Config.host()));
    }

    /** Only answer to this Mac's own names (pixelstudios.localhost, localhost, 127.0.0.1), whatever the page asks for. */
    static boolean knownHost(HttpExchange ex) {
        String host = String.valueOf(ex.getRequestHeaders().getFirst("Host"));
        int colon = host.lastIndexOf(':');
        if (colon > 0 && !host.endsWith("]")) host = host.substring(0, colon);
        return ourName(host);
    }

    private static void redirect(HttpExchange ex, String to) throws IOException {
        ex.getResponseHeaders().set("Location", to);
        ex.sendResponseHeaders(301, -1);
    }

    static boolean localOnly(HttpExchange ex) {
        if (!knownHost(ex)) return false;
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) return true;
        // (code review 2026-12-02 #10) the studio's own page only: its name AND its port (a page served on this Mac on
        // another port, a local model's own page or a developer server, used to count as the studio)
        try {
            java.net.URI u = java.net.URI.create(origin.trim());
            int port = u.getPort() == -1 ? ("https".equalsIgnoreCase(u.getScheme()) ? 443 : 80) : u.getPort();
            return "http".equalsIgnoreCase(u.getScheme()) && ourName(u.getHost()) && port == Config.PORT;
        } catch (IllegalArgumentException e) { return false; }
    }

    // ------------------------------------------------------------ responses
    static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        send(ex, status, "application/json", Json.write(body).getBytes(StandardCharsets.UTF_8));
    }

    static void send(HttpExchange ex, int status, String type, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, data.length == 0 ? -1 : data.length);
        if (data.length > 0) try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private static void file(HttpExchange ex, Path target, List<Path> bases) throws IOException {
        Path t = target.toAbsolutePath().normalize();
        boolean inside = false;
        for (Path b : bases) if (t.startsWith(b.toAbsolutePath().normalize())) inside = true;
        if (!inside) { sendJson(ex, 403, U.obj("error", "Forbidden")); return; }
        if (!Files.isRegularFile(t)) { sendJson(ex, 404, U.obj("error", "Not found")); return; }
        long size = Files.size(t), start = 0, end = size - 1;
        String range = ex.getRequestHeaders().getFirst("Range");
        int status = 200;
        if (range != null && range.startsWith("bytes=") && size > 0) {
            String[] ab = range.substring(6).split("-", 2);
            if (!ab[0].isEmpty()) {
                start = Long.parseLong(ab[0].strip());
                if (ab.length > 1 && !ab[1].isBlank()) end = Long.parseLong(ab[1].strip());
            } else if (ab.length > 1 && !ab[1].isBlank()) {
                start = Math.max(0, size - Long.parseLong(ab[1].strip()));
            }
            end = Math.min(end, size - 1);
            status = 206;
            ex.getResponseHeaders().set("Content-Range", "bytes " + start + "-" + end + "/" + size);
        }
        ex.getResponseHeaders().set("Content-Type", TYPES.getOrDefault(ext(t), "application/octet-stream"));
        if (ext(t).equals(".svg")) ex.getResponseHeaders().set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:");   // drawn pictures never run anything
        ex.getResponseHeaders().set("Accept-Ranges", "bytes");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        long len = size == 0 ? 0 : end - start + 1;
        ex.sendResponseHeaders(status, len == 0 ? -1 : len);
        if (len == 0) return;
        try (RandomAccessFile f = new RandomAccessFile(t.toFile(), "r"); OutputStream os = ex.getResponseBody()) {
            f.seek(start);
            byte[] buf = new byte[1 << 16];
            long left = len;
            while (left > 0) {
                int n = f.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) break;
                os.write(buf, 0, n);
                left -= n;
            }
        } catch (IOException ignored) {
            // the browser stopped reading (normal when seeking a video)
        }
    }

    public static String ext(Path p) {
        String n = p.getFileName() == null ? "" : p.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot);
    }

    static String decode(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { return s; }
    }
}
