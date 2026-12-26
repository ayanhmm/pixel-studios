package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What the page's scripts call each other by (2026-12-26, owner: add-ons "share from core, not with each other"). Every script of the
 * page shares one set of names, so this finds two scripts giving one name to different things (the later one silently wins) and
 * an add-on calling a function that only another add-on has. A piece two add-ons need belongs in static/js.
 */
public final class PageNames {
    private PageNames() {}

    /** The owner of a script that belongs to the studio itself. */
    public static final String CORE = "the studio";
    private static final Pattern DEFINED = Pattern.compile("(?m)^(?:async )?(?:function\\*? ?|const |let |var |class )([A-Za-z_$][\\w$]*)");
    private static final Pattern NOT_CODE = Pattern.compile("/\\*.*?\\*/|(?<=\\s|^)//[^\\n]*", Pattern.DOTALL | Pattern.MULTILINE);
    private static final Pattern CALLED = Pattern.compile("(?<![\\w$.\\-])(?<![a-z]:)([A-Za-z_$][\\w$]*)(?=\\()(?!\\([^()]*\\)\\s*\\{|\\(\\d+(?:px|%))");   // (not a style's clamp(…), not a method being written)
    private static final Pattern PAGE_SCRIPT = Pattern.compile("<script src=\"/(js/[^\"]+)\"");
    private static final Pattern LISTED = Pattern.compile("\"scripts\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");

    /** scripts: path → its text; owners: path → the add-on directly in user-additional-features/ it is part of, or CORE. */
    public static List<String> problems(Map<String, String> scripts, Map<String, String> owners) {
        Map<String, String> home = new TreeMap<>();   // a name → the script that has it
        List<String> out = new ArrayList<>();
        scripts.forEach((path, text) -> {
            for (Matcher m = DEFINED.matcher(text); m.find();) {
                String before = home.putIfAbsent(m.group(1), path);
                if (before != null && !before.equals(path)) out.add(path + " and " + before + " both name something '" + m.group(1) + "'; the later one takes the other's place");
            }
        });
        scripts.forEach((path, text) -> {
            String own = owners.get(path);
            if (own.equals(CORE)) return;
            for (String name : CALLED.matcher(NOT_CODE.matcher(text).replaceAll(" ")).results().map(m -> m.group(1)).distinct().toList()) {
                String from = home.get(name);
                if (from == null || owners.get(from).equals(CORE) || owners.get(from).equals(own)) continue;
                if (Pattern.compile("\\b(const|let|function|var) " + Pattern.quote(name) + "\\b|[(,{] ?" + Pattern.quote(name) + " ?[,)}=]").matcher(text).find()) continue;   // its own, inside a function
                out.add(path + " calls " + name + "(), which only the add-on '" + owners.get(from) + "' has; a piece both need belongs in static/js");
            }
        });
        return out;
    }

    /** Every such place in the scripts the page really loads: static/index.html's, then those each addon.json lists. */
    public static List<String> problems() throws IOException {
        Path root = TestEnvironment.ROOT, addOns = root.resolve("user-additional-features");
        Map<String, String> scripts = new LinkedHashMap<>(), owners = new TreeMap<>();
        for (Matcher m = PAGE_SCRIPT.matcher(read(root.resolve("static/index.html"))); m.find();) {
            String path = "static/" + m.group(1);
            scripts.put(path, read(root.resolve(path)));
            owners.put(path, CORE);
        }
        List<Path> manifests;
        try (Stream<Path> files = Files.walk(addOns)) {
            manifests = files.filter(f -> f.getFileName().toString().equals("addon.json") && !f.toString().contains("user-data" + f.getFileSystem().getSeparator())).sorted().toList();
        }
        for (Path manifest : manifests) {
            Matcher listed = LISTED.matcher(read(manifest));
            if (!listed.find()) continue;
            String owner = addOns.relativize(manifest).getName(0).toString();
            for (Matcher m = QUOTED.matcher(listed.group(1)); m.find();) {
                Path file = manifest.resolveSibling(m.group(1));
                String path = root.relativize(file).toString().replace('\\', '/');
                scripts.put(path, read(file));
                owners.put(path, owner);
            }
        }
        return problems(scripts, owners);
    }

    private static String read(Path file) throws IOException { return Files.readString(file, StandardCharsets.UTF_8); }
}
