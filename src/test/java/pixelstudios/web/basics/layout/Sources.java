package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The studio's source files, as the layout guard looks at them. Package names are given without "pixelstudios.". */
public final class Sources {
    private Sources() {}

    /** One core Java file: the package it declares, the one its folder stands for, and the studio packages it uses. */
    public record Source(String path, String declared, String folder, Set<String> uses) {}

    private static final Pattern DECLARED = Pattern.compile("(?m)^\\s*package\\s+pixelstudios\\.([\\w.]+)\\s*;");
    /** A studio class named in code, by import or in full: pixelstudios.<package>.<Class or *> */
    private static final Pattern USED = Pattern.compile("\\bpixelstudios\\.((?:[a-z]\\w*\\.)*?[a-z]\\w*)\\.(?=[A-Z*])");
    /** What isn't code: comments, text blocks, strings and single characters. */
    private static final Pattern NOT_CODE = Pattern.compile(
            "//[^\\n]*|/\\*.*?\\*/|\"\"\".*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])+'", Pattern.DOTALL);
    private static final Pattern CODE_FILE = Pattern.compile(".*\\.(java|js|mjs|css|html|py|sh)");
    /** Not ours to split: the user's data, the old Python tests, and code copied in from elsewhere. */
    private static final Set<String> SKIPPED_FOLDERS = Set.of("user-data", "build", "deprecated-python-based-tests", "data", "sculta", "vendor",
            "__pycache__", ".git", "node_modules");

    /** Java source with its comments and text taken out. */
    static String code(String javaText) { return NOT_CODE.matcher(javaText).replaceAll(" "); }

    public static Set<String> uses(String javaText) {
        Set<String> found = new TreeSet<>();
        Matcher m = USED.matcher(NOT_CODE.matcher(javaText).replaceAll(" "));
        while (m.find()) found.add(m.group(1));
        return found;
    }

    /** Every Java file of the studio itself (add-ons keep their own folders). */
    public static List<Source> core() throws IOException {
        Path base = TestEnvironment.ROOT.resolve("src/main/java/pixelstudios");
        List<Source> all = new ArrayList<>();
        try (var files = Files.walk(base)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String text = Files.readString(f);
                Matcher m = DECLARED.matcher(text);
                String folder = base.relativize(f.getParent()).toString().replace('\\', '/').replace('/', '.');
                all.add(new Source(TestEnvironment.ROOT.relativize(f).toString().replace('\\', '/'), m.find() ? m.group(1) : "", folder, uses(text)));
            }
        }
        return all;
    }

    /** Every Java file of the add-ons' server parts. {@code declared} is its package; {@code folder} is what its folders
     *  under server/ say the package ends in. */
    public static List<Source> addOns() throws IOException {
        List<Source> all = new ArrayList<>();
        for (String path : live().keySet()) {
            int at = path.indexOf("/server/");
            if (!path.startsWith("user-additional-features/") || !path.endsWith(".java") || at < 0 || path.contains("/test/")) continue;
            String text = Files.readString(TestEnvironment.ROOT.resolve(path));
            Matcher m = DECLARED.matcher(text);
            String inside = path.substring(at + "/server/".length());
            String folder = inside.contains("/") ? inside.substring(0, inside.lastIndexOf('/')).replace('/', '.') : "";
            all.add(new Source(path, m.find() ? m.group(1) : "", folder, uses(text)));
        }
        return all;
    }

    /** The add-on a file belongs to: its folder right under user-additional-features/ (its features count as part of it). */
    public static String addOnOf(Source s) { return s.path().split("/")[1]; }

    /** Folders holding Java files, the studio's, the add-ons' and the tests', that have no README.md. */
    public static List<String> withoutReadme() throws IOException {
        Set<String> missing = new TreeSet<>();
        for (String path : live().keySet()) {
            if (!path.endsWith(".java")) continue;
            String folder = path.substring(0, path.lastIndexOf('/'));
            if (!Files.exists(TestEnvironment.ROOT.resolve(folder).resolve("README.md"))) missing.add(folder);
        }
        return new ArrayList<>(missing);
    }

    /** Storage paths worked out in code: Layout.dir and Store's path methods, which only store may call. */
    private static final Pattern STORAGE = Pattern.compile("\\bLayout\\.dir\\(|\\bStore\\.(settingsPath|projectPath|layoutPath|customSitePath|siteMarksPath|"
            + "reelDir|downloadsDir|clipPath|publishPath|udRel|ud)\\(|\\bStore::udRel\\b");

    /** The files outside store (and its sub-packages) that do, the add-ons' included. */
    public static List<String> reachingIntoStorage() throws IOException {
        List<String> out = new ArrayList<>();
        for (String path : live().keySet()) {
            if (!path.endsWith(".java") || path.startsWith("src/test/") || path.contains("/test/") || path.startsWith("src/main/java/pixelstudios/store/")) continue;
            if (STORAGE.matcher(NOT_CODE.matcher(Files.readString(TestEnvironment.ROOT.resolve(path))).replaceAll(" ")).find()) out.add(path);
        }
        return out;
    }

    /** A method that routes a request: it takes a Request, is called route, network, or …Route, and has a body (the bare
     *  declaration in the http.Routes interface routes nothing). */
    private static final Pattern ROUTE = Pattern.compile("\\bResponse\\s+(route|network|\\w+Route)\\s*\\(\\s*Request\\b[^)]*\\)[^{;]*\\{");

    /** Core files outside web that route requests. Add-ons plug their own routes in through the addons package. */
    public static List<String> routingOutsideWeb() throws IOException {
        List<String> out = new ArrayList<>();
        for (Source s : core()) {
            if (s.folder().equals("web") || s.folder().equals("addons")) continue;
            if (ROUTE.matcher(NOT_CODE.matcher(Files.readString(TestEnvironment.ROOT.resolve(s.path()))).replaceAll(" ")).find()) out.add(s.path());
        }
        return out;
    }

    /** A "?" button's markup in page code: its class in a class list, or a class made up for one. */
    private static final Pattern HELP_BUTTON = Pattern.compile("class=\\\\?[\"'][^\"'>]*\\b(help-i|\\w+-qmark)\\b");

    /** (2026-12-24) Page files that write a "?" button themselves instead of calling help() (a copy looked right but didn't open). */
    public static List<String> writingTheirOwnHelpButton() throws IOException {
        List<String> out = new ArrayList<>();
        for (String path : live().keySet())
            if (path.endsWith(".js") && !path.startsWith("src/test/") && !path.contains("/test/") && !path.equals("static/js/ui/help-button.js")
                    && HELP_BUTTON.matcher(Files.readString(TestEnvironment.ROOT.resolve(path), StandardCharsets.ISO_8859_1)).find()) out.add(path);
        return out;
    }

    /** Every source file in use, with its number of lines. */
    public static Map<String, Integer> live() throws IOException {
        Map<String, Integer> lines = new TreeMap<>();
        for (String top : List.of("src", "static", "user-additional-features")) {
            Files.walkFileTree(TestEnvironment.ROOT.resolve(top), new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) {
                    return SKIPPED_FOLDERS.contains(dir.getFileName().toString()) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    String name = f.getFileName().toString();
                    if (CODE_FILE.matcher(name).matches() && !name.endsWith(".min.js")) {
                        // (read as Latin-1 so a stray byte can't stop the count)
                        lines.put(TestEnvironment.ROOT.relativize(f).toString().replace('\\', '/'), (int) Files.readString(f, StandardCharsets.ISO_8859_1).lines().count());
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return lines;
    }
}
