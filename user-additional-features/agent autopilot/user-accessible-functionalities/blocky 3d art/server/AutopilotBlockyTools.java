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
            "what", "string", "props, world, characters or all (default all)", false, "group", "string", "Only the props of one group: Nature, Buildings, Furniture, Outdoors or Fun", false)),
        new AutopilotTools.Tool("make_blocky_prop", "blocky", "Make a blocky prop (a 3D thing built of blocks) from one of the recipes list_blocky_options gives and save it to Catalog → Images. values are that recipe's sliders and choices (left out = its defaults; a number must lie within its limits, a choice must be one of its options). Then wait_for_page_jobs for its picture id, and look_at_3d_object from several sides. Its tags must include 3d (and start with thing).",
            AutopilotTools.schema("name", "string", "Its name (≤ 40)", true, "recipe", "string", "A recipe id from list_blocky_options", true, "values", "object", "The recipe's slider and choice values, by key", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: thing first, then what it is, and 3d", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_blocky_world", "blocky", "Make a blocky world (a land of blocks, drawn from one camera angle) and save it as a picture in Catalog → Images, to use as a background. world: {biome, water, centre (the main building), time, weather, view (camera), shape (vertical 9:16, wide 16:9 or square), size (32, 40 or 56), seed (a whole number: the same recipe and seed give the same land), trees 0-1, hills 0-1, path true|false, clouds true|false, scatter {kind: 0-3 (none, a few, some, lots)}}; every word as list_blocky_options gives it, anything left out takes its default. The saved picture also keeps the world's recipe, so it opens as a real 3D place in the studio (🧊 Walk around it: walk, stand characters in it, save views). flight (optional) also records a camera flight through the land as a video for a scene's background (Catalog → Videos): {move (as list_blocky_options lists), seconds 3-20}; it takes about as long as the flight. Then wait_for_page_jobs for its picture id (and video id) and look at it. Its tags must start with place.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "world", "object", "The world's choices", true, "flight", "object", "A camera flight to record too: {move, seconds}", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: place first, then what it is", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_blocky_character", "blocky", "Make a blocky character (a person, a four-legged animal or a stalker, a 3D model the 3D player moves and makes talk and blink) and save it to Catalog → Images. kind and look as list_blocky_options gives them; colors change the look's colours (key → #rrggbb, only the keys listed for that kind). pictures puts your own pictures from Catalog → Images (their ids) on the clothes or body: [{image, spot (a place listed for that kind, e.g. body.front is a person's chest), size (10-200 % of the place, default 70), x, y (-60..60 % from the middle), stretch, flip, raised (a person's picture over the clothes, default true)}], up to the listed maximum; look at the pictures first and use only ones the owner made or may use. Then wait_for_page_jobs for its picture id, and look_at_3d_object from front and back. Its tags must include 3d character.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "kind", "string", "person, animal or stalker", true, "look", "string", "A look id for that kind (default the first)", false, "colors", "object", "Colour changes, key → #rrggbb", false,
                "hairStyle", "string", "A person's hair: short, long or none", false, "slim", "boolean", "A person's slim arms", false, "pictures", "array", "Pictures of your own on the body", false,
                "description", "string", "Who it is and what it wears, 20–2,000 characters", true, "tags", "array", "2–12 tags: include 3d character", true, "aliases", "array", "Other names", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String n = Util.cut(Util.str(a, Keys.NAME), 60);
        return switch (name) {
            case "list_blocky_options" -> "Read what the blocky makers can make";
            case "make_blocky_prop" -> "Asked to make the blocky prop " + n;
            case "make_blocky_world" -> "Asked to make the blocky world " + n;
            case "make_blocky_character" -> "Asked to make the blocky character " + n;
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
        } else if (name.equals("make_blocky_character")) {
            String bad = characterProblem(Util.map(cat.get("characters")), a);
            if (bad != null) return AutopilotTools.Out.err(bad);
            Map<String, Object> c = new java.util.LinkedHashMap<>();
            c.put("type", Util.str(a, "kind")); for (String k : List.of("look", "colors", "hairStyle", "slim", "pictures")) if (a.get(k) != null) c.put(k, a.get(k));
            spec = Util.clean(c);
        } else {
            String bad = worldProblem(Util.map(cat.get("world")), Util.map(a.get("world")));
            if (bad == null && a.get("flight") != null) bad = flightProblem(Util.map(cat.get("flights")), Util.map(a.get("flight")));
            if (bad != null) return AutopilotTools.Out.err(bad);
            Map<String, Object> w = new java.util.LinkedHashMap<>(Util.map(a.get("world")));
            if (a.get("flight") != null) w.put("flight", Util.map(a.get("flight")));
            spec = w;
        }
        List<Object> aliases = new ArrayList<>(Util.list(a.get(Keys.ALIASES)));
        String kind = name.equals("make_blocky_prop") ? "blockyprop" : name.equals("make_blocky_character") ? "blockychar" : "blockyworld";
        return new AutopilotTools.Out((name.equals("make_blocky_prop") ? "The blocky prop" : name.equals("make_blocky_character") ? "The blocky character" : "The blocky world") + " waits for an Auto-pilot page to draw it (the studio opens a hidden one itself when none is open); call wait_for_page_jobs to get its id.", false, null,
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
        if (w.containsKey("models")) {
            if (!(w.get("models") instanceof List<?> ms) || ms.size() > 8) return "models is a list of up to 8 things: [{image, x, z, scale, turn, walk}].";
            for (Object o : ms) {
                if (!(o instanceof Map<?, ?> m) || !(m.get("image") instanceof String s) || s.isBlank()) return "each of models needs image: the name (or id) of a 3D model in Catalog → Images.";
                for (String k : List.of("x", "z", "scale")) if (m.containsKey(k) && !(m.get(k) instanceof Number)) return "models: " + k + " is a number.";
                if (m.containsKey("turn") && !(m.get("turn") instanceof Number t && t.intValue() >= 0 && t.intValue() <= 3)) return "models: turn is 0 (faces the camera), 1 (its right), 2 (away) or 3 (its left).";
                if (m.containsKey("walk") && !(m.get("walk") instanceof Boolean)) return "models: walk is true or false.";
                for (Object k : m.keySet()) if (!List.of("image", "x", "z", "scale", "turn", "walk").contains(String.valueOf(k))) return "a model has no “" + k + "”.";
            }
        }
        Object nameKey = w.get("name"); if (nameKey != null) return "Leave name out of world: the tool's name is used.";
        for (String k : w.keySet()) if (!List.of("biome", "water", "centre", "time", "weather", "view", "shape", "size", "seed", "trees", "hills", "path", "clouds", "scatter", "models").contains(k)) return "world has no “" + k + "”.";
        return null;
    }

    /** Null when a flight is {move: one of the catalog's, seconds: 3 to 20}. */
    static String flightProblem(Map<String, Object> flights, Map<String, Object> f) {
        if (!flights.containsKey(Util.str(f, "move"))) return "flight.move is one of " + flights.keySet() + ".";
        if (f.get("seconds") != null && !(f.get("seconds") instanceof Number n && n.doubleValue() >= 3 && n.doubleValue() <= 20)) return "flight.seconds is a number from 3 to 20.";
        for (String k : f.keySet()) if (!List.of("move", "seconds").contains(k)) return "flight has no “" + k + "”.";
        return null;
    }

    /** Null when a blocky character's kind, look, colours, hair and pictures are ones list_blocky_options gives. */
    static String characterProblem(Map<String, Object> chars, Map<String, Object> a) {
        Map<String, Object> types = Util.map(chars.get("types")), t = Util.map(types.get(Util.str(a, "kind")));
        if (t.isEmpty()) return "kind is one of " + types.keySet() + ".";
        String look = Util.str(a, "look");
        if (!look.isBlank() && Util.maps(t.get("looks")).stream().noneMatch(l -> Util.str(l, Keys.ID).equals(look))) return "look for a " + Util.str(a, "kind") + " is one of " + Util.maps(t.get("looks")).stream().map(l -> Util.str(l, Keys.ID)).toList() + ".";
        List<String> keys = Util.maps(t.get("colours")).stream().map(c -> Util.str(c, "key")).toList();
        for (Map.Entry<String, Object> e : Util.map(a.get("colors")).entrySet()) {
            if (!keys.contains(e.getKey())) return "colors has no “" + e.getKey() + "” for a " + Util.str(a, "kind") + ". Keys: " + keys + ".";
            if (!String.valueOf(e.getValue()).matches("#[0-9a-fA-F]{6}")) return "colors." + e.getKey() + " is a colour like #c68e68.";
        }
        if (a.get("hairStyle") != null && !Util.list(chars.get("hairStyles")).contains(a.get("hairStyle"))) return "hairStyle is one of " + Util.list(chars.get("hairStyles")) + ".";
        List<Object> pics = Util.list(a.get("pictures"));
        int max = (int) Util.num(chars, "pictureMax");
        if (pics.size() > max) return "At most " + max + " pictures on one character.";
        List<String> spots = Util.maps(t.get("spots")).stream().map(s -> Util.str(s, Keys.ID)).toList();
        for (Object o : pics) {
            Map<String, Object> p = Util.map(o);
            if (Util.str(p, "image").isBlank()) return "Each picture needs image (a picture's id from Catalog → Images).";
            if (p.get("spot") != null && !spots.contains(Util.str(p, "spot"))) return "pictures[].spot for a " + Util.str(a, "kind") + " is one of " + spots + ".";
            for (String k : List.of("size", "x", "y")) if (p.get(k) != null && !(p.get(k) instanceof Number)) return "pictures[]." + k + " is a number.";
            for (String k : p.keySet()) if (!List.of("image", "spot", "size", "x", "y", "stretch", "flip", "raised").contains(k)) return "pictures[] has no “" + k + "”.";
        }
        return null;
    }

    private static String trim(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

    static String listing(Map<String, Object> cat, String what, String group) {
        StringBuilder t = new StringBuilder();
        boolean all = what.isBlank() || what.equals("all"), props = all || what.equals("props"), chars = all || what.equals("characters"), world = all || what.equals("world");
        if (props) {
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
        if (chars) {
            Map<String, Object> ch = Util.map(cat.get("characters"));
            t.append("\nBlocky characters (make_blocky_character: kind, look, colors, hairStyle, slim, pictures; the places are for pictures[].spot, up to ").append((long) Util.num(ch, "pictureMax")).append(" pictures; a spot marked * can also take a picture on the outer layer, over the clothes):\n");
            for (Map.Entry<String, Object> e : Util.map(ch.get("types")).entrySet()) {
                Map<String, Object> ty = Util.map(e.getValue());
                t.append("- ").append(e.getKey()).append(" (").append(Util.str(ty, Keys.NAME)).append("): looks ").append(Util.maps(ty.get("looks")).stream().map(l -> Util.str(l, Keys.ID) + " " + Util.str(l, Keys.NAME)).toList()).append("; colors keys ").append(Util.maps(ty.get("colours")).stream().map(c -> Util.str(c, "key")).toList())
                    .append("; places ").append(Util.maps(ty.get("spots")).stream().map(s -> Util.str(s, Keys.ID) + (Boolean.TRUE.equals(s.get("over")) ? "*" : "") + " (" + Util.str(s, "label") + ")").toList()).append('\n');
            }
            t.append("- hairStyle (a person): ").append(Util.list(ch.get("hairStyles"))).append("; slim: true|false.\n");
        }
        if (world) {
            t.append("\nBlocky world choices (make_blocky_world world: key → word):\n");
            Map<String, Object> w = Util.map(cat.get("world"));
            for (Map.Entry<String, Object> e : w.entrySet()) t.append("- ").append(e.getKey()).append(": ").append(e.getValue() instanceof Map<?, ?> m ? m.toString() : String.valueOf(e.getValue())).append('\n');
            t.append("- also: seed (whole number), trees 0-1, hills 0-1, path true|false, clouds true|false; scatter levels 0 none, 1 a few, 2 some, 3 lots.\n");
            t.append("- models: your own 3D things from Catalog → Images stand in the land: [{image: its name or id, x: blocks right of the building (-30..30), z: blocks toward the camera (-12..12), scale (0.1-8, 1 as made), turn 0-3 quarter turns (0 faces the camera), walk: true|false (walks to the building)}], up to 8.\n");
            t.append("- flight (make_blocky_world flight.move): ").append(Util.map(cat.get("flights")).toString()).append(", flight.seconds 3-20.\n");
        }
        return t.toString();
    }
}
