package pixelstudios.addons.autopilot.props3d;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.autopilot.tools.PicturesOn;
import pixelstudios.addons.autopilot.tools.WorldChoices;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.config.AddOnFolders;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: 3D props and movements (2026-12-10). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Recipes are the prop makers' routes; making a prop or a movement needs
 * three.js, so those are page jobs: an open Auto-pilot page does them, or the hidden one the studio opens (AutopilotPageRunner).
 */
public final class AutopilotProp3dTools implements AddOns.Server, AutopilotTools.Part {
    /** What the 3D words add-on offers: its own catalog, read as it is (like the 3D scenes' and worlds'). */
    static final String WORD_FONTS = "3d player/user-accessible-features/3d words/catalog/word-fonts.json";
    static final List<String> SHAPES = List.of("box", "cylinder", "cone", "ball", "ring");
    /** The movement maker's kinds: BoneDry's first, then the ones that write their own keys (2026-12-11). */
    static final List<String> MOVES = List.of("walk", "run", "jump", "dodge", "crouch", "sword", "hit", "idle",
            "raise", "wave", "point", "nod", "clap", "bow", "sit", "turn", "shrug", "reach", "pose");

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        AutopilotTools.tool("list_prop_recipes", "props3d", AutopilotTools.schema()),
        AutopilotTools.tool("put_pictures_on_3d", "props3d",
            AutopilotTools.schema(Keys.IMAGE_ID, "string", true, "pictures", "objects", true)),
        AutopilotTools.tool("make_3d_prop", "props3d",
            AutopilotTools.schema("name", "string", true, "engine", "string", false, "recipe", "string", false, "values", "object", false, "shapes", "objects", false, "save_recipe", "boolean", false, "pictures", "objects", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)),
        AutopilotTools.tool("make_3d_words", "props3d",
            AutopilotTools.schema("text", "string", true, "font", "string", true, "look", "object", false, "name", "string", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)),
        AutopilotTools.tool("save_prop_recipe", "props3d",
            AutopilotTools.schema("engine", "string", false, "recipe", "object", true)),
        AutopilotTools.tool("make_3d_movement", "props3d",
            AutopilotTools.schema("name", "string", true, "model", "string", true, "kind", "string", true, "values", "object", false)),
        AutopilotTools.tool("import_3d_clip", "props3d",
            AutopilotTools.schema("name", "string", true, "model", "string", true, "file", "string", true, "once", "boolean", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String n = Util.cut(Util.str(a, Keys.NAME), 60);
        return switch (name) {
            case "list_prop_recipes" -> "Read the prop recipes";
            case "put_pictures_on_3d" -> "Asked to put pictures on " + Util.str(a, Keys.IMAGE_ID);
            case "make_3d_prop" -> "Asked to make the 3D prop " + n;
            case "make_3d_words" -> "Asked to make the 3D words “" + Util.cut(Util.str(a, Keys.TEXT), 40) + "”";
            case "save_prop_recipe" -> "Kept a prop recipe";
            case "make_3d_movement" -> "Asked to make the movement " + n;
            case "import_3d_clip" -> "Asked to import the clip " + n;
            default -> null;
        };
    }

    /** Pictures on a saved 3D thing: the page presses them on and saves the same picture again. */
    private static AutopilotTools.Out putPictures(Map<String, Object> a) {
        String name;
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(Util.str(a, Keys.IMAGE_ID));
            if (im == null || !Util.str(im, Keys.MODEL).endsWith(".glb")) return AutopilotTools.Out.err("image_id must be the picture id of a 3D thing with a .glb model (search_catalog finds them).");
            if (Util.list(im.get(Keys.TAGS)).contains("blocky character")) return AutopilotTools.Out.err("A blocky character's pictures are painted into its skin: give them to make_blocky_character (pictures).");
            name = Util.str(im, Keys.NAME);
        }
        List<Object> pictures = Util.list(a.get("pictures"));
        String bad = pictures.isEmpty() ? null : PicturesOn.problem(pictures, 8);   // (an empty list takes them off)
        return bad != null ? AutopilotTools.Out.err(bad) : PageJobKind.ask("pictures3d", name, Util.obj("pictures", pictures), Util.obj(Keys.IMAGE_ID, Util.str(a, Keys.IMAGE_ID)));
    }

