package pixelstudios.catalog;

import pixelstudios.config.Lists;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-02, the owner: "move each option's id, name, icon, order, the pages that have it, whether it shows at first, and its
 * simple ranges … to config files") The Filters, Sort and Contents menus above a list: {@code configs/lists/page-menus.json}
 * and the add-ons' files of the same name. Only the page uses the entries (ui/menu-options.js, ui/card-contents.js,
 * core/lists.js), and it finds what each one does by its id. The server checks the list at start and names what is wrong in the
 * log; the page leaves a wrong entry out. The unit tests fail on any of these ({@code PageMenusTest}).
 */
public final class PageMenus {
    private PageMenus() {}

    public static final String LIST = "page-menus";
    /** The fields of a choice's simple range: a number each. */
    public static final List<String> RANGE = List.of("at_least", "at_most", "under", "over");

    /** The list as the studio and its add-ons give it. */
    public static Map<String, Object> all() { return Lists.get(LIST); }

    /** Says at start what is wrong with the list, one line each (nothing when it is whole). */
    public static void logProblems() {
        for (String p : problems(all())) Log.warn("Page menus (configs/lists/page-menus.json): " + p + "; that entry is left out of the menus");
    }

    /** Everything wrong with a list as read, one line each. */
    public static List<String> problems(Map<String, Object> all) {
        List<String> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> f : Util.maps(all.get("filters"))) {
            String id = Util.str(f, Keys.ID), at = "filters: \"" + id + "\" ";
            whole(f, at, out);
            if (!ids.add(id)) out.add(at + "is there twice");
            if (Util.truthy(f, "from_page")) continue;
            List<Map<String, Object>> cs = Util.maps(f.get("choices"));
            if (cs.isEmpty() && !Util.truthy(f, "choices_from_items")) out.add(at + "needs its choices, or \"choices_from_items\": true");
            Set<String> seen = new HashSet<>();
            for (Map<String, Object> c : cs) {
                whole(c, at + "choice \"" + Util.str(c, Keys.ID) + "\" ", out);
                if (!seen.add(Util.str(c, Keys.ID))) out.add(at + "has the choice \"" + Util.str(c, Keys.ID) + "\" twice");
                for (String k : RANGE) if (c.containsKey(k) && !(c.get(k) instanceof Number)) out.add(at + "choice " + Util.str(c, Keys.ID) + ": " + k + " is a number");
            }
        }
        ids.clear();
        for (Map<String, Object> s : Util.maps(all.get("sorts"))) {
            String id = Util.str(s, Keys.ID), at = "sorts: \"" + id + "\" ";
            if (!(s.get(Keys.ID) instanceof String) || Util.str(s, Keys.NAME).isBlank()) out.add(at + "needs an id and a name");
            if (!ids.add(id)) out.add(at + "is there twice");
            for (Object a : s.get("also") instanceof List<?> l ? l : List.of()) if (!ids.add(String.valueOf(a))) out.add(at + "also names \"" + a + "\", which another order has");
        }
        Map<?, ?> parts = all.get("card_parts") instanceof Map<?, ?> m ? m : Map.of();
        for (Map<String, Object> p : Util.maps(all.get("every_card"))) whole(p, "every_card: \"" + Util.str(p, Keys.ID) + "\" ", out);
        Map<?, ?> pages = all.get("contents") instanceof Map<?, ?> m ? m : Map.of();
        for (Map.Entry<?, ?> e : pages.entrySet()) {
            String at = "contents: page \"" + e.getKey() + "\" ";
            Map<?, ?> pg = e.getValue() instanceof Map<?, ?> m ? m : Map.of();
            if (!(pg.get(Keys.NAME) instanceof String n) || n.isBlank()) out.add(at + "needs a name");
            Set<String> seen = new HashSet<>();
            List<Map<String, Object>> ps = Util.maps(pg.get("parts"));
            if (ps.isEmpty()) out.add(at + "needs its parts");
            for (Map<String, Object> p : ps) {
                String id = Util.str(p, Keys.ID);
                if (id.isBlank()) out.add(at + "has a part with no id");
                else if (Util.str(p, Keys.NAME).isBlank() && !(parts.get(id) instanceof Map<?, ?> c && c.get(Keys.NAME) instanceof String))
                    out.add(at + "part \"" + id + "\" needs a name (or an entry in card_parts)");
                if (!seen.add(id)) out.add(at + "has the part \"" + id + "\" twice");
            }
        }
        return out;
    }

    private static void whole(Map<String, Object> x, String at, List<String> out) {
        if (Util.str(x, Keys.ID).isBlank() || Util.str(x, Keys.NAME).isBlank()) out.add(at + "needs an id and a name");
    }
}
