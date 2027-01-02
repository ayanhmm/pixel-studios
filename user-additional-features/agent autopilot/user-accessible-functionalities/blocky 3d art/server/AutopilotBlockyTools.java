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
        AutopilotTools.tool("list_blocky_options", "blocky", AutopilotTools.schema(
            "what", "string", false, "group", "string", false)),
        AutopilotTools.tool("make_blocky_prop", "blocky",
            AutopilotTools.schema("name", "string", true, "recipe", "string", true, "values", "object", false, "pictures", "objects", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)),
        AutopilotTools.tool("make_blocky_world", "blocky",
            AutopilotTools.schema("name", "string", true, "world", "object", true, "flight", "object", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)),
        AutopilotTools.tool("make_blocky_character", "blocky",
            AutopilotTools.schema("name", "string", true, "kind", "string", true, "look", "string", false, "face", "string", false, "hat", "string", false, "shirt", "string", false, "trousers", "string", false, "back", "string", false, "colors", "object", false,
                "hairStyle", "string", false, "slim", "boolean", false, "pictures", "objects", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)));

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
