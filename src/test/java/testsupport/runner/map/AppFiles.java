package testsupport.runner.map;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** The studio's files, as the test map sees them. */
public final class AppFiles {
    private AppFiles() {}

    private static final Set<String> SKIP_DIRS = Set.of(".git", "build", "user-data", "node_modules", "__pycache__", "models", ".claude");

    /** Every studio file the map has to cover, as paths from the app folder. */
    public static List<String> tracked() {
        List<String> out = new ArrayList<>();
        try {
            Files.walkFileTree(TestEnvironment.ROOT, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                    return !d.equals(TestEnvironment.ROOT) && SKIP_DIRS.contains(d.getFileName().toString()) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    String n = f.getFileName().toString();
                    // .index.json: the drawing desk writes them beside its packs
                    if (Files.isRegularFile(f) && !n.equals(".DS_Store") && !n.endsWith(".pyc") && !n.endsWith(".index.json") && !SKIP_DIRS.contains(n))
                        out.add(TestEnvironment.ROOT.relativize(f).toString().replace('\\', '/'));
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new AssertionError("cannot list the studio's files: " + e);
        }
        Collections.sort(out);
        return out;
    }

    /** Whether a file is the tests' own Java: src/test/, or an add-on's test/ folder. */
    public static boolean isTestCode(String path) {
        return path.endsWith(".java") && (path.startsWith("src/test/") || path.startsWith("user-additional-features/") && path.contains("/test/"));
    }

    public static boolean there(String path) { return Files.isRegularFile(TestEnvironment.ROOT.resolve(path)); }

    public static String read(String path) { return new String(Text.bytes(TestEnvironment.ROOT.resolve(path)), StandardCharsets.UTF_8); }

    public static String hash(String path) { return JavaMethods.hash(Text.bytes(TestEnvironment.ROOT.resolve(path))); }

    /** The name without its folders. */
    public static String base(String path) { return path.substring(path.lastIndexOf('/') + 1); }

    /** {method key: hash} of a Java file. */
    public static JsonValue methodHashes(String path) {
        JsonValue out = JsonValue.obj();
        JavaMethods.of(read(path)).forEach((k, v) -> out.put(k, v.hash()));
        return out;
    }
}
