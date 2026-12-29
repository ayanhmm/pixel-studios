package pixelstudios.web;

import pixelstudios.catalog.validation.ItemDetailsValidator;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import pixelstudios.http.Response;
import pixelstudios.http.Request;
import pixelstudios.config.Config;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.AddOnData;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.net.URLDecoder;
import java.net.URI;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.IOException;
import com.sun.net.httpserver.HttpExchange;

/** The web server's side of a request: who may ask, calling the API, sending the answer. */
public final class HttpDoor {
    private HttpDoor() {}

    /** One request from the browser: the API, or a file. */
    public static void handle(HttpExchange ex) {
        try (ex) {
            String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            URI uri = ex.getRequestURI();
            String rawPath = uri.getRawPath() == null ? "/" : uri.getRawPath();
            String path = decode(rawPath);
            if (!knownHost(ex)) { sendJson(ex, 403, Util.obj(Keys.ERROR, "Open Pixel Studios at " + Config.siteUrl())); return; }   // DNS-rebinding guard
            if (path.startsWith("/api/")) { api(ex, method, rawPath); return; }
            if (!method.equals("GET") && !method.equals("HEAD")) { sendJson(ex, 404, Util.obj(Keys.ERROR, "Not found")); return; }
            Map<String, String> query = query(uri.getRawQuery());
            if (path.equals("/") && query.containsKey(Keys.STATE)) { signInReturn(ex, query); return; }   // back from Google sign-in
            FileServing.get(ex, path);
        } catch (Exception e) {
            Log.warn("Request failed: " + ex.getRequestMethod() + " " + ex.getRequestURI().getRawPath(), e);
            try { sendJson(ex, 500, Util.obj(Keys.ERROR, String.valueOf(e.getMessage()))); } catch (IOException ignored) { /* client gone */ }
        }
    }
    static void api(HttpExchange ex, String method, String rawPath) throws IOException {
        if (!localOnly(ex)) { sendJson(ex, 403, Util.obj(Keys.ERROR, "Local use only.")); return; }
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
                || (parts.size() == 4 && parts.get(0).equals("images") && parts.get(2).equals("cutout") && (last.equals("upload") || last.equals("brushed")))   // a picture without its background (2026-12-29: or one cleaned by hand)
                || (parts.size() == 4 && parts.get(0).equals("images") && parts.get(2).equals("variants") && last.equals("upload"))   // a variant from the Mac (2026-12-03)
                || (parts.size() == 5 && parts.get(0).equals("images") && parts.get(2).equals("variants") && last.equals("upload"))   // a variant's picture, cropped or resized
                || (parts.size() == 3 && parts.get(0).equals("sites") && last.equals("icon"))                                    // a site's own icon
                || (parts.size() == 2 && parts.get(0).equals("backup") && last.equals("inspect"))                                // a backup to bring back
                || AddOnData.isUpload(method, parts)                                                                               // an add-on's (the voice studio's takes)
                || (parts.size() == 6 && parts.get(0).equals("reels") && parts.get(4).equals("voice") && last.equals("upload"))  // a scene's voice from the Mac (2026-12-02)
                || (parts.size() == 5 && List.of("reels", "projects").contains(parts.get(0)) && List.of("images", "story").contains(parts.get(2)) && last.equals("image")));   // a character, place or thing's picture
        // (review 2026-12-23) a body is read with a limit, and a body we are going to refuse anyway is never read at all:
        // readAllBytes with no limit meant one big POST filled the 256 MB heap (OutOfMemoryError in HttpDoor.api) before
        // the content-type check, the rate limit or the route had even run.
        long declared = length(ex.getRequestHeaders().getFirst("Content-Length"));
        // (code review 2026-12-02 #10) a body is JSON sent as JSON: "text/plain; x=json", which any web page may send
        // without asking, used to be read as JSON too
        boolean json = ctype.split(";")[0].strip().equalsIgnoreCase("application/json");
        long cap = isUpload ? Limits.UPLOAD : Limits.BODY;
        // (2026-12-24, owner) over the limit is asked about, not just refused: the page shows a pop-up and, on a yes, sends the
        // same request again with X-Allow-Big: 1. Then the limit is what the studio can really hold right now (memory, or disk).
        boolean allowed = "1".equals(ex.getRequestHeaders().getFirst("X-Allow-Big"));
        if (cap > 0 && allowed) cap = Math.max(cap, Room.of(isUpload));
        if (cap > 0 && declared > cap) { tooBig(ex, cap, isUpload, declared, allowed); return; }   // 0 means no limit, as the per-minute ones do
        if (!isUpload && declared > 0 && !json) { sendJson(ex, 415, Util.obj(Keys.ERROR, "Send JSON as Content-Type: application/json.")); return; }
        // (2026-12-28, owner) what a script or an agent adds to the Catalog has details; a browser always sends Origin with a POST, so the studio's page is known by it
        boolean page = ex.getRequestHeaders().getFirst("Origin") != null;
        String bare = isUpload && !page ? ItemDetailsValidator.problem(method, parts, query(ex.getRequestURI().getRawQuery())) : null;
        if (bare != null) {   // the file is read and dropped first: a sender cut off while still sending never sees why
            try (InputStream in = new Capped(ex.getRequestBody(), cap)) { in.transferTo(OutputStream.nullOutputStream()); } catch (TooBig e) { /* refused all the same */ }
            sendJson(ex, 400, Util.obj(Keys.ERROR, bare));
            return;
        }
        if (isUpload) {   // stream files straight to disk instead of into memory
            Path dir = Uploads.dir();
            Files.createDirectories(dir);
            upload = dir.resolve(".incoming-" + Util.hex(6) + ".part");
            try (InputStream in = new Capped(ex.getRequestBody(), cap)) { Files.copy(in, upload, StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException e) { Files.deleteIfExists(upload); upload = null;   // (code review 2026-12-02 #33) a broken-off upload leaves no part behind
                if (e instanceof TooBig) { tooBig(ex, cap, true, declared, allowed); return; }
                throw e; }
        } else {
            try (InputStream in = new Capped(ex.getRequestBody(), cap)) { raw = in.readAllBytes(); }
            catch (TooBig e) { tooBig(ex, cap, false, declared, allowed); return; }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (raw.length > 0 && !json) { sendJson(ex, 415, Util.obj(Keys.ERROR, "Send JSON as Content-Type: application/json.")); return; }
        if (raw.length > 0 && json) {
            try {
                body = Json.parseObject(new String(raw, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                sendJson(ex, 400, Util.obj(Keys.ERROR, "Bad JSON"));
                return;
            }
        }
        if (!isUpload && !page) bare = ItemDetailsValidator.problem(method, parts, body);
        if (bare != null) { sendJson(ex, 400, Util.obj(Keys.ERROR, bare)); return; }
        // (2026-12-17) The page's whole state is about 4 MB and builds 20 to 30 MB of working copies: only a few at a time, the rest
        // wait their turn (they took a second at most), or a few tabs and agents asking together ran the 256 MB heap out.
        boolean heavy = method.equals("GET") && parts.size() == 1 && parts.get(0).equals("state");
        if (heavy) STATE_GATE.acquireUninterruptibly();
        try {
            Response r = RequestExecutor.run(new Request(method, parts, body, raw, upload, filename, query(ex.getRequestURI().getRawQuery()),
                    "1".equals(ex.getRequestHeaders().getFirst("X-Defer"))), ex.getRemoteAddress().getAddress().getHostAddress());
            sendJson(ex, r.status(), r.body());
        } finally {
            if (heavy) STATE_GATE.release();
            if (upload != null) Files.deleteIfExists(upload);
        }
    }
    private static final java.util.concurrent.Semaphore STATE_GATE = new java.util.concurrent.Semaphore(3);

    /** (review 2026-12-23) How big a request body may be: JSON into memory, and an upload streamed to disk.
     *  Both are in server.json (maxBodyBytes, maxUploadBytes; 0 = no limit), made at the first request like the rate limit. */
    private static final class Limits {
        static final long BODY = number("maxBodyBytes", 32L * 1024 * 1024);
        static final long UPLOAD = number("maxUploadBytes", 8L * 1024 * 1024 * 1024);

        private static long number(String name, long missing) {
            String v = Config.get(name);
            try { return v.isEmpty() ? missing : Long.parseLong(v.strip()); } catch (NumberFormatException e) { return missing; }
        }
    }

    /** Content-Length as a number: -1 when it isn't there or isn't one (a chunked body says nothing, and is capped as it is read). */
    private static long length(String header) {
        try { return header == null ? -1 : Long.parseLong(header.strip()); } catch (NumberFormatException e) { return -1; }
    }

    /** (2026-12-24) What a request this big could really be given right now: free disk for a file, free memory for JSON. */
    private static final class Room {
        /** A JSON body is held as bytes, as text and as the parsed maps: about five times its size. */
        private static final int JSON_TIMES = 5;

        static long of(boolean upload) {
            try {
                if (upload) return Math.max(0, java.nio.file.Files.getFileStore(Config.ud()).getUsableSpace() - (1L << 30));   // keep a gigabyte free
                System.gc();   // only when a request is over its limit: the free memory is then the real figure, not what's yet to be collected
                Runtime r = Runtime.getRuntime();
                return Math.max(0, r.maxMemory() - (r.totalMemory() - r.freeMemory())) / JSON_TIMES;
            } catch (IOException e) { return 0; }
        }
    }

    private static String mb(long bytes) { double m = bytes / 1048576.0; return m >= 100 ? String.valueOf(Math.round(m)) : String.format(Locale.ROOT, "%.1f", m); }

    /** 413. Over the usual limit and not yet asked, with room to give: it carries what the page needs for its pop-up (ask: "big"). */
    private static void tooBig(HttpExchange ex, long cap, boolean upload, long declared, boolean asked) throws IOException {
        long room = asked ? cap : Room.of(upload);
        String what = upload ? "file" : "request", size = declared > 0 ? " (" + mb(declared) + " MB)" : "";
        if (asked || room <= cap) {
            sendJson(ex, 413, Util.obj(Keys.ERROR, "That " + what + size + (upload ? " doesn't fit: there is room for about " : " is more than the studio can hold in memory: it has room for about ")
                    + mb(cap) + " MB." + (upload ? " Free some disk space and try again." : " Send it in smaller pieces.")));
            return;
        }
        Map<String, Object> o = Util.obj(Keys.ERROR, "That " + what + size + " is over the usual " + mb(cap) + " MB.");
        o.put("ask", "big");
        o.put("upload", upload);
        o.put("size", declared);
        o.put("cap", cap);
        o.put("room", room);
        sendJson(ex, 413, o);
    }

    /** A body stopped once it passes limit bytes, so a huge one can't fill the heap or the disk (0 = no limit). */
    private static final class TooBig extends IOException {
        private static final long serialVersionUID = 1L;

        TooBig() { super("Request body too big"); }
    }

    private static final class Capped extends java.io.FilterInputStream {
        private final long limit;
        private long seen;

        Capped(InputStream in, long limit) { super(in); this.limit = limit; }

        private void add(int n) throws IOException { if (n > 0 && limit > 0 && (seen += n) > limit) throw new TooBig(); }

        @Override public int read() throws IOException {
            int b = super.read();
            add(b < 0 ? 0 : 1);
            return b;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            add(n);
            return n;
        }
    }
    static Map<String, String> query(String raw) {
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
    static void signInReturn(HttpExchange ex, Map<String, String> q) throws IOException {
        if (!localOnly(ex)) { sendJson(ex, 403, Util.obj(Keys.ERROR, "Local use only.")); return; }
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
    static void redirect(HttpExchange ex, String to) throws IOException {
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
            return "http".equalsIgnoreCase(u.getScheme()) && ourName(u.getHost()) && port == Config.port();
        } catch (IllegalArgumentException e) { return false; }
    }
    /** The answer goes out as it is written, a piece at a time (Json.writeTo): never the whole of it as one String and one byte[]. */
    static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        if (ex.getRequestMethod().equalsIgnoreCase("HEAD")) { ex.sendResponseHeaders(status, -1); return; }
        ex.sendResponseHeaders(status, 0);   // no length first: it is sent in chunks as it is written
        try (OutputStream os = ex.getResponseBody()) { Json.writeTo(os, body); }
    }
    static void send(HttpExchange ex, int status, String type, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, data.length == 0 ? -1 : data.length);
        if (data.length > 0) try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }
    static String decode(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { return s; }
    }
}
