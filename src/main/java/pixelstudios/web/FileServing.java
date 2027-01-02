package pixelstudios.web;

import pixelstudios.util.Computer;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.util.FileTypes;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The files the browser may read: the page itself, add-ons' page files, and the few kinds of user file that are shown. */
final class FileServing {
    private FileServing() {}

    private static final Map<String, String> TYPES = Map.ofEntries(Map.entry(".html", "text/html"), Map.entry(".js", "text/javascript"),
            Map.entry(".css", "text/css"), Map.entry(".json", "application/json"), Map.entry(".svg", "image/svg+xml"),
            Map.entry(".png", "image/png"), Map.entry(".jpg", "image/jpeg"), Map.entry(".jpeg", "image/jpeg"),
            Map.entry(".mp4", "video/mp4"), Map.entry(".mov", "video/quicktime"), Map.entry(".webm", "video/webm"),
            Map.entry(".m4v", "video/x-m4v"));

    /** Answers a GET or HEAD that isn't for the API. */
    static void get(HttpExchange ex, String path) throws IOException {
        if (path.startsWith("/user-data/")) {
            // only videos inside reels/ and downloads/, and pictures in the picture folders (Images.pictureRoots), are ever served; never JSON, settings or tokens
            if (!HttpDoor.localOnly(ex)) { HttpDoor.sendJson(ex, 403, Util.obj(Keys.ERROR, "Local use only.")); return; }
            Path target = Config.ud().resolve(path.substring("/user-data/".length()));
            Path own = AddOnData.served(FileTypes.ext(target));   // (2026-12-08) inside an add-on's own folder (the film editor's files): its kinds only
            if (own != null && target.toAbsolutePath().normalize().startsWith(own.toAbsolutePath().normalize())) file(ex, target, List.of(own));
            else if (FileTypes.VIDEO_EXT.contains(FileTypes.ext(target))) file(ex, target, List.of(VideoFiles.get().root(), Config.ud().resolve("downloads"), Models.tests(), Videos.filesDir()));
            else if (FileTypes.ext(target).equals(".png") && target.normalize().startsWith(Models.tests().normalize())) file(ex, target, List.of(Models.tests()));   // a background remover's Test result
            else if (Images.served(target)) file(ex, target, Images.pictureRoots());
            else if (SavedAnimations.served(target)) file(ex, target, List.of(SavedAnimations.dir()));   // saved LottieFiles animations (their JSON, nothing else)
            else if (FileTypes.AUDIO_EXT.contains(FileTypes.ext(target))) file(ex, target, List.of(CatalogFiles.get().audioFiles(), VoiceSamples.files(), Models.tests()));
            else if (AddOnData.served(FileTypes.ext(target)) != null) file(ex, target, List.of(AddOnData.served(FileTypes.ext(target))));   // an add-on's files (the 3D player's models)
            else HttpDoor.sendJson(ex, 403, Util.obj(Keys.ERROR, "Forbidden"));
            return;
        }
        // clean addresses: /intro is the intro page, /index.html and /intro.html move to them, and every other
        // address without a file extension (/home, /inbox, /<project>/<video>) is a page of the app itself
        if (path.startsWith("/addons/")) {   // (2026-12-03) an add-on's page files, from its own folder
            if (!HttpDoor.localOnly(ex)) { HttpDoor.sendJson(ex, 403, Util.obj(Keys.ERROR, "Local use only.")); return; }
            String rest = path.substring("/addons/".length()), id = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
            Path f = AddOnData.file(id, rest.contains("/") ? HttpDoor.decode(rest.substring(rest.indexOf('/') + 1)) : "");
            if (f == null) { HttpDoor.sendJson(ex, 404, Util.obj(Keys.ERROR, "Not found")); return; }
            file(ex, f, List.of(f.getParent()));
            return;
        }
        if (path.startsWith("/selftest/")) {   // the page's own checks, loaded with ?selftest=1; they are kept with the tests
            Path checks = Config.app().resolve("src/test/frontend/selftest");
            file(ex, checks.resolve(path.substring("/selftest/".length())), List.of(checks));
            return;
        }
        if (path.equals("/help-texts.js")) { script(ex, HelpTextFiles.script()); return; }   // (2026-12-31) every "?"'s words in one script (HelpTextFiles)
        if (path.equals("/lists.js")) { script(ex, ListsScript.script()); return; }   // (2027-01-01) the shared lists (warnings…), once when the page opens
        if (path.equals("/index.html")) { HttpDoor.redirect(ex, "/"); return; }
        if (path.equals("/intro.html")) { HttpDoor.redirect(ex, "/intro"); return; }
        String name = path.equals("/") ? "index.html" : path.equals("/intro") || path.equals("/intro/") ? "intro.html" : path.substring(1);
        Path target = Config.staticDir().resolve(name);
        String moved = Files.isRegularFile(target) || FileTypes.ext(target).isEmpty() ? null : OldAddresses.moved(path);
        if (moved != null) { HttpDoor.redirect(ex, moved); return; }   // (2027-01-02) a picture that moved to static/graphics/
        if (!Files.isRegularFile(target) && FileTypes.ext(target).isEmpty()) target = Config.staticDir().resolve("index.html");
        file(ex, target, List.of(Config.staticDir()));
    }