    /** Words in a 3D font. The fonts and what can be chosen are the 3D words add-on's own list (catalog/word-fonts.json). */
    private static AutopilotTools.Out makeWords(Map<String, Object> a) throws IOException {
        if (!AddOns.has("3d-words")) return AutopilotTools.Out.err("The 3D words add-on isn't installed. Contact the app administrator to get it.");
        Map<String, Object> all = Util.map(Json.parse(Files.readString(AddOnFolders.dir().resolve(WORD_FONTS))));
        List<String> fonts = Util.maps(all.get("fonts")).stream().map(f -> Util.str(f, Keys.ID)).toList(), looks = Util.maps(all.get(Keys.PARAMS)).stream().map(p -> Util.str(p, Keys.KEY)).filter(k -> !k.equals(Keys.TEXT)).toList();
        String text = Util.str(a, Keys.TEXT).strip(), font = Util.str(a, "font"), nm = Util.str(a, Keys.NAME).strip();
        if (text.isEmpty() || text.length() > 40 || text.split("\n").length > 3) return AutopilotTools.Out.err("text has 1 to 40 letters, on at most 3 lines.");
        if (!fonts.contains(font)) return AutopilotTools.Out.err("font is one of " + fonts + ".");
        if (nm.length() > 40) return AutopilotTools.Out.err("Give it a name of at most 40 characters.");
        if (a.get("look") != null && !(a.get("look") instanceof Map<?, ?>)) return AutopilotTools.Out.err("look is an object.");
        Map<String, Object> values = new java.util.LinkedHashMap<>(Util.map(a.get("look")));
        List<String> takes = new java.util.ArrayList<>(looks);
        takes.addAll(List.of("made", "worn", "dirty", "glow"));   // (2026-12-27) the 3D player's Surface (glow: 2026-12-28)
        for (String k : values.keySet()) if (!takes.contains(k)) return AutopilotTools.Out.err("look has no “" + Util.cut(k, 30) + "”: it takes " + takes + ".");
        Map<String, Object> surface = new java.util.LinkedHashMap<>();
        for (String k : List.of("made", "worn", "dirty", "glow")) if (values.containsKey(k)) surface.put(k, values.get(k));
        String badSurface = surface.isEmpty() ? null : WorldChoices.surfaceProblem(surface, "look");
        if (badSurface != null) return AutopilotTools.Out.err(badSurface);
        String lacking = AutopilotRouteTools.detailsProblem("make_3d_words", a);
        if (lacking != null) return AutopilotTools.Out.err(lacking);
        values.put(Keys.TEXT, text);
        return PageJobKind.ask("prop3d", nm.isEmpty() ? text.replaceAll("\\s+", " ") : nm, Util.obj(AutopilotKeys.ENGINE, "words", Keys.RECIPE, font, Keys.VALUES, values), a);
    }

