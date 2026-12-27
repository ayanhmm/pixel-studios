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
    static final String OWN_VALUES = "raise (a hand) {hand: right|left|both, high: 0-100, then: back|keep, stay: seconds}; wave {hand: right|left|both, speed: 0.5-2, times: 1-6}; "
            + "point {way: right|left|forward|up (right and left are the screen's), hand: right|left, then: back|keep, stay}; nod {which: nod|shake, far: 5-40 degrees, times: 1-6}; "
            + "clap {speed: 0.5-2.5, claps: 1-6, height: 0-100}; bow {depth: 10-80 degrees, stay: 0-5}; sit (down and stand up) {height: 0-100 seat height, stay: seconds, then: back (stands up)|keep (stays seated)}; "
            + "turn {angle: -360 to 360, time: 0.3-4, then: keep|back, stay}; shrug {size: 0.3-1.3}; reach (and pick up) {level: low|middle|high, hand: right|left, then: keep (keeps holding it)|back}; "
            + "pose (any parts) {parts: [{part: body|head|neck|spine|hips|arm-l|arm-r|forearm-l|forearm-r|hand-l|hand-r|fingers-l|fingers-r|leg-l|leg-r|shin-l|shin-r|foot-l|foot-r|toes-l|toes-r (-l is the screen's left, the character's own right), "
            + "deg: [start, end], swing: [start, end], twist: [start, end] (body also x and y)}], length: 0.2-8 seconds, then: back|keep|loop}";

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("list_prop_recipes", "props3d", "The 3D prop recipes there are, by maker (engine builtin = Pixel Studios 3D props maker, sculta = Sculta prop maker), each with its sliders (the values make_3d_prop takes).", AutopilotTools.schema()),
        new AutopilotTools.Tool("put_pictures_on_3d", "props3d", "Put 2D pictures, or text, on a saved 3D thing: a smooth character, a prop (blocky or not) or an imported model; they replace any it had, and an empty list takes them all off. pictures (up to 8): [" + PicturesOn.SAYS + "]. A person's chest: side front, y about 22, size about 12. For a blocky character use make_blocky_character's own pictures; for a land, the world's pictures. Then look_at_3d_object, to see where they landed.",
            AutopilotTools.schema(Keys.IMAGE_ID, "string", "The 3D thing's picture id", true, "pictures", "objects", "The pictures and where they go", true)),
        new AutopilotTools.Tool("make_3d_prop", "props3d", "Make a 3D prop and save it to Catalog → Images. Give either recipe (an id from list_prop_recipes, with values for its sliders) or shapes (to draw it from scratch: up to 30 of {shape: box|cylinder|cone|ball|ring, x (-1.5 to 1.5, left/right), y (0 to 3, height of its middle), z (back/front), w, h, d (0.02 to 2), rx, ry, rz (degrees), color \"#rrggbb\", finish: matte|shiny|metal|glow, hole: true (engine sculta only: cuts it out), part: a name a movement can turn (lid, door), pivot: \"\"|top|bottom|left|right (turns about that edge, like a hinge)}). pictures puts text or your own pictures on it (a label on a bottle). save_recipe true also keeps it as a recipe to use again. Engine builtin values also take rough (0-1, small bumps; 0 smooth) and bumps (0.02-1 m wide), and its Surface: made (paper, card, felt, or a material: gold, wood, stone, glass…), worn 0-1 (rubbed edges) and dirty 0-1. Then wait_for_page_jobs for its picture id, and look_at_3d_object from several sides.",
            AutopilotTools.schema("name", "string", "Its name (≤ 40)", true, "engine", "string", "builtin (default) or sculta", false, "recipe", "string", "A recipe id", false, "values", "object", "The recipe's slider values", false, "shapes", "objects", "Shapes to draw it from", false, "save_recipe", "boolean", "Also keep it as a recipe", false, "pictures", "objects", PicturesOn.ON_IT, false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: thing first, then what it is, and 3d", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("make_3d_words", "props3d", "Make words in a 3D font and save them to Catalog → Images as a 3D thing: stand them in a 3D scene (make_3d_scene's things), in a 3D world (its models) or in any scene. font: blocks (small cubes, for blocky lands), bubble (soft and playful), carved (gold or stone, classic), neon (glowing tubes), title (tall movie title with deep sides). Any language. A person is about 2 blocks tall, and size is a capital letter's height in blocks. Leave the look out for the font's own.",
            AutopilotTools.schema("text", "string", "The words: up to 40 letters, on at most 3 lines", true, "font", "string", "blocks, bubble, carved, neon or title", true, "look", "object", "{colour: #rrggbb, side: #rrggbb, finish: matte|shiny|metal|glow, size: 0.3-6, depth: 0.05-1.5 (thickness), board: none|wood|dark|white, rough: 0-1 (small bumps; 0 smooth), bumps: 0.02-1 (how wide one is), made: paper|card|felt or a material (gold, wood, stone…), worn: 0-1, dirty: 0-1}", false, "name", "string", "Its name (≤ 40); left out: the words", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: thing first, then what it is, and 3d", true, "aliases", "array", "Other names", false)),
        new AutopilotTools.Tool("save_prop_recipe", "props3d", "Keep a new prop recipe (a data file, no code) so it can be used again: {engine: builtin|sculta, recipe: {name (≤ 40), params: [up to 16 sliders {key, label, type: number|choice|color, def, …}], parts: [1–80 shapes], materials}}. Start from one list_prop_recipes shows.",
            AutopilotTools.schema("engine", "string", "builtin or sculta", false, "recipe", "object", "The recipe", true)),
        new AutopilotTools.Tool("make_3d_movement", "props3d", "Make a 3D movement from sliders, fitted on one of the 3D characters, and save it as a movement. kind: walk, run, jump, dodge (roll), crouch (walk), sword (swing), hit (reaction), idle (breathing), or one of these with their values (hands are the character's own): " + OWN_VALUES + ". values: that kind's slider values (left out = its defaults; pose needs parts). Then wait_for_page_jobs for the movement's id.",
            AutopilotTools.schema("name", "string", "The movement's name (≤ 80)", true, "model", "string", "A 3D character's picture id, to fit it on", true, "kind", "string", "walk, run, jump, dodge, crouch, sword, hit, idle, raise, wave, point, nod, clap, bow, sit, turn, shrug, reach or pose", true, "values", "object", "Slider values", false)),
        new AutopilotTools.Tool("import_3d_clip", "props3d", "Fit a rigged clip file (.glb, up to 8 MB and 20 s) that is already in the studio's user data onto a 3D character and save it as a movement. The file's bones must be named pelvis, head, thigh_L/R, shin_L/R, foot_L/R, upper_arm_L/R, forearm_L/R. The owner puts the file there; you can't download one.",
            AutopilotTools.schema("name", "string", "The movement's name (≤ 80)", true, "model", "string", "A 3D character's picture id", true, "file", "string", "The .glb's path inside user-data", true, "once", "boolean", "Plays once (left out = loops if it ends where it began)", false)));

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
        takes.addAll(List.of("made", "worn", "dirty"));   // (2026-12-27) the 3D player's Surface
        for (String k : values.keySet()) if (!takes.contains(k)) return AutopilotTools.Out.err("look has no “" + Util.cut(k, 30) + "”: it takes " + takes + ".");
        Map<String, Object> surface = new java.util.LinkedHashMap<>();
        for (String k : List.of("made", "worn", "dirty")) if (values.containsKey(k)) surface.put(k, values.get(k));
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
