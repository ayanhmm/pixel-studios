package pixelstudios.addons.autopilot.blocky;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.AddOns;
import pixelstudios.config.AddOnFolders;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: Blocky 3D art (2026-12-25, the owner: the new blocky makers must work with Auto-pilot and MCP). One of Auto-pilot's groups of
 * tools, in a folder of its own under user-accessible-functionalities/. What can be made is the Blocky world maker add-on's own catalog
 * (catalog/blocky-catalog.json, checked against its recipes by a page check). Making a prop or a world is a page job: the page draws it.
 */
public final class AutopilotBlockyTools implements AddOns.Server, AutopilotTools.Part {
    static final String CATALOG = "3d player/user-accessible-features/blocky world/catalog/blocky-catalog.json";
    static final List<String> WORLD_CHOICES = List.of("biome", "water", "centre", "time", "weather", "view", "shape");

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("list_blocky_options", "blocky", "What the Blocky prop maker and world maker can make: every prop recipe (id, group, name, what it is, its sliders and choices with their limits, the values make_blocky_prop takes) and every world choice (land, water, main building, time of day, weather, camera, shape, size, what is scattered about). Read it before making anything; ids and words must be exactly as listed.", AutopilotTools.schema(
            "what", "string", "props, world or all (default all)", false, "group", "string", "Only the props of one group: Nature, Buildings, Furniture, Outdoors or Fun", false)),
        new AutopilotTools.Tool("make_blocky_prop", "blocky", "Make a blocky prop (a 3D thing built of blocks) from one of the recipes list_blocky_options gives and save it to Catalog → Images. values are that recipe's sliders and choices (left out = its defaults; a number must lie within its limits, a choice must be one of its options). Then wait_for_page_jobs for its picture id, and look_at_3d_object from several sides. Its tags must include 3d (and start with thing).",
            AutopilotTools.schema("name", "string", "Its name (≤ 40)", true, "recipe", "string", "A recipe id from list_blocky_options", true, "values", "object", "The recipe's slider and choice values, by key", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: thing first, then what it is, and 3d", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_blocky_world", "blocky", "Make a blocky world (a land of blocks, drawn from one camera angle) and save it as a picture in Catalog → Images, to use as a background. world: {biome, water, centre (the main building), time, weather, view (camera), shape (vertical 9:16, wide 16:9 or square), size (32, 40 or 56), seed (a whole number: the same recipe and seed give the same land), trees 0-1, hills 0-1, path true|false, clouds true|false, scatter {kind: 0-3 (none, a few, some, lots)}}; every word as list_blocky_options gives it, anything left out takes its default. Then wait_for_page_jobs for its picture id and look at it. Its tags must start with place.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "world", "object", "The world's choices", true,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: place first, then what it is", true, "aliases", "array", "Other names", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String n = Util.cut(Util.str(a, Keys.NAME), 60);
        return switch (name) {
            case "list_blocky_options" -> "Read what the blocky makers can make";
            case "make_blocky_prop" -> "Asked to make the blocky prop " + n;
            case "make_blocky_world" -> "Asked to make the blocky world " + n;
            default -> null;
        };
    }

    /** The catalog, or null when the Blocky world maker add-on isn't here. */
    static Map<String, Object> catalog() throws IOException {
        Path p = AddOnFolders.dir().resolve(CATALOG);
        return Files.isRegularFile(p) ? Util.map(Json.parse(Files.readString(p))) : null;
    }

    private static final String MISSING = "The Blocky world maker add-on isn't installed. Contact the app administrator to get it.";

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        Map<String, Object> cat = catalog();
        if (cat == null) return AutopilotTools.Out.err(MISSING);
        if (name.equals("list_blocky_options")) return AutopilotTools.Out.ok(AutopilotTools.part(listing(cat, Util.str(a, "what"), Util.str(a, "group")), a));
        String nm = Util.str(a, Keys.NAME).strip();
        int max = name.equals("make_blocky_prop") ? 40 : 80;
        if (nm.isEmpty() || nm.length() > max) return AutopilotTools.Out.err("Give it a name of at most " + max + " characters.");
        String lacking = AutopilotRouteTools.detailsProblem(name, a);
        if (lacking != null) return AutopilotTools.Out.err(lacking);
        Map<String, Object> spec;
        if (name.equals("make_blocky_prop")) {
            String recipe = Util.str(a, Keys.RECIPE);
            Map<String, Object> r = Util.maps(cat.get("props")).stream().filter(x -> Util.str(x, Keys.ID).equals(recipe)).findFirst().orElse(null);
            if (r == null) return AutopilotTools.Out.err("No blocky recipe " + recipe + ". list_blocky_options shows them.");
            String bad = valuesProblem(r, Util.map(a.get(Keys.VALUES)));
            if (bad != null) return AutopilotTools.Out.err(bad);
            spec = Util.clean(Util.obj(Keys.RECIPE, recipe, Keys.VALUES, a.get(Keys.VALUES)));
        } else {
            String bad = worldProblem(Util.map(cat.get("world")), Util.map(a.get("world")));
            if (bad != null) return AutopilotTools.Out.err(bad);
            spec = Util.map(a.get("world"));
        }
        List<Object> aliases = new ArrayList<>(Util.list(a.get(Keys.ALIASES)));
        String kind = name.equals("make_blocky_prop") ? "blockyprop" : "blockyworld";
        return new AutopilotTools.Out((name.equals("make_blocky_prop") ? "The blocky prop" : "The blocky world") + " waits for an Auto-pilot page to draw it (the studio opens a hidden one itself when none is open); call wait_for_page_jobs to get its id.", false, null,
                Util.clean(Util.obj(Keys.KIND, kind, Keys.TITLE, nm, Keys.SPEC, spec, Keys.DESCRIPTION, Util.str(a, Keys.DESCRIPTION).strip(), Keys.TAGS, a.get(Keys.TAGS), Keys.ALIASES, aliases.isEmpty() ? null : aliases)));
    }

