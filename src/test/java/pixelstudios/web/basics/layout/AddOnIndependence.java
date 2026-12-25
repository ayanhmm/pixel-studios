package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The add-on independence rule (2026-12-15): add-ons must stay independent. One may need another only when it sits inside
 * that add-on's folder; separate add-ons never require each other or import each other's code, and do more when another is
 * installed (a check like {@code AddOns.has("cover-maker")} or {@code ADDONS["3d-player"]}) while working without it.
 * This finds the part a test can see: code of an add-on that names a sibling add-on's folder, Java package or served files,
 * and an addon.json that says it requires something. (Tests, vendored code and Sculta's files are not looked at.)
 */
public final class AddOnIndependence {
    private AddOnIndependence() {}

    private static final Path ADDONS = TestEnvironment.ROOT.resolve("user-additional-features");
    private static final Pattern CODE_FILE = Pattern.compile(".*\\.(java|js|mjs|css|html|py|sh|json)");
    private static final Set<String> SKIPPED = Set.of("test", "vendor", "sculta", "wasm", "user-data", "build", "__pycache__", "node_modules");
    private static final Pattern COMMENTS = Pattern.compile("/\\*.*?\\*/|(?<=\\s|^)//[^\\n]*", Pattern.DOTALL | Pattern.MULTILINE);
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PACKAGE = Pattern.compile("(?m)^\\s*package\\s+(pixelstudios\\.addons\\.\\w+)");
    private static final Pattern NEEDS = Pattern.compile("\"(requires|needs|depends\\w*|dependencies)\"\\s*:");

    /** What one add-on (a folder directly in user-additional-features/) is called in code: its folder, ids, Java package. */
    public record Names(String folder, Set<String> ids, Set<String> packages) {}

    /** What a file of an add-on names of the add-ons beside it: one line each (empty when it is independent). */
    public static List<String> naming(String path, String text, List<Names> siblings) {
        List<String> found = new ArrayList<>();
        String code = COMMENTS.matcher(text).replaceAll(" ");
        for (Names s : siblings) {
            if (Pattern.compile("user-additional-features/" + Pattern.quote(s.folder()) + "\\b|\\.\\./" + Pattern.quote(s.folder()) + "/").matcher(code).find())
                found.add(path + " names the folder of the add-on '" + s.folder() + "'");
            for (String pkg : s.packages())
                if (Pattern.compile("\\b" + Pattern.quote(pkg) + "\\b").matcher(code).find())
                    found.add(path + " names the code of the add-on '" + s.folder() + "' (" + pkg + ")");
            for (String id : s.ids())
                if (Pattern.compile("AddOns\\.folder\\(\\s*\"" + Pattern.quote(id) + "\"|/addons/" + Pattern.quote(id) + "/").matcher(code).find())
                    found.add(path + " reaches into the files of the add-on '" + id + "' (ask through its route, or only do more when AddOns.has / ADDONS says it is there)");
        }
        if (path.endsWith("/addon.json") && NEEDS.matcher(code).find()) found.add(path + " says it requires something: add-ons never require each other");
        return found;
    }

    /** The add-ons directly in user-additional-features/, by what they are called. */
    public static Map<String, Names> all() throws IOException {
        Map<String, Names> out = new TreeMap<>();
        try (Stream<Path> dirs = Files.list(ADDONS)) {
            for (Path d : dirs.filter(p -> Files.isRegularFile(p.resolve("addon.json"))).sorted().toList()) {
                Set<String> ids = new TreeSet<>(), packages = new TreeSet<>();
                try (Stream<Path> files = Files.walk(d)) {
                    for (Path f : files.filter(Files::isRegularFile).toList()) {
                        String name = f.getFileName().toString(), rel = ADDONS.relativize(f).toString().replace('\\', '/');
                        if (name.equals("addon.json")) { Matcher m = ID.matcher(Files.readString(f)); if (m.find()) ids.add(m.group(1)); }
                        else if (name.endsWith(".java") && rel.contains("/server/") && !rel.contains("/test/")) { Matcher m = PACKAGE.matcher(Files.readString(f)); if (m.find()) packages.add(m.group(1)); }
                    }
                }
                out.put(d.getFileName().toString(), new Names(d.getFileName().toString(), ids, packages));
            }
        }
        return out;
    }

    /** Every place an add-on's code names a sibling add-on. */
    public static List<String> problems() throws IOException {
        Map<String, Names> all = all();
        List<String> out = new ArrayList<>();
        for (Names own : all.values()) {
            List<Names> siblings = all.values().stream().filter(n -> n != own).toList();
            Path dir = ADDONS.resolve(own.folder());
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path f : files.filter(Files::isRegularFile).sorted().toList()) {
                    Path rel = dir.relativize(f);
                    boolean skipped = false;
                    for (Path part : rel) skipped |= SKIPPED.contains(part.toString());
                    if (skipped || !CODE_FILE.matcher(f.getFileName().toString()).matches()) continue;
                    out.addAll(naming("user-additional-features/" + own.folder() + "/" + rel.toString().replace('\\', '/'), Files.readString(f, java.nio.charset.StandardCharsets.ISO_8859_1), siblings));
                }
            }
        }
        return out;
    }
}
