package pixelstudios.addons.autopilot.characters3d;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: 3D characters (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. The parts list and a trial body are routes; saving needs the 3D
 * player's poster (drawn with WebGL), so it is a page job: an open Auto-pilot page saves it, or the hidden one the studio
 * opens by itself (AutopilotPageRunner).
 */
public final class AutopilotCharacter3dTools extends AutopilotTools.RoutePart {
    static final AutopilotTools.Tool SAVE = new AutopilotTools.Tool("save_3d_character", "characters3d",
        "Save a 3D character built from a spec (as character_parts describes: sliders, colors, tints, pieces) to Catalog → Images as a .glb with its poster. Give image_id to change one you made before. Try the spec with try_3d_character first. Then call wait_for_page_jobs: it gives the saved picture's id; look at it with look_at_picture and, if it's off, save again with image_id.",
        AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "spec", "object", "The builder's spec", true, "image_id", "string", "A 3D character to change (optional)", false,
            "description", "string", "What it shows, 20–2,000 characters: who it is, look, clothes, how it is meant to be used (required for a new one)", false, "tags", "array", "2–12 tags: character first, then what it is (girl, grandmother, village…), and 3d (required for a new one)", false, "aliases", "array", "Other names to find it by (optional)", false));
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("character_parts", "characters3d", "Read the 3D builder's parts", "The 3D character builder's parts: sliders, colours, clothes, hair, face shapes; what a spec may hold.", "GET", "3d-characters/catalog", null),
        AutopilotTools.rt("ornament_places", "characters3d", "Read where the worn props sat", "Where each saved 3D prop last sat on a character (places.<prop picture id>.spots.<spot>, a spot like head or wrist-l, with x y z rx ry rz size): copy those numbers into a spec's ornaments to wear it the same way on another character.", "GET", "3d-characters/ornament-places", null),
        AutopilotTools.rt("try_3d_character", "characters3d", "Tried a 3D character", "Make a body from a spec to check it builds (nothing saved). Its answer is a .glb file, which can't be looked at: to see it, save it (save_3d_character), wait_for_page_jobs, then look_at_picture on the picture id.", "POST", "3d-characters/build", null, "spec", "object", "The builder's spec", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
    @Override public List<AutopilotTools.Tool> tools() { List<AutopilotTools.Tool> l = new ArrayList<>(super.tools()); l.add(SAVE); return l; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("save_3d_character") ? "Asked to save the 3D character " + Util.cut(Util.str(a, Keys.NAME), 60) : super.summary(name, a); }

    /**
     * (2026-12-09, found testing: asked for a grandmother in a saree, a model sent {head_age: "incr", saree: true…}, which the
     * builder ignores, and saved the default young man in jeans) what a spec holds, sent with the parts list; a spec with
     * keys or ids the builder doesn't know is refused, saying which.
     */
    static final String SPEC_HELP = """
            How a spec looks (only these keys; anything else is ignored by the builder, so it is refused here):
            {"name": "…",
             "sliders": {"gender": 0-1 (0 woman, 1 man), "age": years (1-90), "height": 0-1, "weight": 0-1 (0.5 average, 0.8 plump), "muscle": 0-1, "proportions": 0-1,
                         "african": 0-1, "asian": 0-1, "caucasian": 0-1 (mix; South Asian ≈ asian 0.6 + caucasian 0.4),
                         and any detail's key from "details" below, e.g. "head/head-age-decr|incr": -1 to 1 (a range: -1 = the first end, 1 = the second)},
             "colors": {"hair": "#rrggbb", "skin": "#rrggbb"},
             "tints": {"skin": "#rrggbb", "<a clothes id>": "#rrggbb" (colours that piece of clothing)},
             "clothes": [clothes ids from "clothes"; one "covers": "full", or a "top" with a "bottom"; shoes too],
             "hair": a "hair" id, "eyebrows": an "eyebrows" id, "eyes": an "eyes" id, "skin": a "skins" id or "auto", "body": a "bodies" id,
             "pieces": [{"piece": a "pieces" name, "color": "#rrggbb"}], "arms_down": degrees (24),
             "ornaments": [{"prop": the picture id of a saved 3D prop (a 3D thing in Catalog → Images), "name": its name, "at": "head" | "face" | "neck" | "chest" | "back" | "waist" | "wrist" | "hand" | "ankle",
                            "side": "l" | "r" (wrist, hand, ankle; "l" is the left of the screen), "size": 1 (fits the spot; 2 twice as big), "x", "y", "z": moved right / up / forward in % of the height (usually 0),
                            "rx", "ry", "rz": turned, degrees (usually 0)}] (at most 12; they move with the body. A prop changed later shows only after the character is saved again)}
            Always choose "clothes" and "hair" yourself: left out, the builder puts on its defaults (a casual suit or T-shirt and jeans, long or short hair), whatever the brief says. Tint the clothes ("tints") to the brief's colours.
            Nothing in the lists below fits exactly (no saree, no bun)? Take the closest (a saree ≈ the long full skirt with a top, both tinted; a bun ≈ the ponytail or bob, in the hair colour) and say so; the owner's guide on adding new things to 3D characters says how more can be added.
            """;
    static final java.util.Set<String> SPEC_KEYS = java.util.Set.of("name", "sliders", "colors", "tints", "clothes", "hair", "eyebrows", "eyelashes", "eyes", "skin", "body", "pieces", "ornaments", "arms_down", "outfit", "outfit_colors");

    static String specProblem(Map<String, Object> spec) throws IOException {
        List<String> bad = new ArrayList<>();
        for (String k : spec.keySet()) if (!SPEC_KEYS.contains(k)) bad.add(k);
        if (!bad.isEmpty()) return "The builder doesn't know " + bad + ". " + SPEC_HELP;
        for (String k : List.of("colors", "tints")) for (var e : Util.map(spec.get(k)).entrySet())
            if (!String.valueOf(e.getValue()).matches("#[0-9a-fA-F]{6}")) bad.add(k + "." + e.getKey() + " must be a colour like #a1b2c3");
        for (var e : Util.map(spec.get(AutopilotKeys.SLIDERS)).entrySet()) if (!(e.getValue() instanceof Number)) bad.add("sliders." + e.getKey() + " must be a number");
        if (!bad.isEmpty()) return "Fix: " + bad + ".";
        Response r = AutopilotTools.api("GET", null, "3d-characters", "catalog");
        if (r.status() != 200) return null;
        Map<String, Object> cat = Util.map(r.body());
        java.util.Set<String> details = new java.util.HashSet<>(List.of("gender", "age", "height", "weight", "muscle", "proportions", "african", "asian", "caucasian"));
        for (Map<String, Object> d : Util.maps(cat.get(Keys.DETAILS))) details.add(Util.str(d, Keys.KEY));
        for (String k : Util.map(spec.get(AutopilotKeys.SLIDERS)).keySet()) if (!details.contains(k)) bad.add("sliders." + k);
        java.util.Set<String> clothes = new java.util.HashSet<>();
        for (Map<String, Object> c : Util.maps(cat.get(AutopilotKeys.CLOTHES))) clothes.add(Util.str(c, Keys.ID));
        for (Object c : Util.list(spec.get(AutopilotKeys.CLOTHES))) if (!clothes.contains(String.valueOf(c))) bad.add("clothes " + c + " (clothes ids are only: " + String.join(", ", clothes.stream().sorted().toList()) + ")");
        for (String k : List.of("hair", "eyebrows", "eyes", "body")) {
            String key = k.equals("body") ? "bodies" : k;
            if (spec.get(k) != null && !Util.list(cat.get(key)).contains(String.valueOf(spec.get(k))))
                bad.add(k + " " + spec.get(k) + " (" + key + " are only: " + String.join(", ", Util.list(cat.get(key)).stream().map(String::valueOf).toList()) + ")");
        }
        if (spec.get(AutopilotKeys.SKIN) != null && !"auto".equals(spec.get(AutopilotKeys.SKIN)) && !Util.list(cat.get(AutopilotKeys.SKINS)).contains(String.valueOf(spec.get(AutopilotKeys.SKIN)))) bad.add("skin " + spec.get(AutopilotKeys.SKIN));
        for (Map<String, Object> p : Util.maps(spec.get(Keys.PIECES))) if (!Util.list(cat.get(Keys.PIECES)).contains(Util.str(p, Keys.PIECE))) bad.add("piece " + Util.str(p, Keys.PIECE));
        if (!Util.maps(spec.get("ornaments")).isEmpty()) {
            java.util.Set<String> props = new java.util.HashSet<>();   // the saved 3D things (a character isn't worn)
            Response models = AutopilotTools.api("GET", null, "3d-player", "models");
            for (Map<String, Object> m : Util.maps(Util.map(models.body()).get(Keys.MODELS))) if (!Util.truthy(m, "character_spec")) props.add(Util.str(m, Keys.ID));
            for (Map<String, Object> o : Util.maps(spec.get("ornaments")))
                if (!props.contains(Util.str(o, "prop"))) bad.add("ornament prop " + Util.str(o, "prop") + " (give the picture id of a saved 3D prop)");
        }
        return bad.isEmpty() ? null : "Not in the builder's parts: " + bad + ". Use only what character_parts lists.";
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (name.equals("character_parts")) {
            // (2026-12-09, found testing: the hundreds of sliders came first, so the answer was cut into parts and the
            // clothes and hair ids were never read; models made up ids) the short lists first, the sliders after, compact
            Response r = AutopilotTools.api("GET", null, "3d-characters", "catalog");
            if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
            Map<String, Object> cat = Util.map(r.body());
            StringBuilder t = new StringBuilder(SPEC_HELP).append("\nThe parts (ids to use):\n");
            List<String> cl = new ArrayList<>();
            for (Map<String, Object> c : Util.maps(cat.get(AutopilotKeys.CLOTHES))) cl.add(Util.str(c, Keys.ID) + " (" + Util.str(c, AutopilotKeys.COVERS) + ")");
            t.append("- clothes: ").append(String.join(", ", cl)).append('\n');
            for (String k : List.of("hair", "eyebrows", "eyes", "skins", "bodies", "pieces")) t.append("- ").append(k).append(": ").append(String.join(", ", Util.list(cat.get(k)).stream().map(String::valueOf).toList())).append('\n');
            t.append("- detail sliders (key: -1 … 1 for a range \"a|b\", 0 … 1 otherwise), by group:\n");
            Map<String, List<String>> groups = new java.util.LinkedHashMap<>();
            for (Map<String, Object> d : Util.maps(cat.get(Keys.DETAILS))) groups.computeIfAbsent(Util.str(d, Keys.GROUP), g -> new ArrayList<>()).add(Util.str(d, Keys.KEY));
            for (var e : groups.entrySet()) t.append("  ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append('\n');
            return AutopilotTools.Out.ok(AutopilotTools.part(t.toString(), a));
        }
        if (name.equals("try_3d_character") && a.get(Keys.SPEC) instanceof Map<?, ?> sp) {
            String bad = specProblem(Util.map(sp));
            if (bad != null) return AutopilotTools.Out.err(bad);
        }
        if (!name.equals("save_3d_character")) return super.run(ctx, name, a);
        String nm = Util.str(a, Keys.NAME).strip();
        if (nm.isEmpty() || nm.length() > 80) return AutopilotTools.Out.err("Give it a name of at most 80 characters.");
        if (!(a.get(Keys.SPEC) instanceof Map<?, ?> spec)) return AutopilotTools.Out.err("Send spec (an object).");
        String bad = specProblem(Util.map(spec));
        if (bad != null) return AutopilotTools.Out.err(bad);
        String lacking = AutopilotRouteTools.detailsProblem("save_3d_character", a);
        if (lacking != null) return AutopilotTools.Out.err(lacking);
        Response r = AutopilotTools.api("POST", Util.obj(Keys.SPEC, spec), "3d-characters", "build");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        String id = Util.str(a, Keys.IMAGE_ID);
        return new AutopilotTools.Out("The body builds. An Auto-pilot page saves it to Catalog → Images (the studio opens a hidden one itself when none is open); "
                + "call wait_for_page_jobs to get its picture id, then look at it.", false, null,
                Util.clean(Util.obj(Keys.KIND, "character3d", Keys.TITLE, nm, Keys.SPEC, spec, Keys.IMAGE, id, Keys.DESCRIPTION, Util.str(a, Keys.DESCRIPTION).strip(), Keys.TAGS, a.get(Keys.TAGS), Keys.ALIASES, a.get(Keys.ALIASES))));
    }
}
