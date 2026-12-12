package pixelstudios.web;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.util.FileTypes;
import pixelstudios.ai.LocalModels;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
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
            if (!HttpDoor.localOnly(ex)) { HttpDoor.sendJson(ex, 403, U.obj(Keys.ERROR, "Local use only.")); return; }
            Path target = Config.ud().resolve(path.substring("/user-data/".length()));
            Path own = AddOnData.served(FileTypes.ext(target));   // (2026-12-08) inside an add-on's own folder (the film editor's files): its kinds only
            if (own != null && target.toAbsolutePath().normalize().startsWith(own.toAbsolutePath().normalize())) file(ex, target, List.of(own));
            else if (FileTypes.VIDEO_EXT.contains(FileTypes.ext(target))) file(ex, target, List.of(VideoFiles.get().root(), Config.ud().resolve("downloads"), LocalModels.testsDir(), Videos.filesDir()));
            else if (FileTypes.ext(target).equals(".png") && target.normalize().startsWith(LocalModels.testsDir().normalize())) file(ex, target, List.of(LocalModels.testsDir()));   // a background remover's Test result
            else if (Images.served(target)) file(ex, target, Images.pictureRoots());
            else if (SavedAnimations.served(target)) file(ex, target, List.of(SavedAnimations.dir()));   // saved LottieFiles animations (their JSON, nothing else)
            else if (Library.AUDIO_EXT.contains(FileTypes.ext(target))) file(ex, target, List.of(CatalogFiles.get().audioFiles(), LocalModels.testsDir()));
            else if (AddOnData.served(FileTypes.ext(target)) != null) file(ex, target, List.of(AddOnData.served(FileTypes.ext(target))));   // an add-on's files (the 3D player's models)
            else HttpDoor.sendJson(ex, 403, U.obj(Keys.ERROR, "Forbidden"));
            return;
        }
        // clean addresses: /intro is the intro page, /index.html and /intro.html move to them, and every other
        // address without a file extension (/home, /inbox, /<project>/<video>) is a page of the app itself
        if (path.startsWith("/addons/")) {   // (2026-12-03) an add-on's page files, from its own folder
            if (!HttpDoor.localOnly(ex)) { HttpDoor.sendJson(ex, 403, U.obj(Keys.ERROR, "Local use only.")); return; }
            String rest = path.substring("/addons/".length()), id = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
            Path f = AddOnData.file(id, rest.contains("/") ? HttpDoor.decode(rest.substring(rest.indexOf('/') + 1)) : "");
            if (f == null) { HttpDoor.sendJson(ex, 404, U.obj(Keys.ERROR, "Not found")); return; }
            file(ex, f, List.of(f.getParent()));
            return;
        }
        if (path.startsWith("/selftest/")) {   // the page's own checks, loaded with ?selftest=1; they are kept with the tests
            Path checks = Config.app().resolve("src/test/frontend/selftest");
            file(ex, checks.resolve(path.substring("/selftest/".length())), List.of(checks));
            return;
        }
        if (path.equals("/index.html")) { HttpDoor.redirect(ex, "/"); return; }
        if (path.equals("/intro.html")) { HttpDoor.redirect(ex, "/intro"); return; }
        String name = path.equals("/") ? "index.html" : path.equals("/intro") || path.equals("/intro/") ? "intro.html" : path.substring(1);
        Path target = Config.staticDir().resolve(name);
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

    private static void file(HttpExchange ex, Path target, List<Path> bases) throws IOException {
        Path t = target.toAbsolutePath().normalize();
        boolean inside = false;
        for (Path b : bases) if (t.startsWith(b.toAbsolutePath().normalize())) inside = true;
        if (!inside) { HttpDoor.sendJson(ex, 403, U.obj(Keys.ERROR, "Forbidden")); return; }
        if (!Files.isRegularFile(t)) { HttpDoor.sendJson(ex, 404, U.obj(Keys.ERROR, "Not found")); return; }
        long size = Files.size(t), start = 0, end = size - 1;
        String range = ex.getRequestHeaders().getFirst("Range");
        int status = 200;
        // Not bytes, or several ranges: the header is ignored and the whole file sent (RFC 9110 14.2: a unit the server
        // doesn't know MUST be ignored, and several ranges MAY be served as the whole), never a 416.
        if (range != null && size > 0 && range.startsWith("bytes=") && !range.contains(",")) {
            long[] r = byteRange(range, size);
            if (r == null) {   // a range we can't serve, so say what the file holds
                ex.getResponseHeaders().set("Content-Range", "bytes */" + size);
                ex.sendResponseHeaders(416, -1);
                return;
            }
            start = r[0];
            end = r[1];
            status = 206;
            ex.getResponseHeaders().set("Content-Range", "bytes " + start + "-" + end + "/" + size);
        }
        ex.getResponseHeaders().set("Content-Type", TYPES.getOrDefault(FileTypes.ext(t), "application/octet-stream"));
        if (FileTypes.ext(t).equals(".svg")) ex.getResponseHeaders().set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:");   // drawn pictures never run anything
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
}