    private static String route(String engine) { return engine.equals("sculta") ? "sculta-prop-maker" : "prop-maker"; }
    private static String missing(String engine) { return "The " + (engine.equals("sculta") ? "Sculta prop maker" : "Prop maker") + " add-on isn't installed. Contact the app administrator to get it."; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (name.equals("put_pictures_on_3d")) return putPictures(a);
        if (name.equals("make_3d_words")) return makeWords(a);
        String engine = Util.str(a, AutopilotKeys.ENGINE).isBlank() ? "builtin" : Util.str(a, AutopilotKeys.ENGINE);
        if (!engine.equals("builtin") && !engine.equals("sculta")) return AutopilotTools.Out.err("engine is builtin or sculta.");
        if (name.equals("list_prop_recipes")) {
            StringBuilder t = new StringBuilder();
            for (String e : List.of("builtin", "sculta")) {
                Response r = AutopilotTools.api("GET", null, route(e), "recipes");
                if (r.status() != 200) { t.append(e).append(": not installed\n"); continue; }
                t.append("engine ").append(e).append(":\n");
                for (Map<String, Object> x : Util.maps(Util.map(r.body()).get(Keys.RECIPES))) t.append("- ").append(Util.str(x, Keys.ID)).append(" (").append(Util.str(x, Keys.NAME)).append("): ").append(Util.cut(Json.write(x.get(Keys.PARAMS)), 600)).append('\n');
            }
            return AutopilotTools.Out.ok(AutopilotTools.part(t.toString(), a));
        }
        if (name.equals("save_prop_recipe")) {
            if (!(a.get(Keys.RECIPE) instanceof Map<?, ?> rec)) return AutopilotTools.Out.err("Send recipe (an object).");
            Response r = AutopilotTools.api("POST", Util.obj(Keys.RECIPE, rec), route(engine), "recipes");
            if (r.status() == 404) return AutopilotTools.Out.err(missing(engine));
            if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
            return AutopilotTools.Out.ok("Kept as recipe " + Util.str(Util.map(Util.map(r.body()).get(Keys.RECIPE)), Keys.ID) + ".");
        }
        String nm = Util.str(a, Keys.NAME).strip();
        if (name.equals("make_3d_prop")) {
            if (nm.isEmpty() || nm.length() > 40) return AutopilotTools.Out.err("Give it a name of at most 40 characters.");
            Response r = AutopilotTools.api("GET", null, route(engine), "recipes");
            if (r.status() != 200) return AutopilotTools.Out.err(missing(engine));
            String recipe = Util.str(a, Keys.RECIPE);
            List<Map<String, Object>> shapes = Util.maps(a.get(Keys.SHAPES));
            if (recipe.isBlank() == shapes.isEmpty()) return AutopilotTools.Out.err("Give either recipe (an id) or shapes, not both.");
            if (shapes.size() > 30) return AutopilotTools.Out.err("A drawing holds at most 30 shapes.");
            for (Map<String, Object> s : shapes) if (!SHAPES.contains(Util.str(s, Keys.SHAPE))) return AutopilotTools.Out.err("A shape is one of " + SHAPES + ".");
            if (!recipe.isBlank() && Util.maps(Util.map(r.body()).get(Keys.RECIPES)).stream().noneMatch(x -> Util.str(x, Keys.ID).equals(recipe))) return AutopilotTools.Out.err("No recipe " + recipe + ". list_prop_recipes shows them.");
            String lacking = AutopilotRouteTools.detailsProblem("make_3d_prop", a);
            if (lacking == null) lacking = PicturesOn.onNew(a);
            if (lacking != null) return AutopilotTools.Out.err(lacking);
            return PageJobKind.ask("prop3d", nm, Util.clean(Util.obj(AutopilotKeys.ENGINE, engine, Keys.RECIPE, recipe, Keys.VALUES, a.get(Keys.VALUES), Keys.SHAPES, shapes.isEmpty() ? null : a.get(Keys.SHAPES), AutopilotKeys.SAVE_RECIPE, Util.truthy(a, AutopilotKeys.SAVE_RECIPE), "pictures", a.get("pictures"))), a);
        }
        if (!name.equals("make_3d_movement") && !name.equals("import_3d_clip")) return AutopilotTools.Out.err("No tool " + name);
        if (nm.isEmpty() || nm.length() > 80) return AutopilotTools.Out.err("Give it a name of at most 80 characters.");
        String model = Util.str(a, Keys.MODEL), glb;
        synchronized (Store.LOCK) { Map<String, Object> im = Store.IMAGES.get(model); glb = im == null ? "" : Util.str(im, Keys.MODEL); }
        if (glb.isBlank()) return AutopilotTools.Out.err("model must be the picture id of a 3D character (search_catalog finds them).");
        if (name.equals("make_3d_movement")) {
            if (!MOVES.contains(Util.str(a, Keys.KIND))) return AutopilotTools.Out.err("kind is one of " + MOVES + ".");
            return PageJobKind.ask("movement3d", nm, Util.clean(Util.obj(Keys.MODEL, model, Keys.KIND, Util.str(a, Keys.KIND), Keys.VALUES, a.get(Keys.VALUES))), a);
        }
        String file = Util.str(a, Keys.FILE);
        Path p = Config.ud().resolve(file).normalize();
        if (file.isBlank() || !file.toLowerCase(java.util.Locale.ROOT).endsWith(".glb") || !p.startsWith(Config.ud().normalize()) || !Files.isRegularFile(p)) return AutopilotTools.Out.err("file must be a .glb that is already in the studio's user data.");
        if (Files.size(p) > 8_000_000) return AutopilotTools.Out.err("A clip file is at most 8 MB.");
        return PageJobKind.ask("movement3d", nm, Util.clean(Util.obj(Keys.MODEL, model, Keys.FILE, Config.ud().normalize().relativize(p).toString().replace('\\', '/'), Keys.ONCE, a.get(Keys.ONCE))), a);
    }
}
