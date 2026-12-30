package pixelstudios.addons.semantic.service;

import pixelstudios.addons.semantic.dao.IndexDao;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The index's limits (2026-12-29, the owner): what the config file says ({@code resources/configs/semantic-index.json}:
 * how many files a new index starts with, the average file size from which they double, the lists the studio ships) and
 * what the owner may choose in Site Settings → Semantic index (the most files, how long the to-do list may get).
 */
public final class IndexLimits {
    private IndexLimits() {}

    /** The most files the owner may choose. */
    public static final List<Long> MAX_FILES = List.of(64L, 256L, 1024L);
    public static final long MAX_FILES_DEFAULT = 1024;
    /** How long the to-do list may get before it is cleared in the background (also how many items a model is sent at once). */
    public static final List<Long> TODO_MAX = List.of(10L, 25L, 50L, 100L);
    public static final long TODO_MAX_DEFAULT = 25;

    /** How many files a new index starts with. */
    public static int startFiles() {
        long n = (long) num(IndexDao.limits(), "start_files", 16);
        return n >= 1 && n <= 1024 && Long.bitCount(n) == 1 ? (int) n : 16;
    }

    /** From what average file size (bytes) the files double. */
    public static long splitAboveBytes() {
        double kb = num(IndexDao.limits(), "split_above_kb", 256);
        return kb >= 1 && kb <= 1_048_576 ? (long) (kb * 1024) : 256 * 1024;
    }

    /** The lists the studio ships items of: compared again after it was updated. */
    public static List<String> shippedSources() {
        Object l = IndexDao.limits().get("shipped_sources");
        List<String> out = new ArrayList<>();
        if (l instanceof List<?> xs) for (Object x : xs) if (x instanceof String s) out.add(s);
        return l instanceof List<?> ? out : List.of("templates", "blocks", "movements", "poses", "aspects", "guides", "instructions", "styles", "readymades");
    }

    /** A fingerprint of the studio's own shipped files (their names, sizes and times; never user-data): it changes when
     *  the studio is updated. "" when it can't be read. */
    public static String shippedStamp() {
        Object l = IndexDao.limits().get("shipped_folders");
        List<String> folders = new ArrayList<>();
        if (l instanceof List<?> xs) for (Object x : xs) if (x instanceof String s && !s.contains("..")) folders.add(s);
        if (folders.isEmpty()) folders = List.of("src/main/resources", "user-additional-features");
        Path app = Config.app();
        if (app == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String f : folders) {
                Path root = app.resolve(f).normalize();
                if (!root.startsWith(app.normalize()) || !Files.isDirectory(root)) continue;
                try (Stream<Path> s = Files.walk(root)) {
                    for (Path p : s.filter(Files::isRegularFile).filter(p -> !skip(app.relativize(p).toString().replace('\\', '/'))).sorted().toList()) {
                        md.update(app.relativize(p).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8));
                        md.update((":" + Files.size(p) + ":" + Files.getLastModifiedTime(p).toMillis() + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                }
            }
            return HexFormat.of().formatHex(md.digest()).substring(0, 16);
        } catch (IOException | RuntimeException | NoSuchAlgorithmException e) { return ""; }
    }

    private static boolean skip(String rel) {
        return rel.contains("/user-data/") || rel.startsWith("user-data/") || rel.contains("/.") || rel.contains("/test/") || rel.endsWith(".java");
    }

    private static double num(Map<String, Object> m, String k, double d) { return m.get(k) instanceof Number n ? n.doubleValue() : d; }

    /** The owner's choice, or the default when it isn't one of the allowed values. */
    public static long pick(Object v, List<Long> allowed, long dflt) {
        return v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()) && allowed.contains(n.longValue()) ? n.longValue() : dflt;
    }
}
