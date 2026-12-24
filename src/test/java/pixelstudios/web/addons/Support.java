package pixelstudios.web.addons;

import testsupport.helpers.Check;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Small helpers the add-on groups share. */
public final class Support {
    private Support() {}

    /** A 1x1 PNG, in base64. */
    public static final String TINY_PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    public static int status(String path) { return Http.call("GET", path).status(); }
    public static int status(String method, String path, Object body) { return Http.call(method, path, body).status(); }
    public static Http.Res post(String path, Object body) { return Http.call("POST", path, body); }
    public static Http.Res get(String path) { return Http.call("GET", path); }

    /** POST these bytes as a file with this name. */
    public static Http.Res raw(String path, byte[] data, String filename) {
        return Http.raw("POST", path, data, Map.of("X-Filename", filename));
    }

    /** A file the studio must not serve (or no longer has): 404 or 403. */
    public static void notServed(String path, String why) {
        int st = status(path);
        Check.check(st == 404 || st == 403, why, path, st);
    }

    /** This text field of every item, as a set. */
    public static Set<String> set(JsonValue list, String key) { return new LinkedHashSet<>(list.strs(key)); }

    /** The items of a list by one of their text fields (a later one wins). */
    public static Map<String, JsonValue> by(JsonValue list, String key) {
        Map<String, JsonValue> out = new LinkedHashMap<>();
        for (JsonValue x : list) out.put(x.str(key), x);
        return out;
    }

    public static JsonValue last(List<JsonValue> l) {
        Check.check(!l.isEmpty(), "nothing in the list");
        return l.get(l.size() - 1);
    }

    /** The last n items. */
    public static List<JsonValue> tail(List<JsonValue> l, int n) { return l.subList(Math.max(0, l.size() - n), l.size()); }

    public static String tail(String s, int n) { return s.substring(Math.max(0, s.length() - n)); }
    public static String head(String s, int n) { return s.substring(0, Math.min(n, s.length())); }

    /** The length Python's json.dumps gives (it writes every non-ASCII character as six). */
    public static int asciiLength(JsonValue j) {
        String s = j.toString();
        int n = 0;
        for (int i = 0; i < s.length(); i++) n += s.charAt(i) < 128 ? 1 : 6;
        return n;
    }

    public static double round3(double x) { return Math.round(x * 1000) / 1000.0; }

    /** Where a program is on the PATH, or null. */
    public static String which(String name) {
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            Path p = Path.of(dir.replace("\"", ""), TestEnvironment.WINDOWS ? name + ".exe" : name);
            if (Files.isRegularFile(p) && Files.isExecutable(p)) return p.toString();
        }
        return null;
    }

    /** Run a node script; it must succeed. Left out, with a note, without node. */
    public static void nodeTest(Path script, int seconds, String skipped) {
        String node = which("node");
        if (node == null) {
            TestEnvironment.skip(skipped);
            return;
        }
        Programs.Out r = Programs.run(Programs.builder(node, script), seconds);
        Check.check(r.code() == 0, tail(r.all(), 1500));
    }

    /** Copy a folder and what is in it, leaving out whatever matches skip. */
    public static void copyTree(Path from, Path to, Predicate<Path> skip) {
        try {
            Files.walkFileTree(from, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
                    if (!d.equals(from) && skip.test(d)) return FileVisitResult.SKIP_SUBTREE;
                    Files.createDirectories(to.resolve(from.relativize(d)));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    if (!skip.test(f) && Files.exists(f)) copy(f, to.resolve(from.relativize(f)));   // not a link to nothing (an open Chrome profile has them)
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new AssertionError("could not copy " + from + ": " + e);
        }
    }

    public static void copyTree(Path from, Path to) { copyTree(from, to, p -> false); }

    public static void copy(Path from, Path to) {
        try {
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new AssertionError("could not copy " + from + ": " + e);
        }
    }

    public static Path mkdirs(Path p) {
        try {
            return Files.createDirectories(p);
        } catch (IOException e) {
            throw new AssertionError("cannot make " + p + ": " + e);
        }
    }

    public static void delete(Path p) {
        try {
            Files.delete(p);
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + p + ": " + e);
        }
    }

    /** Every file below a folder (links are not followed). */
    public static List<Path> filesUnder(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot list " + dir + ": " + e);
        }
    }

    /** The files directly in a folder with this ending (none when the folder isn't there). */
    public static List<Path> filesIn(Path dir, String ending) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(ending)).sorted().toList();
        } catch (IOException e) {
            throw new AssertionError("cannot list " + dir + ": " + e);
        }
    }

    /** A file's text, whatever bytes are in it. */
    public static String lenient(Path p) { return new String(testsupport.helpers.Text.bytes(p), StandardCharsets.UTF_8); }
}
