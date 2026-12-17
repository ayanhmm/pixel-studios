package pixelstudios.catalog;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

/**
 * Whether a picture has no background (so it can be a prop: a scene's thing or character): transparent true | false |
 * null (not known). An SVG is true and a JPEG false without looking; a PNG, GIF or WebP is decoded (a search result's
 * thumbnail, or a saved file) and counts as transparent when most of its edge is see-through (at least 60% of the
 * pixels along its border have alpha under 10 of 255).
 *
 * <p>Search results are checked only when asked (transparent=1), four at a time with timeouts, and each answer is kept
 * in user-data/media/transparency.json ({"commons:&lt;title&gt;" | "openverse:&lt;id&gt;": true | false}) so a file
 * is never checked twice. Saved images record it as {@code transparent} (older ones are measured once on start).
 */
public final class Transparency {
    private Transparency() {}

    private static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static Map<String, Object> cache;

    /** Records on a picture's record whether this saved file is see-through (left unsaid when that isn't known). */
    public static void note(Map<String, Object> e, Path file) {
        Boolean bare = ofFile(file);
        if (bare != null) e.put(Keys.TRANSPARENT, bare);
    }

    static Path cachePath() { return CatalogDao.catalogFile("transparency.json"); }

    private static synchronized Map<String, Object> cache() {
        if (cache == null) {
            cache = StoreFiles.readJson(cachePath(), new LinkedHashMap<>());   // unreadable: start afresh
            cache.remove(Keys._V); cache.remove(Keys._AT);
        }
        return cache;
    }
    private static synchronized Boolean cached(String key) { Object v = cache().get(key); return v instanceof Boolean b ? b : null; }
    private static synchronized void remember(Map<String, Boolean> found) {
        if (found.isEmpty()) return;
        cache().putAll(found);
        try {
            StoreFiles.writeFileNow(cachePath(), Json.pretty(new LinkedHashMap<String, Object>(cache())));
        } catch (IOException e) { Log.warn("Couldn't keep the transparency checks: " + e.getMessage()); }
    }

    /** From the file type alone: svg true, jpeg false, else null (it has to be looked at). */
    static Boolean byType(String typeOrMime) {
        String t = typeOrMime.toLowerCase(Locale.ROOT);
        if (t.contains("svg")) return true;
        if (t.contains("jpeg") || t.equals("jpg") || t.endsWith("/jpg")) return false;
        return null;
    }

    /** Looks at a picture's bytes: true (no background), false (it has one), null (couldn't tell). */
    public static Boolean ofBytes(byte[] b) {
        if (b == null || b.length < 12) return null;
        String head = new String(b, 0, Math.min(b.length, 300), java.nio.charset.StandardCharsets.ISO_8859_1).stripLeading();
        if (head.startsWith("<svg") || head.startsWith("<?xml") && head.contains("<svg")) return true;
        if ((b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8) return false;   // JPEG: never transparent
        BufferedImage img = null;
        try { img = ImageIO.read(new ByteArrayInputStream(b)); } catch (IOException | RuntimeException ignored) { /* below */ }
        if (img == null && head.startsWith("RIFF") && head.contains("WEBP")) img = viaFfmpeg(b);   // WebP: Java can't read it
        return img == null ? null : edgeClear(img);
    }

    public static Boolean ofFile(Path f) {
        try {
            String n = f.getFileName().toString().toLowerCase(Locale.ROOT);
            if (n.endsWith(".svg")) return true;
            if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return false;
            if (Files.size(f) > 40_000_000) return null;
            return ofBytes(Files.readAllBytes(f));
        } catch (IOException e) { return null; }
    }

    /** Most of its border see-through: no background. */
    static boolean edgeClear(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) return false;
        int w = img.getWidth(), h = img.getHeight(), ring = Math.max(1, Math.min(w, h) / 50), clear = 0, all = 0;
        int step = Math.max(1, (w + h) / 600);   // about 1,200 samples whatever the size
        for (int r = 0; r < ring; r++) {
            for (int x = 0; x < w; x += step) { all += 2; if (alpha(img, x, r) < 10) clear++; if (alpha(img, x, h - 1 - r) < 10) clear++; }
            for (int y = 0; y < h; y += step) { all += 2; if (alpha(img, r, y) < 10) clear++; if (alpha(img, w - 1 - r, y) < 10) clear++; }
        }
        return all > 0 && clear >= all * 0.6;
    }
    private static int alpha(BufferedImage img, int x, int y) { return (img.getRGB(x, y) >>> 24) & 0xff; }

