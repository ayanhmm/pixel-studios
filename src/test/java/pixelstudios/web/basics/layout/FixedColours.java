package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Colours written as a value instead of a variable (2026-12-30, owner's spec, section 8: "a fixed-colour check in the layout
 * checks"). Step 8 moved the colours a colour theme must change into variables and left the rest on purpose (shadows,
 * the stage and preview art, success, warning and error, pictures); this counts what is left in each folder, so a new part
 * that writes a colour by hand instead of using a variable fails, while the ones left on purpose stay. Comments don't count.
 */
public final class FixedColours {
    private FixedColours() {}

    /** A hex colour (#abc, #aabbcc, #aabbccdd) or the start of an rgb()/rgba(). */
    static final Pattern COLOUR = Pattern.compile("(?<![\\w&])#[0-9a-fA-F]{3}(?:[0-9a-fA-F]{3}(?:[0-9a-fA-F]{2})?)?(?![\\w-])|\\brgba?\\(");
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    /**
     * The most each folder may have, as counted on 2026-12-30 after step 8 and the Colours section (settings/ holds the
     * ready themes, scene-render/ draws videos and never follows a theme). Lower a number when you take colours out.
     */
    public static final Map<String, Integer> MOST = new TreeMap<>(Map.ofEntries(
            Map.entry("static/js/builds", 3), Map.entry("static/js/connections", 1), Map.entry("static/js/dialogs", 1),
            Map.entry("static/js/editors", 34), Map.entry("static/js/instructions", 23), Map.entry("static/js/pages", 6),
            Map.entry("static/js/scene-render", 41), Map.entry("static/js/settings", 87), Map.entry("static/js/ui", 95),
            Map.entry("static/styles/building", 1), Map.entry("static/styles/catalog", 55), Map.entry("static/styles/guides", 1),
            Map.entry("static/styles/pages", 3), Map.entry("static/styles/popups", 2), Map.entry("static/styles/projects", 2),
            Map.entry("static/styles/reviews", 2), Map.entry("static/styles/shell", 148), Map.entry("static/styles/templates", 1),
            Map.entry("static/styles/video-editor", 13), Map.entry("static/styles/watermarks", 28), Map.entry("static/styles/writing", 5),
            Map.entry("addons: agent autopilot", 5), Map.entry("addons: cover maker", 8), Map.entry("addons: drawing desk", 5),
            Map.entry("addons: film editor", 18)));

    /** How many fixed colours a file's text has, comments left out. */
    public static int count(String text) { return (int) COLOUR.matcher(COMMENT.matcher(text).replaceAll("")).results().count(); }

    /** Each folder's count now: the studio's page scripts and styles by their folder, each add-on's style sheets by its name. */
    public static Map<String, Integer> now() throws IOException {
        Map<String, Integer> out = new TreeMap<>();
        Path root = TestEnvironment.ROOT;
        for (String top : List.of("static/js", "static/styles"))
            try (Stream<Path> s = Files.walk(root.resolve(top))) {
                for (Path p : s.filter(x -> x.toString().endsWith(".css") || x.toString().endsWith(".js")).toList()) {
                    Path rel = root.resolve(top).relativize(p);
                    String key = top + "/" + (rel.getNameCount() > 1 ? rel.getName(0) : "");
                    add(out, key, p);
                }
            }
        Path addons = root.resolve("user-additional-features");
        try (Stream<Path> s = Files.walk(addons)) {
            for (Path p : s.filter(x -> x.toString().endsWith(".css")).toList()) {
                Path rel = addons.relativize(p);
                String path = rel.toString().replace('\\', '/');
                if (path.contains("/test/") || path.contains("/catalog/") || path.contains("node_modules")) continue;
                add(out, "addons: " + rel.getName(0), p);
            }
        }
        return out;
    }

    private static void add(Map<String, Integer> out, String key, Path p) throws IOException {
        int n = count(Files.readString(p, StandardCharsets.UTF_8));
        if (n > 0) out.merge(key, n, Integer::sum);
    }
}
