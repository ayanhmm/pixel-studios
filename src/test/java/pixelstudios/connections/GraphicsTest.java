package pixelstudios.connections;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "graphics in static/graphics/… add a test that every named picture exists… a test fails on a
 * missing logo; a connection he added himself needs none"): every picture the page code, the guide, a config or the old addresses
 * name is in static/graphics/ or an add-on's logos/; every built-in connection names a logo that is there (the few with none yet
 * are listed here and truly have none); a logo name is short; the old folders are gone; each folder of graphics has its README.
 */
public final class GraphicsTest {
    private GraphicsTest() {}

    /** Built-in connections with no logo yet (2027-01-02): none was kept with the app, and a new one may only come from the company's own site. */
    static final Set<String> NO_LOGO_YET = Set.of("pixabay-music", "uppbeat", "leonardo-images", "leonardo", "crema-d", "motion-canvas", "revideo", "rendi");

    private static final Pattern ADDRESS = Pattern.compile("/graphics/((?:brand|app-icons|guide|template-samples|site-logos|company-logos)/[\\w.-]+\\.(?:svg|png|jpg|mp4))");
    private static final Pattern LOGO = Pattern.compile("\"logo\"\\s*:\\s*\"([^\"]*)\"");

    public static void run() throws IOException {
        Path root = TestEnvironment.ROOT, g = root.resolve("static/graphics"), adds = root.resolve("user-additional-features");
        List<String> missing = new ArrayList<>();
        // the addresses the page code, the server and the guide name
        for (Path f : files(root, List.of("static", "src/main/java", "docs/guide", "user-additional-features"), List.of(".js", ".html", ".css", ".java", ".md", ".json"))) {
            Matcher m = ADDRESS.matcher(Files.readString(f));
            while (m.find()) if (!Files.isRegularFile(g.resolve(m.group(1))) && !m.group(1).contains("-poster")) missing.add(root.relativize(f) + " names /graphics/" + m.group(1));
        }
        // a page's picture by name (the left menu, tabs, agents' avatars): app-icons/<name>.svg
        Matcher tabs = Pattern.compile("\"(/[a-z-]+)\"").matcher(Files.readString(root.resolve("static/js/ui/tab-symbols.js")));
        while (tabs.find()) if (!Files.isRegularFile(g.resolve("app-icons" + tabs.group(1) + ".svg"))) missing.add("tab-symbols.js names the page picture " + tabs.group(1));
        // every logo a config names, and every built-in connection's
        Set<String> logos = new LinkedHashSet<>();
        for (Path d : List.of(g.resolve("site-logos"), g.resolve("company-logos"))) logos.addAll(names(d));
        for (Path d : folders(adds, "logos")) logos.addAll(names(d));
        for (Path f : files(root, List.of("src/main/resources/configs", "user-additional-features"), List.of(".json"))) {
            String t = Files.readString(f), at = root.relativize(f).toString().replace('\\', '/');
            Matcher m = LOGO.matcher(t);
            boolean named = false;
            while (m.find()) {
                named = true;
                check(m.group(1).matches("[a-z0-9-]+"), at + ": a logo is a short name (small letters, numbers and dashes)", m.group(1));
                if (!logos.contains(m.group(1))) missing.add(at + " names the logo " + m.group(1));
            }
            if (at.contains("/configs/sites/")) {
                String id = Util.str(Util.map(Json.parse(t)), "id");
                if (NO_LOGO_YET.contains(id)) check(!named && !logos.contains(id), at + " has a logo now: take it off GraphicsTest.NO_LOGO_YET");
                else check(named, at + ": a built-in connection names its logo (\"logo\": the picture's name)");
            }
        }
        // the old addresses lead to pictures that are here
        Map<String, Object> old = Util.map(Json.parse(Files.readString(root.resolve("src/main/resources/configs/lists/old-addresses.json"))));
        for (Map.Entry<String, Object> e : Util.map(old.get("files")).entrySet())
            if (!Files.isRegularFile(root.resolve("static").resolve(String.valueOf(e.getValue()).substring(1)))) missing.add("old-addresses.json sends " + e.getKey() + " to nothing");
        for (Map.Entry<String, Object> e : Util.map(old.get("folders")).entrySet()) {
            check(!Files.exists(root.resolve("static").resolve(e.getKey().substring(1))), "static" + e.getKey() + " is back: its pictures are in " + e.getValue());
            check(Files.isDirectory(root.resolve("static").resolve(String.valueOf(e.getValue()).substring(1))), "old-addresses.json sends " + e.getKey() + " to a folder that isn't there");
        }
        check(!Files.exists(root.resolve("static/logo.svg")), "static/logo.svg is back: it is static/graphics/brand/logo.svg");
        try (Stream<Path> s = Files.list(g)) { for (Path d : s.filter(Files::isDirectory).toList()) check(Files.isRegularFile(d.resolve("README.md")), root.relativize(d) + " needs a README"); }
        check(missing.isEmpty(), "pictures that are named but not there:\n  " + String.join("\n  ", missing));
    }

    private static Set<String> names(Path dir) throws IOException {
        Set<String> out = new LinkedHashSet<>();
        try (Stream<Path> s = Files.list(dir)) { s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")).forEach(n -> out.add(n.substring(0, n.length() - 4))); }
        return out;
    }

    private static List<Path> folders(Path dir, String name) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) { return s.filter(p -> Files.isDirectory(p) && p.getFileName().toString().equals(name)).toList(); }
    }

    private static List<Path> files(Path root, List<String> under, List<String> endings) throws IOException {
        List<Path> out = new ArrayList<>();
        for (String u : under) try (Stream<Path> s = Files.walk(root.resolve(u))) {
            s.filter(p -> Files.isRegularFile(p) && endings.stream().anyMatch(p.toString()::endsWith) && !p.toString().contains("/vendor/") && !p.toString().contains("/user-data/")).forEach(out::add);
        }
        return out;
    }
}