    /** A WebP (or anything else ffmpeg reads) as a small picture with its alpha. */
    private static BufferedImage viaFfmpeg(byte[] b) {
        Path in = null;
        try {
            in = Files.createTempFile("pixel-alpha-", ".img");
            Files.write(in, b);
            Util.Run r = Util.run(List.of("ffmpeg", "-v", "error", "-i", in.toString(), "-frames:v", "1", "-vf", "scale=64:64", "-f", "rawvideo", "-pix_fmt", "rgba", "-"), null);
            if (r.code() != 0 || r.out().length < 64 * 64 * 4) return null;
            BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            byte[] p = r.out();
            for (int i = 0; i < 64 * 64; i++) img.setRGB(i % 64, i / 64, ((p[i * 4 + 3] & 0xff) << 24) | ((p[i * 4] & 0xff) << 16) | ((p[i * 4 + 1] & 0xff) << 8) | (p[i * 4 + 2] & 0xff));
            return img;
        } catch (IOException e) { return null; }
        finally { Util.deleteQuietly(in); }
    }

    /** The picture's bytes, or null when it's bigger than max. (code review 2026-12-02 #24) Read as it comes and stopped at
     *  max: four 30–80 MB originals at once used to arrive whole in the studio's 256 MB before the size was looked at. */
    private static byte[] fetch(String url, int max) {
        if (url == null || !url.startsWith("http")) return null;
        try {
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(15))
                    .header("User-Agent", UA).header("Accept", "image/*,*/*").GET().build();
            java.net.http.HttpResponse<java.io.InputStream> r = Net.CLIENT.send(req, java.net.http.HttpResponse.BodyHandlers.ofInputStream());
            try (java.io.InputStream in = r.body()) {
                if (r.statusCode() != 200 || r.headers().firstValueAsLong("Content-Length").orElse(0) > max) return null;
                byte[] b = in.readNBytes(max + 1);
                return b.length > max ? null : b;
            }
        } catch (java.io.IOException | IllegalArgumentException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** One search result → {key, type, thumb, url}: how to name and check it. */
    public record Item(String key, String type, String thumb, String url) {}

    /** Marks each search result with transparent: true | false | null. With check, the unknown ones are looked at
     *  (their thumbnail, else the file itself when the thumbnail lost its alpha, as a JPEG does), four at a time,
     *  within about 25 s in all; the answers are kept. */
    public static void mark(List<Object> results, java.util.function.Function<Map<String, Object>, Item> itemOf, boolean check) {
        List<Map<String, Object>> todo = new ArrayList<>();
        List<Item> items = new ArrayList<>();
        for (Object o : results) {
            Map<String, Object> x = Util.map(o);
            Item it = itemOf.apply(x);
            Boolean t = byType(it.type());
            if (t == null) t = cached(it.key());
            x.put(Keys.TRANSPARENT, t);
            if (t == null && check) { todo.add(x); items.add(it); }
        }
        if (todo.isEmpty()) return;
        ExecutorService pool = Executors.newFixedThreadPool(4, (r) -> { Thread th = new Thread(r, "alpha-check"); th.setDaemon(true); return th; });
        List<Future<Boolean>> fs = new ArrayList<>();
        for (Item it : items) fs.add(pool.submit(() -> {
            byte[] b = fetch(it.thumb(), 3_000_000);
            Boolean t = ofBytes(b);
            if ((t == null || (!t && b != null && (b[0] & 0xff) == 0xff)) && it.url() != null && !it.url().equals(it.thumb())) t = ofBytes(fetch(it.url(), 6_000_000));   // the thumbnail is a JPEG: the file itself
            return t;
        }));
        pool.shutdown();
        long until = System.currentTimeMillis() + 25_000;
        Map<String, Boolean> found = new LinkedHashMap<>();
        for (int i = 0; i < fs.size(); i++) {
            Boolean t = null;
            try { t = fs.get(i).get(Math.max(1, until - System.currentTimeMillis()), TimeUnit.MILLISECONDS); }
            catch (Exception e) { fs.get(i).cancel(true); }
            todo.get(i).put(Keys.TRANSPARENT, t);
            if (t != null) found.put(items.get(i).key(), t);
        }
        pool.shutdownNow();
        remember(found);
    }

    /** On start, once: every saved picture without transparent is looked at (outside the lock), then recorded. */
    public static void start() {
        Thread t = new Thread(() -> {
            List<Map<String, Object>> todo = new ArrayList<>();
            synchronized (Store.LOCK) { for (Map<String, Object> x : Store.IMAGES.values()) if (!x.containsKey(Keys.TRANSPARENT)) todo.add(x); }
            if (todo.isEmpty()) return;
            Map<String, Boolean> got = new LinkedHashMap<>();
            for (Map<String, Object> x : todo) {
                Boolean v = Util.truthy(x, Keys.LOTTIE) ? Boolean.TRUE : ofFile(Config.ud().resolve(Util.str(x, Keys.FILE)));
                if (v != null) got.put(Util.str(x, Keys.ID), v);
            }
            synchronized (Store.LOCK) {
                for (var e : got.entrySet()) {
                    Map<String, Object> x = Store.IMAGES.get(e.getKey());
                    if (x == null || x.containsKey(Keys.TRANSPARENT)) continue;
                    x.put(Keys.TRANSPARENT, e.getValue());
                    MediaStore.saveImage(x);
                }
                MediaStore.writeIndex();
            }
        }, "alpha-images");
        t.setDaemon(true);
        t.start();
    }
}
