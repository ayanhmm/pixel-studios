package pixelstudios.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Small helpers shared by every class: typed access to JSON maps, ids, times, domains, running programs. */
public final class Util {
    private Util() {}

    public static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    // ------------------------------------------------------------ JSON maps
    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>(); }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : new ArrayList<>(); }

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> maps(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (o instanceof List<?> l) for (Object x : l) if (x instanceof Map) out.add((Map<String, Object>) x);
        return out;
    }

    public static String str(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? "" : v.toString(); }

    /** A number from an outside answer, or null when it isn't one (code review 2026-12-08 #32: never text into the page). */
    public static Number number(Object v) { return v instanceof Number n && Double.isFinite(n.doubleValue()) ? n : null; }
    public static double num(Map<String, Object> m, String k) { Object v = m.get(k); return v instanceof Number n ? n.doubleValue() : 0; }

    /** Python-style truth: missing, null, false, "", 0, {} and [] are false. */
    public static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.doubleValue() != 0;
        if (v instanceof String s) return !s.isEmpty();
        if (v instanceof Map<?, ?> m) return !m.isEmpty();
        if (v instanceof List<?> l) return !l.isEmpty();
        return true;
    }

    public static boolean truthy(Map<String, Object> m, String k) { return truthy(m.get(k)); }

    public static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    /** A copy without the "_v"/"_at" stamp keys. */
    public static Map<String, Object> clean(Map<String, Object> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (m != null) m.forEach((k, v) -> { if (!k.startsWith("_")) out.put(k, v); });
        return out;
    }

    // ------------------------------------------------------------ ids, times
    public static String stamp() { return OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(STAMP); }

    public static String stamp(long epochMillis) {
        return OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), java.time.ZoneId.systemDefault())
                .truncatedTo(ChronoUnit.SECONDS).format(STAMP);
    }

    public static String hex(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    /** (2026-12-21, owner) A new item's id: its kind, "-", then 16 random hex digits (img-3f9a0c1b7e2d4a56), so an address that
     *  names an item stays short whatever its name. Items made before then keep their 6-digit ids, which still work
     *  everywhere: a check of an id's shape takes both ({@link #ID_TAIL}). */
    public static String newId(String prefix) { return prefix + "-" + hex(8); }
    /** The random part of an id, as a pattern: 16 hex digits since 2026-12-21, 6 before (both stay valid). */
    public static final String ID_TAIL = "(?:[0-9a-f]{16}|[0-9a-f]{6})";

    /** An address from another site, kept only when it's a web address (http or https); else "". (code review
     *  2026-12-02 #9: a javascript: address from a search result would have become a clickable link in the studio.) */
    public static String webUrl(Object v) {
        String t = v == null ? "" : String.valueOf(v).strip();
        String l = t.toLowerCase(java.util.Locale.ROOT);
        return l.startsWith("https://") || l.startsWith("http://") ? t : "";
    }

    /** Text cut to at most n characters, ending in "…" when it was longer. */
    public static String cut(String s, int n) { return s == null ? "" : s.length() > n ? head(s, Math.max(0, n - 1)) + "…" : s; }
    /** At most n chars of s, never ending half-way through an emoji or other two-char character (code review 2026-12-02
     *  #16: a title cut in the middle of 🐆 made Java refuse every file name made from it). */
    public static String head(String s, int n) {
        if (s == null) return "";
        if (s.length() <= n) return s;
        int end = n > 0 && Character.isHighSurrogate(s.charAt(n - 1)) ? n - 1 : n;
        return s.substring(0, end);
    }

    public static double now() { return System.currentTimeMillis() / 1000.0; }

    public static double round2(double v) { return Math.round(v * 100) / 100.0; }
    /** To the millisecond: how times inside a video are kept. */
    public static double round3(double v) { return Math.round(v * 1000) / 1000.0; }

    /** A file name without its extension (what follows its last dot). */
    public static String stem(String fileName) { return fileName.replaceFirst("\\.[^.]*$", ""); }

    // ------------------------------------------------------------ names and domains
    public static String slug(String text, String fallback) {
        String s = String.valueOf(text).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) s = s.substring(0, 40);
        return s.isEmpty() ? fallback : s;
    }

    /** app.klingai.com -> klingai.com (good enough to tell the video sites apart). */
    public static String baseDomain(String host) {
        if (host == null) return "";
        String[] p = host.toLowerCase(Locale.ROOT).replaceAll("^\\.+|\\.+$", "").split("\\.");
        return p.length >= 2 && !p[p.length - 2].isEmpty() ? p[p.length - 2] + "." + p[p.length - 1] : "";
    }

    public static String hostOf(String url) {
        try { return URI.create(url.trim()).getHost(); } catch (Exception e) { return null; }
    }

    public static List<String> splitDomains(String text) {
        List<String> out = new ArrayList<>();
        for (String d : (text == null ? "" : text).split("[,\\s]+")) {
            d = d.trim().toLowerCase(Locale.ROOT);
            if (d.isEmpty()) continue;
            if (d.contains("://")) d = hostOf(d);
            String b = baseDomain(d);
            if (!b.isEmpty() && !out.contains(b)) out.add(b);
        }
        return out;
    }

    // ------------------------------------------------------------ running programs
    public record Run(int code, byte[] out, String err) {
        public String outText() { return new String(out, java.nio.charset.StandardCharsets.UTF_8).trim(); }
        /** The last line of what it printed as errors ("" when nothing). */
        public String lastErr() { return err.lines().reduce((a, b) -> b).orElse(""); }
    }

    /**
     * (review 2026-12-23) How long a tool (ffmpeg, ffprobe, sips…) runs before the person is asked whether to keep waiting or stop it
     * (2026-12-24: it is never cut off on its own). PIXEL_STUDIOS_TOOL_SECONDS changes it; 0 means never ask, as it was.
     */
    static final long TOOL_SECONDS = seconds("PIXEL_STUDIOS_TOOL_SECONDS", 1800);
    /** Renders (Compile, the film editor's export) are long by nature and the owner can stop them, so they get far longer. */
    static final long RENDER_SECONDS = seconds("PIXEL_STUDIOS_RENDER_SECONDS", 6 * 3600);

    private static long seconds(String name, long missing) {
        String v = System.getenv(name);
        try { return v == null || v.isBlank() ? missing : Long.parseLong(v.strip()); } catch (NumberFormatException e) { return missing; }
    }

    /** The stream readers run here, not on the common ForkJoinPool: they block for as long as the tool runs, and the
     *  common pool is sized to the cores and shared with everything else in the studio. */
    private static final java.util.concurrent.ExecutorService PIPES = java.util.concurrent.Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tool-pipe");
        t.setDaemon(true);
        return t;
    });

    /**
     * Waits for the process. Past its limit (0 = none) it is not cut off: SlowTools asks the person (a pop-up on the page)
     * whether to keep waiting or stop it, and with no answer it goes on running. -2 says it was stopped at their word.
     */
    static int finish(Process p, long limit, String tool) throws InterruptedException {
        if (limit <= 0) return p.waitFor();
        long started = System.currentTimeMillis();
        while (!p.waitFor(limit, java.util.concurrent.TimeUnit.SECONDS)) {
            String id = SlowTools.open(tool, limit, started);
            try {
                String said = null;
                while (said == null) {
                    if (p.waitFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)) return p.exitValue();
                    said = SlowTools.answered(id);
                }
                if (said.equals("stop")) {
                    p.destroyForcibly();
                    p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
                    return -2;
                }
            } finally { SlowTools.close(id); }   // "keep": wait another limit, then ask again
        }
        return p.exitValue();
    }

    /** The name a person knows a tool by: ffmpeg, not its whole path. */
    private static String toolName(List<String> cmd) {
        String first = cmd.isEmpty() ? "a tool" : cmd.get(0);
        return first.substring(first.lastIndexOf('/') + 1);
    }

    private static String tooLong(long limit) { return "the tool was stopped at your word, after running past its usual " + limit + " seconds"; }

    public static Run run(List<String> cmd, byte[] stdin) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).start();
            Process proc = p;
            CompletableFuture<byte[]> out = CompletableFuture.supplyAsync(() -> readAll(proc.getInputStream()), PIPES);
            CompletableFuture<byte[]> err = CompletableFuture.supplyAsync(() -> readAll(proc.getErrorStream()), PIPES);
            try (OutputStream os = p.getOutputStream()) { if (stdin != null) os.write(stdin); }
            int code = finish(p, TOOL_SECONDS, toolName(cmd));
            if (code == -2) return new Run(-2, new byte[0], tooLong(TOOL_SECONDS));
            return new Run(code, out.join(), new String(err.join(), java.nio.charset.StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            return new Run(-1, new byte[0], e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Run(-1, new byte[0], "interrupted");
        } finally {
            if (p != null && p.isAlive()) p.destroyForcibly();   // interrupted, or the write to it failed: never leave it running
        }
    }

    /**
     * (review 2026-12-23) ffmpeg says "No such filter: 'drawtext'" or "Unknown encoder 'libwebp'" when it was built
     * without a part the studio uses. On its own that tells the owner nothing, so this adds what to do about it.
     */
    public static String withToolAdvice(String err) {
        java.util.regex.Matcher m = TOOL_PART.matcher(String.valueOf(err));
        if (!m.find()) return err;
        String part = m.group(1) != null ? m.group(1) : m.group(2);
        return err + "\n\nThis ffmpeg was built without " + part + ". Everything else in the studio works. A build with it:"
                + " " + Computer.installFullFfmpeg();
    }

    private static final java.util.regex.Pattern TOOL_PART =
            java.util.regex.Pattern.compile("No such filter: '([^']+)'|Unknown encoder '([^']+)'");

    public static Run run(String... cmd) { return run(List.of(cmd), null); }

    /** Told the process each runLines starts on this thread (the builder keeps it, so a build can be stopped). */
    private static final ThreadLocal<java.util.function.Consumer<Process>> ON_START = new ThreadLocal<>();

    public static void onStart(java.util.function.Consumer<Process> told) { ON_START.set(told); }

    /**
     * (review 2026-12-23) Is this path really inside that folder? Both sides are resolved to their real places first, so
     * a link inside the folder that points somewhere else is not inside it (the text of a path said it was, which is how
     * a sign-in file could have been served as a picture or written into a video frame), and the folder itself reached
     * through a link still counts. A path that isn't there, or can't be read, is not inside — every caller here wants an
     * existing file. Four places were each doing this their own way: web/FileServing, the renderer's picture inlining,
     * and Auto-pilot's two file tools.
     */
    public static boolean inside(java.nio.file.Path p, java.nio.file.Path root) {
        if (p == null || root == null) return false;
        try { return p.toRealPath().startsWith(root.toRealPath()); }
        catch (IOException e) { return false; }   // not there, or can't be read: not inside
    }

    /** Deletes a file if it's there; true when it was. */
    public static boolean deleteQuietly(java.nio.file.Path p) {
        for (int tries = 1; ; tries++) {
            try { return p != null && java.nio.file.Files.deleteIfExists(p); }
            catch (IOException e) {   // (2026-12-24) Windows keeps a file a stopped program had open for a moment longer
                if (!Computer.WINDOWS || tries >= 5 || e instanceof java.nio.file.DirectoryNotEmptyException) return false;
                sleep(0.05);
            }
        }
    }

    /** Runs a command, handing each line it prints to onLine as it comes (ffmpeg's -progress); its errors are kept. */
    public static Run runLines(List<String> cmd, java.util.function.Consumer<String> onLine) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).start();
            Process proc = p;
            if (ON_START.get() != null) ON_START.get().accept(p);
            p.getOutputStream().close();
            CompletableFuture<byte[]> err = CompletableFuture.supplyAsync(() -> readAll(proc.getErrorStream()), PIPES);
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) { try { onLine.accept(line); } catch (RuntimeException ignored) { /* only progress */ } }
            }
            int code = finish(p, RENDER_SECONDS, toolName(cmd));
            if (code == -2) return new Run(-2, new byte[0], tooLong(RENDER_SECONDS));
            return new Run(code, new byte[0], new String(err.join(), java.nio.charset.StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            return new Run(-1, new byte[0], e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Run(-1, new byte[0], "interrupted");
        } finally {
            if (p != null && p.isAlive()) p.destroyForcibly();
        }
    }

    public static byte[] readAll(InputStream in) {
        try (in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            in.transferTo(b);
            return b.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    public static String tail(String s, int n) { return s.length() > n ? s.substring(s.length() - n) : s; }

    public static void daemon(Runnable r) {
        Thread t = new Thread(r);
        t.setDaemon(true);
        t.start();
    }

    public static void sleep(double seconds) {
        try { Thread.sleep((long) (seconds * 1000)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
