package pixelstudios.catalog;

import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-02, the owner: "a config entry without its code, or code without its entry, must fail a test"): the Filters,
 * Sort and Contents menus' list (configs/lists/page-menus.json, and each add-on's) is whole; each extra filter and each order has
 * its code in the page and each piece of code has its entry; every order a page names by id is in the list.
 */
public final class PageMenusTest {
    private PageMenusTest() {}

    @SuppressWarnings("unchecked")
    private static Map<String, Object> read(Path p) { return (Map<String, Object>) Json.parse(Text.read(p)); }

    /** The keys of a table in the page's code: const NAME = { key: {…}, … }; (one entry a line, two spaces in). */
    static Set<String> codeKeys(String js, String table) {
        int a = js.indexOf("const " + table + " = {");
        check(a >= 0, "no " + table + " in the page's code");
        int b = js.indexOf("\n};", a);
        Set<String> out = new LinkedHashSet<>();
        Matcher m = Pattern.compile("(?m)^  ([a-z0-9]+): \\{").matcher(js.substring(a, b));
        while (m.find()) out.add(m.group(1));
        return out;
    }

    public static void run() {
        Path root = TestEnvironment.ROOT;
        Map<String, Object> core = read(root.resolve("src/main/resources/configs/lists/page-menus.json"));
        // the studio's own list alone is whole, and so is it with the add-ons' (as the studio reads it)
        eq(PageMenus.problems(core), List.of());
        eq(PageMenus.problems(PageMenus.all()), List.of());
        check(Util.maps(core.get("filters")).size() >= 20 && Util.maps(core.get("sorts")).size() >= 10, "the page menus list wasn't read");

        // each add-on's own file is whole on its own (its parts may name the studio's card_parts), and names only its own pages
        try (Stream<Path> s = Files.walk(root.resolve("user-additional-features"), 5)) {
            s.filter(p -> p.endsWith(Path.of("resources", "configs", "lists", "page-menus.json"))).forEach(p -> {
                Map<String, Object> own = read(p);
                Map<String, Object> with = new java.util.LinkedHashMap<>(own);
                with.put("card_parts", core.get("card_parts"));
                eq(PageMenus.problems(with), List.of());
                Map<?, ?> pages = own.get("contents") instanceof Map<?, ?> m ? m : Map.of();
                for (Object k : pages.keySet()) check(!((Map<?, ?>) core.get("contents")).containsKey(k), p + " names the studio's page " + k);
            });
        } catch (IOException e) { throw new UncheckedIOException(e); }

        // a made-up list: each kind of mistake is named
        check(!PageMenus.problems(Util.obj("filters", List.of(Util.obj(Keys.ID, "x")))).isEmpty(), "a filter with no name");
        check(!PageMenus.problems(Util.obj("filters", List.of(Util.obj(Keys.ID, "x", Keys.NAME, "X")))).isEmpty(), "an extra filter with no choices");
        check(!PageMenus.problems(Util.obj("filters", List.of(Util.obj(Keys.ID, "x", Keys.NAME, "X", "choices", List.of(Util.obj(Keys.ID, "a", Keys.NAME, "A", "under", "ten")))))).isEmpty(), "a range that isn't a number");
        check(!PageMenus.problems(Util.obj("sorts", List.of(Util.obj(Keys.ID, "a", Keys.NAME, "A"), Util.obj(Keys.ID, "b", Keys.NAME, "B", "also", List.of("a"))))).isEmpty(), "an order's other id taken");
        check(!PageMenus.problems(Util.obj("contents", Util.obj("p", Util.obj(Keys.NAME, "P", "parts", List.of(Util.obj(Keys.ID, "nope")))))).isEmpty(), "a part with no name");

        // code ⇄ entries: the extra filters and the "more" orders (ui/menu-options.js), the "plain" orders (ui/filters-menu.js sortList)
        String opts = Text.read(root.resolve("static/js/ui/menu-options.js")), menu = Text.read(root.resolve("static/js/ui/filters-menu.js"));
        Set<String> extra = new LinkedHashSet<>(), fromPage = new LinkedHashSet<>(), more = new LinkedHashSet<>(), plain = new LinkedHashSet<>(), named = new LinkedHashSet<>();
        for (Map<String, Object> f : Util.maps(core.get("filters"))) (Util.truthy(f, "from_page") ? fromPage : extra).add(Util.str(f, Keys.ID));
        for (Map<String, Object> o : Util.maps(core.get("sorts"))) {
            named.add(Util.str(o, Keys.ID));
            if (o.get("also") instanceof List<?> l) l.forEach(x -> named.add(String.valueOf(x)));
            if (Util.truthy(o, "more")) more.add(Util.str(o, Keys.ID));
            if (Util.truthy(o, "plain") && !Util.str(o, Keys.ID).isEmpty()) plain.add(Util.str(o, Keys.ID));
        }
        eq(codeKeys(opts, "FX_CODE"), extra);
        eq(codeKeys(opts, "SX_CODE"), more);
        int by = menu.indexOf("const by = {");
        check(by > 0, "no comparators in sortList");
        String cmps = menu.substring(by, menu.indexOf("}[k]", by));
        for (String id : plain) check(cmps.contains(id + ": "), "the order " + id + " has no comparator in sortList");
        // the rows the Filters menu gathers from the page (fxRowId) are all in the list
        Matcher rows = Pattern.compile("\"(created|project|show|tags|accuracy|hidden|meaning)\"").matcher(opts.substring(opts.indexOf("function fxRowId")));
        while (rows.find()) check(fromPage.contains(rows.group(1)), "the filter row " + rows.group(1) + " isn't in the list");

        // every order a page names by id (sortName("…")) is in the list, in the studio and in the add-ons
        Pattern used = Pattern.compile("sortName\\(\"([a-z0-9]*)\"\\)");
        for (String dir : List.of("static/js", "user-additional-features")) {
            try (Stream<Path> s = Files.walk(root.resolve(dir))) {
                s.filter(p -> p.toString().endsWith(".js") && !p.toString().contains("/user-data/")).forEach(p -> {
                    Matcher m = used.matcher(Text.read(p));
                    while (m.find()) check(named.contains(m.group(1)), p + " names the order " + m.group(1) + ", which page-menus.json hasn't got");
                });
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }
}