    /**
     * The one byte range a Range header asks for, as {first, last}, clipped to the file; null when it
     * asks for nothing we can serve: not bytes, more than one range, a number that isn't one, or a start
     * past the end. A file of size 0 never gets here.
     */
    static long[] byteRange(String header, long size) {
        if (!header.startsWith("bytes=")) return null;
        String spec = header.substring(6).strip();
        if (spec.contains(",")) return null;
        int dash = spec.indexOf('-');
        if (dash < 0) return null;
        String a = spec.substring(0, dash).strip(), b = spec.substring(dash + 1).strip();
        try {
            if (a.isEmpty()) {   // the last n bytes
                if (b.isEmpty()) return null;
                long n = Long.parseLong(b);
                if (n <= 0) return null;
                return new long[] { Math.max(0, size - n), size - 1 };
            }
            long first = Long.parseLong(a), last = b.isEmpty() ? size - 1 : Long.parseLong(b);
            if (first < 0 || first >= size || last < first) return null;
            return new long[] { first, Math.min(last, size - 1) };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The studio's own page files, which the browser may keep: never anything in user-data/. */
    private static boolean appFile(Path t) {
        Path app = Config.app().toAbsolutePath().normalize(), ud = Config.ud().toAbsolutePath().normalize();
        return t.startsWith(app) && !t.startsWith(ud);
    }

    /** Whether a path sits inside one of the folders files may be served from (links followed: see Util.inside). */
    private static boolean inside(Path t, List<Path> bases) {
        for (Path b : bases) if (Util.inside(t, b)) return true;
        return false;
    }

    /** The help texts of the studio and its installed add-ons, made fresh for each page load (a few small files). */
    private static void script(HttpExchange ex, byte[] said) throws IOException {
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.getResponseHeaders().set("Content-Type", "text/javascript; charset=utf-8");
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders(200, head ? -1 : said.length);
        if (!head) try (OutputStream os = ex.getResponseBody()) { os.write(said); }
    }

    /** A page file of the studio's own, saying "this PC" and Ctrl instead of "this Mac" and ⌘ (Windows only, see Computer.words). */
    private static void words(HttpExchange ex, Path t) throws IOException {
        byte[] said = Computer.words(Files.readString(t)).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String tag = "\"" + Long.toHexString(Files.getLastModifiedTime(t).toMillis()) + "-" + Long.toHexString(said.length) + "-w\"";
        ex.getResponseHeaders().set("ETag", tag);
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        if (tag.equals(ex.getRequestHeaders().getFirst("If-None-Match"))) { ex.sendResponseHeaders(304, -1); return; }
        ex.getResponseHeaders().set("Content-Type", TYPES.get(FileTypes.ext(t)));
        long[] r = part(ex, said.length);
        if (r == null) return;
        int len = (int) (r[1] - r[0] + 1);
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders((int) r[2], head || len == 0 ? -1 : len);
        if (!head && len > 0) try (OutputStream os = ex.getResponseBody()) { os.write(said, (int) r[0], len); }
    }

    /**
     * What to send of something this long, as {first, last, status}: all of it (200), or the part a Range header asks for
     * (206), with the headers that say so. Null when the range can't be served: the 416 is then already sent.
     */
    private static long[] part(HttpExchange ex, long size) throws IOException {
        String range = ex.getRequestHeaders().getFirst("Range");
        ex.getResponseHeaders().set("Accept-Ranges", "bytes");
        // Not bytes, or several ranges: the header is ignored and the whole file sent (RFC 9110 14.2: a unit the server
        // doesn't know MUST be ignored, and several ranges MAY be served as the whole), never a 416.
        if (range == null || size == 0 || !range.startsWith("bytes=") || range.contains(",")) return new long[] { 0, size - 1, 200 };
        long[] r = byteRange(range, size);
        if (r == null) {   // a range we can't serve, so say what the file holds
            ex.getResponseHeaders().set("Content-Range", "bytes */" + size);
            ex.sendResponseHeaders(416, -1);
            return null;
        }
        ex.getResponseHeaders().set("Content-Range", "bytes " + r[0] + "-" + r[1] + "/" + size);
        return new long[] { r[0], r[1], 206 };
    }

    private static void file(HttpExchange ex, Path target, List<Path> bases) throws IOException {
        Path t = target.toAbsolutePath().normalize();
        if (!Files.isRegularFile(t)) { HttpDoor.sendJson(ex, 404, Util.obj(Keys.ERROR, "Not found")); return; }
        if (!inside(t, bases)) { HttpDoor.sendJson(ex, 403, Util.obj(Keys.ERROR, "Forbidden")); return; }
        long size = Files.size(t);
        // (review 2026-12-23) The studio's own page files (js, styles, icons, an add-on's page folder) may be kept by
        // the browser between page loads: they were sent "no-store", so all of them — about 250 files and 3 MB — were
        // read from disk and parsed again on every page the owner opened. The tag is the file's own time and size, so
        // a file the studio rebuilds is fetched again at once. Anything in user-data/ keeps no-store, as before.
        boolean app = appFile(t);
        if (app && Computer.WINDOWS && List.of(".js", ".html").contains(FileTypes.ext(t))) { words(ex, t); return; }
        String tag = app ? "\"" + Long.toHexString(Files.getLastModifiedTime(t).toMillis()) + "-" + Long.toHexString(size) + "\"" : null;
        if (tag != null && tag.equals(ex.getRequestHeaders().getFirst("If-None-Match"))) {
            ex.getResponseHeaders().set("ETag", tag);
            ex.getResponseHeaders().set("Cache-Control", "no-cache");
            ex.sendResponseHeaders(304, -1);
            return;
        }
        long[] r = part(ex, size);
        if (r == null) return;
        ex.getResponseHeaders().set("Content-Type", TYPES.getOrDefault(FileTypes.ext(t), "application/octet-stream"));
        if (FileTypes.ext(t).equals(".svg")) ex.getResponseHeaders().set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:");   // drawn pictures never run anything
        // "no-cache" means: keep it, but ask first — the browser sends the tag back and gets a 304 when nothing changed.
        ex.getResponseHeaders().set("Cache-Control", tag != null ? "no-cache" : "no-store");
        if (tag != null) ex.getResponseHeaders().set("ETag", tag);
        long len = r[1] - r[0] + 1;
        ex.sendResponseHeaders((int) r[2], len == 0 ? -1 : len);
        if (len == 0) return;
        // (2026-12-24) a channel, not RandomAccessFile: on Windows that one keeps the file from being deleted or replaced while it plays
        try (java.nio.channels.SeekableByteChannel f = Files.newByteChannel(t); OutputStream os = ex.getResponseBody()) {
            f.position(r[0]);
            byte[] buf = new byte[1 << 16];
            long left = len;
            while (left > 0) {
                int n = f.read(java.nio.ByteBuffer.wrap(buf, 0, (int) Math.min(buf.length, left)));
                if (n < 0) break;
                os.write(buf, 0, n);
                left -= n;
            }
        } catch (IOException ignored) {
            // the browser stopped reading (normal when seeking a video)
        }
    }
}
