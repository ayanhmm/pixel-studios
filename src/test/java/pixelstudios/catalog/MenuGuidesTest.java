package pixelstudios.catalog;

import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.web.addons.Support;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "a unit test checks that every heading named in the data exists in the guide, with and
 * without the add-on that owns it"): the Guides menu's list (configs/lists/menu-guides.json and the add-ons') is whole, each page
 * has its address in pages/guides.js, and each heading it names is a "## " heading of the guide it shows: the studio's alone, and
 * with each add-on's own chapters in place of the studio's. Then the shared menu reader (core/menus.js) in node.
 */
public final class MenuGuidesTest {
    private MenuGuidesTest() {}

    @SuppressWarnings("unchecked")
    private static Map<String, Object> read(Path p) { return (Map<String, Object>) Json.parse(Text.read(p)); }

    private static List<Path> under(Path dir, String glob, int depth) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.walk(dir, depth)) {
            return s.filter(p -> p.getFileSystem().getPathMatcher("glob:" + glob).matches(p.getFileName())).sorted().toList();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** The "## " headings of the guide: docs/guide/*.md, with the given add-on folders' guide/ chapters in place of the studio's. */
    static Set<String> headings(Path root, List<Path> addOns) {
        Set<String> out = new LinkedHashSet<>();
        for (Path ch : under(root.resolve("docs/guide"), "*.md", 1)) {
            if (ch.getFileName().toString().equals("README.md")) continue;
            Path use = ch;
            for (Path a : addOns) if (Files.isRegularFile(a.resolve("guide").resolve(ch.getFileName()))) use = a.resolve("guide").resolve(ch.getFileName());
            for (String l : Text.read(use).split("\n")) if (l.startsWith("## ")) out.add(l.substring(3));
        }
        return out;
    }

    private static boolean has(Set<String> heads, String name) { return heads.stream().anyMatch(h -> h.startsWith(name)); }

    public static void run() {
        Path root = TestEnvironment.ROOT;
        String js = Text.read(root.resolve("static/js/pages/guides.js"));
        List<Path> addOnsWithGuides = new ArrayList<>();
        for (Path g : under(root.resolve("user-additional-features"), "guide", 4)) if (Files.isDirectory(g)) addOnsWithGuides.add(g.getParent());
        Set<String> alone = headings(root, List.of());
        Map<String, Set<String>> withEach = new LinkedHashMap<>();
        for (Path a : addOnsWithGuides) withEach.put(a.getFileName().toString(), headings(root, List.of(a)));

        Map<String, Path> files = new LinkedHashMap<>();
        files.put("studio", root.resolve("src/main/resources/configs/lists/menu-guides.json"));
        for (Path p : under(root.resolve("user-additional-features"), "menu-guides.json", 7)) files.put(p.toString(), p);
        Set<String> ids = new LinkedHashSet<>();
        for (Map.Entry<String, Path> f : files.entrySet()) {
            boolean studio = f.getKey().equals("studio");
            Path home = studio ? null : f.getValue().getParent().getParent().getParent().getParent();   // <add-on>/resources/configs/lists/
            String code = studio ? js : js + listing(home);
            for (Map<String, Object> pg : Util.maps(read(f.getValue()).get("pages"))) {
                String id = Util.str(pg, Keys.ID), at = f.getKey() + ": guide page " + id + " ";
                check(!id.isBlank() && !Util.str(pg, Keys.NAME).isBlank() && !Util.str(pg, "about").isBlank(), at + "needs an id, a name and an about");
                check(ids.add(id), at + "is there twice");
                check(Util.str(pg, "guide").matches("[a-z0-9-]+"), at + "names its guide by a simple name");
                check(code.contains(id + ": \"help") || code.contains("GUIDE_AT." + id + " = "), at + "has no address in the page's code (GUIDE_AT)");
                if (!studio) check(!Util.str(pg, "after").isBlank(), at + "needs \"after\": an add-on's page says where it goes");
                for (Object h : Util.list(pg.get("headings"))) {
                    String name = String.valueOf(h);
                    if (!Util.str(pg, "guide").equals("human")) continue;
                    if (studio) {
                        check(has(alone, name), at + "names the heading \"" + name + "\", which docs/guide/ hasn't got (without add-ons)");
                        withEach.forEach((a, heads) -> check(has(heads, name), at + "names the heading \"" + name + "\", which the guide with the add-on " + a + " hasn't got"));
                    } else check(has(headings(root, List.of(home)), name), at + "names the heading \"" + name + "\", which the guide with its add-on hasn't got");
                }
            }
        }
        check(ids.contains("human") && ids.size() >= 9, "the guides' list wasn't read", ids);

        // the shared reader that arranges any menu (core/menus.js), in node
        Support.nodeTest(root.resolve("src/test/frontend/menus.mjs"), 60, "the menus' shared reader (no node)");
    }

    private static String listing(Path addOn) {
        StringBuilder b = new StringBuilder();
        for (Path p : under(addOn.resolve("page"), "*.js", 3)) b.append(Text.read(p));
        return b.toString();
    }
}
