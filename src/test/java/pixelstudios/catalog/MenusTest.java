package pixelstudios.catalog;

import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-02, the owner: "one list per menu … a config entry without its code, or code without its entry, must fail a
 * test"): the Catalog's and the Workshop's lists (configs/lists/menu-catalog.json, menu-workshop.json) are whole, each entry names a
 * section, group or page that is there, and the page's code by id matches the entries both ways.
 */
public final class MenusTest {
    private MenusTest() {}

    @SuppressWarnings("unchecked")
    private static Map<String, Object> list(String name) {
        return (Map<String, Object>) Json.parse(Text.read(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/menu-" + name + ".json")));
    }

    /** The ids of entries, checked for a name (when asked) and for being there once. */
    private static Set<String> ids(String at, Object entries, boolean named) {
        Set<String> out = new LinkedHashSet<>();
        for (Map<String, Object> e : Util.maps(entries)) {
            String id = Util.str(e, Keys.ID);
            check(id.matches("[a-z0-9_-]+"), at + ": an id \"" + id + "\" isn't a simple name");
            check(!named || !Util.str(e, Keys.NAME).isBlank(), at + ": \"" + id + "\" needs a name");
            check(out.add(id), at + ": \"" + id + "\" is there twice");
        }
        check(!out.isEmpty(), at + " is empty");
        return out;
    }

    /** The keys of a table in the page's code (const NAME = { … };), by the pattern of a key's line. */
    static Set<String> keys(String js, String table, String line) {
        int a = js.indexOf("const " + table + " = {");
        check(a >= 0, "no " + table + " in the page's code");
        Set<String> out = new LinkedHashSet<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(line).matcher(js.substring(a, js.indexOf("\n};", a)));
        while (m.find()) out.add(m.group(1));
        check(!out.isEmpty(), "no keys read from " + table);
        return out;
    }

    public static void run() {
        Path root = TestEnvironment.ROOT;
        // the Catalog
        Map<String, Object> cat = list("catalog");
        Set<String> secs = ids("menu-catalog sections", cat.get("sections"), true), pages = ids("menu-catalog pages", cat.get("pages"), false);
        Set<String> groups = ids("menu-catalog groups", cat.get("groups"), true), used = new LinkedHashSet<>();
        for (Map<String, Object> g : Util.maps(cat.get("groups"))) {
            String at = "menu-catalog group " + Util.str(g, Keys.ID);
            check(secs.contains(Util.str(g, "section")), at + " names a section that isn't there");
            check(!Util.str(g, "picture").isBlank() && !Util.str(g, "about").isBlank(), at + " needs a picture and an about");
            for (Object p : Util.list(g.get("pages"))) { check(pages.contains(String.valueOf(p)), at + " names a page \"" + p + "\" that isn't there"); used.add(String.valueOf(p)); }
        }
        eq(used, pages, "every Catalog page is in a group, and only once");
        for (Map<String, Object> p : Util.maps(cat.get("pages"))) {
            String at = "menu-catalog page " + Util.str(p, Keys.ID);
            boolean addOn = Util.truthy(p, "add_on_tab"), kind = Util.truthy(p, "block_kind");
            check(addOn || !Util.str(p, "picture").isBlank(), at + " needs a picture");
            check(addOn || kind || !Util.str(p, Keys.NAME).isBlank(), at + " needs a name (or is a block kind or an add-on's tab)");
        }
        check(secs.contains("more"), "menu-catalog needs the section \"more\": an add-on's other tabs go there");
        String catJs = Text.read(root.resolve("static/js/ui/catalog-menu.js"));
        for (String k : keys(catJs, "CATALOG_GROUP_PAGES", "(?m)^  \"?([a-z0-9-]+)\"?: \\(")) check(groups.contains(k), "ui/catalog-menu.js has pages for a group \"" + k + "\" that menu-catalog.json hasn't got");

        // the Workshop
        Map<String, Object> ws = list("workshop");
        Set<String> wsSecs = ids("menu-workshop sections", ws.get("sections"), true), tools = ids("menu-workshop pages", ws.get("pages"), true);
        for (Map<String, Object> t : Util.maps(ws.get("pages"))) {
            String at = "menu-workshop tool " + Util.str(t, Keys.ID);
            check(wsSecs.contains(Util.str(t, "section")), at + " names a section that isn't there");
            check(!Util.str(t, "picture").isBlank() && !Util.str(t, "about").isBlank(), at + " needs a picture and an about");
        }
        Set<String> code = keys(Text.read(root.resolve("static/js/ui/workshop-menu.js")), "WS_TOOL_CODE", "(?m)^  \"([a-z0-9-]+)\": \\{");
        eq(code, tools, "each Workshop tool in menu-workshop.json has its code in ui/workshop-menu.js (WS_TOOL_CODE), and each piece of code its entry");
        check(List.copyOf(tools).indexOf("template-editor") >= 0, "the Template editor is a Workshop tool");
    }
}
