package addontests.player3d.unit;

import pixelstudios.config.Lists;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * (2027-01-02) Unit tests: the 3D add-ons' lists (resources/configs/lists/3d-*.json): times of day, colour looks, materials,
 * lands, towns and ready scenes. Each entry has what the page needs; an entry whose code is in the page (a blocky land's trees,
 * a ready scene's plan) has its code, and each piece of code its entry; and the names are the ones Auto-pilot's catalog of the
 * 3D scene maker gives. That the page builds the same tables as before: the before/after comparison in the pull request.
 */
public final class Lists3dTest {
    private Lists3dTest() {}

    private static final Path HERE = Path.of("user-additional-features", "3d player");

    public static void run() {
        Map<String, Map<String, Object>> times = byId("3d-times-of-day", "times"), looks = byId("3d-colour-looks", "looks"), basic = byId("3d-basic-lands", "lands"),
                blocky = byId("3d-blocky-lands", "lands"), towns = byId("3d-towns", "towns"), ready = byId("3d-ready-scenes", "scenes");
        eq(List.copyOf(times.keySet()), List.of("dawn", "morning", "noon", "golden", "evening", "night"));
        for (Map<String, Object> t : times.values()) check(colour(t.get("top")) && colour(t.get("bottom")) && colour(t.get("fog")) && Util.list(t.get("tint")).size() == 3, t);
        for (Map<String, Object> l : looks.values()) check(Util.list(l.get("tint")).size() == 3 && l.get("colour") instanceof Number && l.get("glow") instanceof Number, l);
        for (Map<String, Object> m : byId("3d-materials", "simple").values()) check(colour(m.get("color")) && m.get("metal") instanceof Number && m.get("rough") instanceof Number, m);
        check(byId("3d-materials", "handmade").keySet().equals(java.util.Set.of("paper", "card", "felt")), "the studio's own three materials");
        check(byId("3d-measured-materials", "materials").size() > 50, "the measured materials");
        for (Map<String, Object> l : basic.values()) check(Util.list(l.get("ground")).size() == 2 && colour(l.get("rock")) && !Util.list(l.get("trees")).isEmpty(), l);

        // what stays in code, found by id: each land's trees, each ready scene's plan
        eq(idsIn(page("user-accessible-features/blocky world/page/world-gen.js"), "BW_TREES"), List.copyOf(blocky.keySet()));
        eq(idsIn(page("user-accessible-features/3d scenes/page/desk-ready.js"), "SC3_PLANS"), List.copyOf(ready.keySet()));
        // each town is built by a world maker that has its land
        for (Map<String, Object> t : towns.values()) {
            Map<String, Object> land = Util.map(t.get("land"));
            Map<String, Map<String, Object>> lands = "blocky-world".equals(land.get("kit")) ? blocky : "basic-world".equals(land.get("kit")) ? basic : Map.of();
            check(lands.containsKey(Util.str(land, "biome")) && land.get("seed") instanceof Number, t.get(Keys.ID) + ": its world maker and land");
        }

        // Auto-pilot's catalog of the 3D scene maker names the same towns, times, looks and ready scenes
        Map<String, Object> cat = Util.map(Json.parse(page("user-accessible-features/3d scenes/catalog/scene-catalog.json")));
        eq(Util.map(cat.get("towns")), names(towns));
        eq(Util.map(cat.get("time")), names(times));
        eq(Util.map(cat.get("colours")), names(looks));
        Map<String, Object> said = new LinkedHashMap<>();
        for (Map<String, Object> r : ready.values()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put(Keys.NAME, r.get(Keys.NAME)); one.put("says", r.get("what")); one.put("people", r.get("people"));
            if (Boolean.TRUE.equals(r.get("thing"))) one.put("thing", true);
            said.put(Util.str(r, Keys.ID), one);
        }
        eq(Json.write(cat.get("ready")), Json.write(said));
    }

    private static Map<String, Map<String, Object>> byId(String list, String field) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (Object o : Util.list(Lists.get(list).get(field))) {
            Map<String, Object> m = Util.map(o);
            String id = Util.str(m, Keys.ID);
            check(!id.isBlank() && !Util.str(m, Keys.NAME).isBlank() && out.put(id, m) == null, list + ": every entry has an id of its own and a name: " + m);
        }
        check(!out.isEmpty(), list + " (" + field + ") is there");
        return out;
    }

    private static Map<String, Object> names(Map<String, Map<String, Object>> by) {
        Map<String, Object> out = new LinkedHashMap<>();
        by.forEach((id, m) -> out.put(id, m.get(Keys.NAME)));
        return out;
    }

    private static boolean colour(Object o) { return o instanceof String s && s.matches("#[0-9a-f]{6}"); }

    /** The ids of a {@code const NAME = { id: …, }} block in a page file, in order. */
    private static List<String> idsIn(String js, String name) {
        int at = js.indexOf("const " + name + " = {");
        check(at >= 0, name + " is in the page");
        String block = js.substring(at, js.indexOf("\n};\n", at));
        List<String> out = new ArrayList<>();
        for (Matcher m = Pattern.compile("(?m)^  \"?([a-z0-9-]+)\"?: \\(").matcher(block); m.find(); ) out.add(m.group(1));
        return out;
    }

    private static String page(String file) {
        try { return Files.readString(HERE.resolve(file)); } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
