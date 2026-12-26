package pixelstudios.addons.autopilot.scenes3d;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.AddOns;
import pixelstudios.config.AddOnFolders;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: 3D scenes (2026-12-26): characters walking and talking in a town, with camera cuts. One of Auto-pilot's folders of tools, in the group
 * "3D props, worlds and movements". The words a plan may use are the 3D scene maker's own catalog (catalog/scene-catalog.json, checked against the page
 * by a page check); the page works out the ground and the cameras.
 */
public final class AutopilotScene3dTools implements AddOns.Server, AutopilotTools.Part {
    static final String CATALOG = "3d player/user-accessible-features/3d scenes/catalog/scene-catalog.json";
    private static final String STEPS = "steps", SHOTS = "shots", CAST = "cast", WORLD = "world", THINGS = "things", THING = "thing", VOICE = "voice";
    private static final List<String> USES = List.of("hold", "give", "drop");   // steps with a thing

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("list_3d_scene_options", "props3d", "What make_3d_scene can use: the ready towns, what a character can do, the ways to show someone, the views of a town, the camera flights, times of day and weather. Words must be exactly as listed.", AutopilotTools.schema()),
        new AutopilotTools.Tool("make_3d_scene", "props3d", "Make a 3D scene: 3D characters walking, talking and waving in a town, filmed with camera cuts. It is saved as a picture in Catalog → Images that plays when a video's scene uses it as its place. "
            + "place: {town (a ready one) or world (the picture id of a saved world), time?, weather?, shape? (vertical, wide or square: the video's), light?}. "
            + "cast: up to 8 of {character (a 3D model's picture id), name (what steps and shots call them), x, z (where they start: x 0 left to 100 right, z 0 back to 100 front; the building stands near the middle, open ground is at z 60 to 90), turn?, steps}. "
            + "A step: {do, secs?, x, z or beside (a name) for walk, pace? for walk, to (a side, camera or a name) for turn, feel for face (their face stays that way until the next one), movement (id) for move, word? (starts when that word is spoken in the scene; \"bread 2\" is its second time), together? (with the step before)}; steps follow one another. "
            + "things: up to 12 props that stand there and can be used: {thing (a 3D model's picture id), name, x, z, up? (blocks off the ground, for a table), turn?, scale?}. The steps hold (picks it up), give (to: a name) and drop each name one: thing. Someone must hold a thing before giving or dropping it, and stand beside it or the other person (a walk first). "
            + "shots: {secs, who and show (how to show them), or view (of the town), or flight; push? (moves in slowly), word? (cuts when it is spoken)}; each shot cuts to the next. Left out: three are made. "
            + "voice: {video, scene (its id or number)}: steps and shots are then stretched to that scene's spoken words, once its voice is made; without it, match the lengths yourself. When it is done, shots that may look wrong are listed: make it again with those changed.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "place", "object", "The town, time and weather", true, CAST, "objects", "Who is in it and what they do", true, SHOTS, "objects", "The camera's shots, in order", false, THINGS, "objects", "Props people can use", false, VOICE, "object", "{video, scene}: the voice to fit it to", false,
                "description", "string", "What happens in it, 20–2,000 characters", true, "tags", "array", "2–12 tags: place first, then what it is", true, "aliases", "array", "Other names", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String needs() { return "3d-scenes"; }

    @Override public String summary(String name, Map<String, Object> a) {
        return name.equals("make_3d_scene") ? "Asked to make the 3D scene " + Util.cut(Util.str(a, Keys.NAME), 60) : "Read what a 3D scene can have";
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        Path p = AddOnFolders.dir().resolve(CATALOG);
        if (!Files.isRegularFile(p)) return AutopilotTools.Out.err("The 3D scene maker add-on isn't installed. Contact the app administrator to get it.");
        Map<String, Object> cat = Util.map(Json.parse(Files.readString(p)));
        if (name.equals("list_3d_scene_options")) return AutopilotTools.Out.ok(AutopilotTools.part("What a 3D scene can have (word → what it is):\n" + AutopilotTools.json(cat), a));
        String nm = Util.str(a, Keys.NAME).strip();
        if (nm.isEmpty() || nm.length() > 80) return AutopilotTools.Out.err("Give it a name of at most 80 characters.");
        String bad = AutopilotRouteTools.detailsProblem(name, a);
        if (bad == null) bad = problem(cat, a);
        if (bad != null) return AutopilotTools.Out.err(bad);
        Map<String, Object> plan = Util.obj(CAST, a.get(CAST), SHOTS, Util.list(a.get(SHOTS)), THINGS, Util.list(a.get(THINGS)));
        if (!Util.map(a.get(VOICE)).isEmpty()) plan.put(VOICE, a.get(VOICE));
        plan.putAll(Util.map(a.get("place")));
        return PageJobKind.ask("scene3d", nm, plan, a);
    }

    /** What is wrong with a plan, in a sentence the model can act on; null when it can be made. */
    static String problem(Map<String, Object> cat, Map<String, Object> a) {
        Map<String, Object> place = Util.map(a.get("place")), most = Util.map(cat.get("most"));
        String world = Util.str(place, WORLD), bad = world.isEmpty() ? word(cat, "towns", place, "town", true) : null;
        for (String[] k : new String[][] {{"time", "time"}, {"weather", "weather"}, {"shape", "shape"}, {"lights", "light"}}) if (bad == null) bad = word(cat, k[0], place, k[1], false);
        if (bad != null) return bad;
        List<Map<String, Object>> cast = Util.maps(a.get(CAST)), shots = Util.maps(a.get(SHOTS));
        if (cast.isEmpty() || cast.size() > Util.num(most, CAST)) return "cast is 1 to " + (long) Util.num(most, CAST) + " characters.";
        if (shots.size() > Util.num(most, SHOTS)) return "At most " + (long) Util.num(most, SHOTS) + " shots.";
        List<Map<String, Object>> things = Util.maps(a.get(THINGS));
        if (things.size() > Util.num(most, "props")) return "At most " + (long) Util.num(most, "props") + " things.";
        List<String> thingNames = things.stream().map(t -> Util.str(t, Keys.NAME).toLowerCase(java.util.Locale.ROOT)).toList();
        if (thingNames.contains("")) return "Each of the things has a name: steps call it by that.";
        Map<String, Object> voice = Util.map(a.get(VOICE));
        if (!voice.isEmpty() && (Util.str(voice, Keys.VIDEO).isEmpty() || Util.str(voice, "scene").isEmpty())) return "voice is {video, scene}: the video's id and its scene's id or number.";
        List<String> names = cast.stream().map(c -> Util.str(c, Keys.NAME).toLowerCase(java.util.Locale.ROOT)).toList();
        synchronized (Store.LOCK) {
            if (!world.isEmpty() && !Store.IMAGES.containsKey(world)) return "No picture " + world + " in Catalog → Images.";
            for (Map<String, Object> c : cast) if (!Util.truthy(Util.map(Store.IMAGES.get(Util.str(c, "character"))), Keys.MODEL)) return "“" + Util.str(c, "character") + "” isn't a 3D character: give the id of a picture with a 3D model (search_catalog finds them; make_blocky_character makes one).";
        }
        synchronized (Store.LOCK) {
            for (Map<String, Object> t : things) if (!Util.truthy(Util.map(Store.IMAGES.get(Util.str(t, THING))), Keys.MODEL)) return "“" + Util.str(t, THING) + "” isn't a 3D model: give the id of a picture with a 3D model (search_catalog finds them; make_blocky_prop makes one).";
            if (!voice.isEmpty() && !Store.REELS.containsKey(Util.str(voice, Keys.VIDEO))) return "No video " + Util.str(voice, Keys.VIDEO) + ".";
        }
        for (Map<String, Object> c : cast) {
            if (Util.str(c, Keys.NAME).isBlank() || Util.maps(c.get(STEPS)).size() > Util.num(most, STEPS)) return "Each of the cast has a name, and at most " + (long) Util.num(most, STEPS) + " steps.";
            for (Map<String, Object> s : Util.maps(c.get(STEPS))) {
                bad = word(cat, STEPS, s, "do", true);
                if (bad == null) bad = word(cat, "paces", s, "pace", false);
                if (bad == null) bad = word(cat, "feelings", s, "feel", Util.str(s, "do").equals("face"));
                String beside = Util.str(s, "beside").toLowerCase(java.util.Locale.ROOT), to = Util.str(s, "to").toLowerCase(java.util.Locale.ROOT);
                if (bad == null && Util.str(s, "do").equals("walk") && beside.isEmpty() && !(s.get("x") instanceof Number && s.get("z") instanceof Number)) bad = "A walk needs x and z (0 to 100), or beside: someone's name.";
                if (bad == null && !beside.isEmpty() && !names.contains(beside)) bad = "Nobody in the cast is called “" + beside + "”.";
                if (bad == null && Util.str(s, "do").equals("turn") && !Util.map(cat.get("turns")).containsKey(to) && !names.contains(to)) bad = "A turn's to is one of " + String.join(", ", Util.map(cat.get("turns")).keySet()) + ", or someone's name.";
                if (bad == null && USES.contains(Util.str(s, "do")) && !thingNames.contains(Util.str(s, THING).toLowerCase(java.util.Locale.ROOT))) bad = "hold, give and drop name one of the things: thing.";
                if (bad == null && Util.str(s, "do").equals("give") && !names.contains(to)) bad = "give needs to: the name of someone in the cast.";
                if (bad != null) return bad;
            }
        }
        for (Map<String, Object> s : shots) {
            bad = word(cat, "people", s, "show", false);
            if (bad == null) bad = word(cat, "views", s, "view", false);
            if (bad == null) bad = word(cat, "flights", s, "flight", false);
            String who = Util.str(s, "who").toLowerCase(java.util.Locale.ROOT);
            if (bad == null && !who.isEmpty() && !names.contains(who)) bad = "A shot shows “" + who + "”, who isn't in the cast.";
            if (bad == null && who.isEmpty() && Util.str(s, "view").isEmpty() && Util.str(s, "flight").isEmpty()) bad = "A shot needs who (with show), view or flight.";
            if (bad != null) return bad;
        }
        return null;
    }

    private static String word(Map<String, Object> cat, String list, Map<String, Object> in, String key, boolean must) {
        String v = Util.str(in, key);
        if (v.isEmpty() && !must) return null;
        return Util.map(cat.get(list)).containsKey(v) ? null : key + " “" + v + "” isn't one of: " + String.join(", ", Util.map(cat.get(list)).keySet()) + ".";
    }
}