    /** Null when every value of a prop recipe is one of its sliders' or choices'. */
    static String valuesProblem(Map<String, Object> recipe, Map<String, Object> values) {
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Map<String, Object> p = Util.maps(recipe.get(Keys.PARAMS)).stream().filter(x -> Util.str(x, "key").equals(e.getKey())).findFirst().orElse(null);
            if (p == null) return "“" + e.getKey() + "” isn't a value of " + Util.str(recipe, Keys.ID) + ". Its values: " + Util.maps(recipe.get(Keys.PARAMS)).stream().map(x -> Util.str(x, "key")).toList() + ".";
            if (Util.str(p, "type").equals("number")) {
                if (!(e.getValue() instanceof Number n) || n.doubleValue() < Util.num(p, "min") || n.doubleValue() > Util.num(p, "max"))
                    return e.getKey() + " is a number from " + trim(Util.num(p, "min")) + " to " + trim(Util.num(p, "max")) + ".";
            } else if (!Util.list(p.get("options")).contains(e.getValue())) return e.getKey() + " is one of " + Util.list(p.get("options")) + ".";
        }
        return null;
    }

    /** Null when every choice of a world is one list_blocky_options gives. */
    static String worldProblem(Map<String, Object> world, Map<String, Object> w) {
        if (w.isEmpty()) return "Send world (an object), e.g. {biome: \"forest\", centre: \"village\"}.";
        for (String k : WORLD_CHOICES) if (w.containsKey(k) && !Util.map(world.get(k)).containsKey(String.valueOf(w.get(k))))
            return k + " is one of " + Util.map(world.get(k)).keySet() + ".";
        if (w.containsKey("size") && !Util.map(world.get("size")).containsKey(String.valueOf(w.get("size")).replaceAll("\\.0$", ""))) return "size is one of " + Util.map(world.get("size")).keySet() + ".";
        for (String k : List.of("trees", "hills")) if (w.containsKey(k) && !(w.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return k + " is a number from 0 to 1.";
        for (String k : List.of("path", "clouds")) if (w.containsKey(k) && !(w.get(k) instanceof Boolean)) return k + " is true or false.";
        if (w.containsKey("seed") && !(w.get("seed") instanceof Number)) return "seed is a whole number.";
        if (w.containsKey("scatter")) for (Map.Entry<String, Object> e : Util.map(w.get("scatter")).entrySet()) {
            if (!Util.map(world.get("scatter")).containsKey(e.getKey())) return "scatter has no “" + e.getKey() + "”. Kinds: " + Util.map(world.get("scatter")).keySet() + ".";
            if (!(e.getValue() instanceof Number n) || n.intValue() < 0 || n.intValue() > 3) return "scatter levels are 0 (none) to 3 (lots).";
        }
        Object nameKey = w.get("name"); if (nameKey != null) return "Leave name out of world: the tool's name is used.";
        for (String k : w.keySet()) if (!List.of("biome", "water", "centre", "time", "weather", "view", "shape", "size", "seed", "trees", "hills", "path", "clouds", "scatter").contains(k)) return "world has no “" + k + "”.";
        return null;
    }

    private static String trim(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

    static String listing(Map<String, Object> cat, String what, String group) {
        StringBuilder t = new StringBuilder();
        if (!what.equals("world")) {
            t.append("Blocky prop recipes (make_blocky_prop: recipe id, values by key):\n");
            for (Map<String, Object> r : Util.maps(cat.get("props"))) {
                if (!group.isBlank() && !Util.str(r, "group").equalsIgnoreCase(group)) continue;
                t.append("- ").append(Util.str(r, Keys.ID)).append(" [").append(Util.str(r, "group")).append("] ").append(Util.str(r, Keys.NAME)).append(": ").append(Util.str(r, "what"));
                List<String> ps = new ArrayList<>();
                for (Map<String, Object> p : Util.maps(r.get(Keys.PARAMS)))
                    ps.add(Util.str(p, "key") + (Util.str(p, "type").equals("number") ? " " + trim(Util.num(p, "min")) + "-" + trim(Util.num(p, "max")) + " (" + trim(Util.num(p, "def")) + ")" : " " + Util.list(p.get("options")) + " (" + Util.str(p, "def") + ")"));
                if (!ps.isEmpty()) t.append(" | ").append(String.join("; ", ps));
                t.append('\n');
            }
        }
        if (!what.equals("props")) {
            t.append("\nBlocky world choices (make_blocky_world world: key → word):\n");
            Map<String, Object> w = Util.map(cat.get("world"));
            for (Map.Entry<String, Object> e : w.entrySet()) t.append("- ").append(e.getKey()).append(": ").append(e.getValue() instanceof Map<?, ?> m ? m.toString() : String.valueOf(e.getValue())).append('\n');
            t.append("- also: seed (whole number), trees 0-1, hills 0-1, path true|false, clouds true|false; scatter levels 0 none, 1 a few, 2 some, 3 lots.\n");
        }
        return t.toString();
    }
}
