package pixelstudios.addons.autopilot.blocky;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.autopilot.tools.PicturesOn;
import pixelstudios.addons.autopilot.tools.WorldChoices;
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

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("list_blocky_options", "blocky", "What the blocky makers can make: every character choice (what: characters; the kinds, looks, colours, and a toy's hair, faces, hats and clothes), every prop recipe (id, group, name, what it is, its sliders and choices with their limits, the values make_blocky_prop takes) and every world choice (land, water, main building, time of day, weather, camera, shape, size, what is scattered about). Read it before making anything; ids and words must be exactly as listed.", AutopilotTools.schema(
            "what", "string", "props, world, characters or all (default all)", false, "group", "string", "Only the props of one group: Nature, Buildings, Furniture, Outdoors or Fun", false)),
        new AutopilotTools.Tool("make_blocky_prop", "blocky", "Make a blocky prop (a 3D thing built of blocks) from one of the recipes list_blocky_options gives and save it to Catalog → Images. values are that recipe's sliders and choices (left out = its defaults; a number must lie within its limits, a choice must be one of its options). pictures puts text or your own pictures on it (a name on a crate, a sign on a shop). Then wait_for_page_jobs for its picture id, and look_at_3d_object from several sides. Its tags must include 3d (and start with thing).",
            AutopilotTools.schema("name", "string", "Its name (≤ 40)", true, "recipe", "string", "A recipe id from list_blocky_options", true, "values", "object", "The recipe's slider and choice values, by key", false, "pictures", "objects", PicturesOn.ON_IT, false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: thing first, then what it is, and 3d", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_blocky_world", "blocky", "Make a blocky world (a land of blocks, drawn from one camera angle) and save it as a picture in Catalog → Images, to use as a background. world: {biome, water, centre (the main building), time, weather, light (soft: sun and shadows, or flat), wind (none, gentle, strong: the leaves move in a flight or a 3D scene), waves (still, gentle, stormy), view (camera), shape (vertical 9:16, wide 16:9 or square), size (32, 40 or 56), seed (a whole number: the same recipe and seed give the same land), trees 0-1, hills 0-1, path true|false, clouds true|false, scatter {kind: 0-3 (none, a few, some, lots)}}; every word as list_blocky_options gives it, anything left out takes its default. The saved picture also keeps the world's recipe, so it opens as a real 3D place in the studio (🧊 Walk around it: walk, stand characters in it, save views). flight (optional) also records a camera flight through the land as a video for a scene's background (Catalog → Videos): {move (as list_blocky_options lists), seconds 3-20}; it takes about as long as the flight. Then wait_for_page_jobs for its picture id (and video id) and look at it. Its tags must start with place.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "world", "object", "The world's choices; pictures puts the owner's own pictures on its walls and ground", true, "flight", "object", "A camera flight to record too: {move, seconds}", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: place first, then what it is", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_blocky_character", "blocky", "Make a blocky character (in the pixel style: a person, a four-legged animal or a stalker; in the toy style: toy, a smooth, rounded toy-figure person with a drawn face, 3D hair, a hat and clothes; a 3D model the 3D player moves and makes talk and blink) and save it to Catalog → Images. kind and look as list_blocky_options gives them; colors change the look's colours (key → #rrggbb, only the keys listed for that kind). A toy also takes hairStyle, face, hat, shirt, trousers and back, each one of the words listed for it (left out = the look's own). pictures puts your own pictures from Catalog → Images (their ids) on the clothes or body: [{image (or words {text, font: plain|poster|round|classic|hand, colour, back?} for text), spot (a place listed for that kind, e.g. body.front is a person's chest), size (10-200 % of the place, default 70), x, y (-60..60 % from the middle), stretch, flip, raised (a person's picture over the clothes, default true)}], up to the listed maximum; look at the pictures first and use only ones the owner made or may use. Then wait_for_page_jobs for its picture id, and look_at_3d_object from front and back. Its tags must include 3d character.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "kind", "string", "person, animal, stalker or toy", true, "look", "string", "A look id for that kind (default the first)", false, "face", "string", "A toy's face", false, "hat", "string", "A toy's hat", false, "shirt", "string", "A toy's shirt", false, "trousers", "string", "A toy's trousers", false, "back", "string", "What a toy has on its back", false, "colors", "object", "Colour changes, key → #rrggbb", false,
                "hairStyle", "string", "A person's hair: short, long or none", false, "slim", "boolean", "A person's slim arms", false, "pictures", "objects", "Pictures of your own on the body", false,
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
            if (bad == null) bad = PicturesOn.onNew(a);
            if (bad != null) return AutopilotTools.Out.err(bad);
            spec = Util.clean(Util.obj(Keys.RECIPE, recipe, Keys.VALUES, a.get(Keys.VALUES), "pictures", a.get("pictures")));
        } else if (name.equals("make_blocky_character")) {
            String bad = characterProblem(Util.map(cat.get("characters")), a);
            if (bad != null) return AutopilotTools.Out.err(bad);
            Map<String, Object> c = new java.util.LinkedHashMap<>();
            c.put("type", Util.str(a, "kind")); for (String k : List.of("look", "colors", "hairStyle", "slim", "pictures", "face", "hat", "shirt", "trousers", "back")) if (a.get(k) != null) c.put(k, a.get(k));
            spec = Util.clean(c);
        } else {
            String bad = WorldChoices.problem(cat, a);
            if (bad != null) return AutopilotTools.Out.err(bad);
            spec = WorldChoices.spec(a);
        }
        return PageJobKind.ask(name.equals("make_blocky_prop") ? "blockyprop" : name.equals("make_blocky_character") ? "blockychar" : "blockyworld", nm, spec, a);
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
        Map<String, Object> choices = Util.map(t.get("choices"));   // (a toy's hair, face, hat and clothes)
        for (String k : List.of("hairStyle", "face", "hat", "shirt", "trousers", "back")) {
            if (a.get(k) == null || (choices.isEmpty() && k.equals("hairStyle"))) continue;
            if (!choices.containsKey(k)) return k + " is for a toy only.";
            List<String> words = Util.maps(choices.get(k)).stream().map(c -> Util.str(c, Keys.ID)).toList();
            if (!words.contains(Util.str(a, k))) return k + " for a " + Util.str(a, "kind") + " is one of " + words + ".";
        }
        if (choices.isEmpty() && a.get("hairStyle") != null && !Util.list(chars.get("hairStyles")).contains(a.get("hairStyle"))) return "hairStyle is one of " + Util.list(chars.get("hairStyles")) + ".";
        List<Object> pics = Util.list(a.get("pictures"));
        int max = (int) Util.num(chars, "pictureMax");
        if (pics.size() > max) return "At most " + max + " pictures on one character.";
        List<String> spots = Util.maps(t.get("spots")).stream().map(s -> Util.str(s, Keys.ID)).toList();
        for (Object o : pics) {
            Map<String, Object> p = Util.map(o);
            String bad = p.get("words") == null ? null : PicturesOn.wordsProblem(p.get("words"));
            if (bad != null) return bad;
            if (p.get("words") == null && Util.str(p, "image").isBlank()) return "Each picture needs image (a picture's id from Catalog → Images), or words.";
            if (p.get("spot") != null && !spots.contains(Util.str(p, "spot"))) return "pictures[].spot for a " + Util.str(a, "kind") + " is one of " + spots + ".";
            for (String k : List.of("size", "x", "y")) if (p.get(k) != null && !(p.get(k) instanceof Number)) return "pictures[]." + k + " is a number.";
            for (String k : p.keySet()) if (!List.of("image", "words", "spot", "size", "x", "y", "stretch", "flip", "raised").contains(k)) return "pictures[] has no “" + k + "”.";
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
                    .append("; places ").append(Util.maps(ty.get("spots")).stream().map(s -> Util.str(s, Keys.ID) + (Boolean.TRUE.equals(s.get("over")) ? "*" : "") + " (" + Util.str(s, "label") + ")").toList());
                for (Map.Entry<String, Object> c : Util.map(ty.get("choices")).entrySet()) t.append("; ").append(c.getKey()).append(' ').append(Util.maps(c.getValue()).stream().map(x -> Util.str(x, Keys.ID)).toList());
                t.append('\n');
            }
            t.append("- hairStyle (a person): ").append(Util.list(ch.get("hairStyles"))).append("; slim: true|false.\n");
        }
        if (world) {
            t.append("\nBlocky world choices (make_blocky_world world: key → word):\n").append(WorldChoices.listing(cat));
        }
        return t.toString();
    }
}
