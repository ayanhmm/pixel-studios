import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Builds the studio when its Java sources changed: what run.sh does on a Mac, for run.bat on Windows (2026-12-24).
 * Run straight from its source, from the app folder: java src/main/windows/StudioBuilder.java
 * It works on any computer, so the tests can try it on a Mac too. Keep it in step with run.sh.
 */
final class StudioBuilder {
    private StudioBuilder() {}

    private static final Pattern HOLDS = Pattern.compile("\"holds\"\\s*:\\s*\"(user-accessible-[a-z-]*)\"");

    public static void main(String[] args) throws IOException {
        Path classes = Path.of(setting("PIXEL_STUDIOS_CLASSES", "build/classes")), addOns = Path.of(setting("PIXEL_STUDIOS_ADDONS", "user-additional-features"));
        List<Path> sources = new ArrayList<>(java(Path.of("src/main/java")));
        for (Path d : folders(addOns)) addOnSources(d, sources);
        List<String> list = sources.stream().map(p -> p.toString().replace('\\', '/')).sorted().toList();
        if (upToDate(classes, sources, String.join("\n", list))) return;
        System.out.println("Building Pixel Studios...");
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) { System.err.println("This Java can't build: install a JDK (21 or newer), not only a JRE."); System.exit(1); }
        long mine = ProcessHandle.current().pid();
        Path made = classes.resolveSibling(classes.getFileName() + ".new-" + mine), old = classes.resolveSibling(classes.getFileName() + ".old-" + mine);
        try {
            Files.createDirectories(made);
            List<String> how = new ArrayList<>(List.of("--release", "21", "-Xlint:all", "-Werror", "-encoding", "UTF-8", "-d", made.toString()));
            how.addAll(list);
            if (javac.run(null, null, null, how.toArray(new String[0])) != 0) System.exit(1);
            Files.writeString(made.resolve(".sources"), String.join("\n", list));
            // Java's name lookups go through the studio's own resolver (pixelstudios.util.PinnedResolverProvider)
            Path services = Files.createDirectories(made.resolve("META-INF/services"));
            Files.writeString(services.resolve("java.net.spi.InetAddressResolverProvider"), "pixelstudios.util.PinnedResolverProvider\n");
            Files.writeString(made.resolve(".built"), "");
            // swapped in: a studio already running from the old folder never finds it half made
            if (Files.isDirectory(classes)) Files.move(classes, old);
            Files.move(made, classes);
        } finally {
            remove(made);
            remove(old);
        }
    }

    private static String setting(String name, String usual) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? usual : v;
    }

    /** Only add-ons in their proper places are built, the same rule as run.sh: a folder with addon.json, and those in the folder it "holds". */
    private static void addOnSources(Path folder, List<Path> out) throws IOException {
        Path about = folder.resolve("addon.json");
        if (!Files.isRegularFile(about)) return;
        out.addAll(java(folder.resolve("server")));
        Matcher m = HOLDS.matcher(Files.readString(about));
        if (m.find()) for (Path inner : folders(folder.resolve(m.group(1)))) addOnSources(inner, out);
    }

    private static List<Path> java(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> all = Files.walk(dir)) { return all.filter(p -> p.toString().endsWith(".java")).toList(); }
    }

    private static List<Path> folders(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> all = Files.list(dir)) { return all.filter(Files::isDirectory).sorted().toList(); }
    }

    private static boolean upToDate(Path classes, List<Path> sources, String list) throws IOException {
        Path built = classes.resolve(".built"), was = classes.resolve(".sources");
        if (!Files.isRegularFile(built) || !Files.isRegularFile(was) || !Files.readString(was).equals(list)) return false;
        FileTime at = Files.getLastModifiedTime(built);
        for (Path p : sources) if (Files.getLastModifiedTime(p).compareTo(at) > 0) return false;
        return true;
    }

    private static void remove(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> all = Files.walk(dir)) {
            for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
