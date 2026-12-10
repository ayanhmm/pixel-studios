package areas.addons;

import helpers.Check;
import helpers.Env;
import helpers.Http;
import helpers.J;
import helpers.Proc;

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
final class Support {
    private Support() {}

    /** A 1x1 PNG, in base64. */
    static final String TINY_PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    static int status(String path) { return Http.call("GET", path).status(); }
    static int status(String method, String path, Object body) { return Http.call(method, path, body).status(); }
    static Http.Res post(String path, Object body) { return Http.call("POST", path, body); }
    static Http.Res get(String path) { return Http.call("GET", path); }

    /** POST these bytes as a file with this name. */
    static Http.Res raw(String path, byte[] data, String filename) {
        return Http.raw("POST", path, data, Map.of("X-Filename", filename));
    }

    /** A file the studio must not serve (or no longer has): 404 or 403. */
    static void notServed(String path, String why) {
        int st = status(path);
        Check.check(st == 404 || st == 403, why, path, st);
    }

    /** This text field of every item, as a set. */
    static Set<String> set(J list, String key) { return new LinkedHashSet<>(list.strs(key)); }

    /** The items of a list by one of their text fields (a later one wins). */
    static Map<String, J> by(J list, String key) {
        Map<String, J> out = new LinkedHashMap<>();
        for (J x : list) out.put(x.str(key), x);
        return out;
    }

    static J last(List<J> l) {
        Check.check(!l.isEmpty(), "nothing in the list");
        return l.get(l.size() - 1);
    }

    /** The last n items. */
    static List<J> tail(List<J> l, int n) { return l.subList(Math.max(0, l.size() - n), l.size()); }

    static String tail(String s, int n) { return s.substring(Math.max(0, s.length() - n)); }
    static String head(String s, int n) { return s.substring(0, Math.min(n, s.length())); }

    /** The length Python's json.dumps gives (it writes every non-ASCII character as six). */
    static int asciiLength(J j) {
        String s = j.toString();
        int n = 0;
        for (int i = 0; i < s.length(); i++) n += s.charAt(i) < 128 ? 1 : 6;
        return n;
    }

    static double round3(double x) { return Math.round(x * 1000) / 1000.0; }

    /** Where a program is on the PATH, or null. */
    static String which(String name) {
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            Path p = Path.of(dir, name);
            if (Files.isRegularFile(p) && Files.isExecutable(p)) return p.toString();
        }
        return null;
    }

    /** Run a node script; it must succeed. Left out, with a note, without node. */
    static void nodeTest(Path script, int seconds, String skipped) {
        String node = which("node");
        if (node == null) {
            Env.skip(skipped);
            return;
        }
        Proc.Out r = Proc.run(Proc.builder(node, script), seconds);
        Check.check(r.code() == 0, tail(r.all(), 1500));
    }

    /** Copy a folder and what is in it, leaving out whatever matches skip. */
    static void copyTree(Path from, Path to, Predicate<Path> skip) {
        try {
            Files.walkFileTree(from, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
                    if (!d.equals(from) && skip.test(d)) return FileVisitResult.SKIP_SUBTREE;
                    Files.createDirectories(to.resolve(from.relativize(d)));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    if (!skip.test(f)) copy(f, to.resolve(from.relativize(f)));
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new AssertionError("could not copy " + from + ": " + e);
        }
    }

    static void copyTree(Path from, Path to) { copyTree(from, to, p -> false); }

    static void copy(Path from, Path to) {
        try {
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new AssertionError("could not copy " + from + ": " + e);
        }
    }

    static Path mkdirs(Path p) {
        try {
            return Files.createDirectories(p);
        } catch (IOException e) {
            throw new AssertionError("cannot make " + p + ": " + e);
        }
    }

    static void delete(Path p) {
        try {
            Files.delete(p);
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + p + ": " + e);
        }
    }

    /** Every file below a folder (links are not followed). */
    static List<Path> filesUnder(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot list " + dir + ": " + e);
        }
    }

    /** The files directly in a folder with this ending (none when the folder isn't there). */
    static List<Path> filesIn(Path dir, String ending) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(ending)).sorted().toList();
        } catch (IOException e) {
            throw new AssertionError("cannot list " + dir + ": " + e);
        }
    }

    /** A file's text, whatever bytes are in it. */
    static String lenient(Path p) { return new String(helpers.Text.bytes(p), StandardCharsets.UTF_8); }
}
