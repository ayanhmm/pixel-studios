package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a 3D world may hold, the same for every kind of world (blocky, smooth): its words come from that maker's own catalog file ({world: {biome, water…}, flights}),
 * which a page check keeps equal to the page's. Used by make_blocky_world and make_3d_world.
 */
public final class WorldChoices {
    private WorldChoices() {}

    static final List<String> WORLD_CHOICES = List.of("biome", "water", "centre", "time", "weather", "light", "wind", "waves", "ground", "plants", "water_look", "underwater", "view", "shape");

    /** Null when a call's world, and its flight if it asks for one, are ones the maker can make. */
    public static String problem(Map<String, Object> cat, Map<String, Object> a) {
        String bad = worldProblem(Util.map(cat.get("world")), Util.map(a.get("world")));
        return bad == null && a.get("flight") != null ? flightProblem(Util.map(cat.get("flights")), Util.map(a.get("flight"))) : bad;
    }

    /** What the page is asked to make: the world, with its flight inside. */
    public static Map<String, Object> spec(Map<String, Object> a) {
        Map<String, Object> w = new LinkedHashMap<>(Util.map(a.get("world")));
        if (a.get("flight") != null) w.put("flight", Util.map(a.get("flight")));
        return w;
    }

    /** Every choice, as an options tool lists it. */
    public static String listing(Map<String, Object> cat) {
        StringBuilder t = new StringBuilder();
        Map<String, Object> w = Util.map(cat.get("world"));
        for (Map.Entry<String, Object> e : w.entrySet()) if (!e.getKey().equals("surface")) t.append("- ").append(e.getKey()).append(": ").append(e.getValue() instanceof Map<?, ?> m ? m.toString() : String.valueOf(e.getValue())).append('\n');
        t.append("- also: seed (whole number), trees 0-1, hills 0-1, path true|false, clouds true|false; scatter levels 0 none, 1 a few, 2 some, 3 lots.\n");
        t.append("- models: your own 3D things from Catalog → Images stand in the land: [{image: its name or id, x: blocks right of the building (-30..30), z: blocks toward the camera (-12..12), scale (0.1-8, 1 as made), turn 0-3 quarter turns (0 faces the camera; parts too: 0.5 is 45 degrees), tilt (-90..90 degrees, tipped towards the front) and roll (-180..180, leaned to its right), walk: true|false (walks to the building), made: paper|card|felt (as it is when left out)}], up to 8.\n");
        if (w.containsKey("surface")) t.append("- surface: what the land, its houses and rocks are made of: {made: one of ").append(Util.map(Util.map(w.get("surface")).get("made")).keySet()).append(", worn 0-1 (rubbed edges), dirty 0-1 (dirt low down), glow 0-1 (soft light from inside)}; leave it out for the world as it is.\n");
        t.append("- pictures: up to 12 of the owner's pictures pressed onto houses, rocks or the ground: [").append(PicturesOn.SAYS).append("]; size 5-15 suits a wall. Look at the world after, to see where they landed.\n");
        t.append("- flight (flight.move): ").append(Util.map(cat.get("flights")).toString()).append(", flight.seconds 3-20.\n");
        return t.toString();
    }

    /** The studio's own materials a 3D model in a world or a scene may be made of (2026-12-27). */
    public static final List<String> MODEL_MADE = List.of("paper", "card", "felt");

    /** (2026-12-27) Null when a Surface {made, worn, dirty, glow} is one the 3D player can draw: made a material's id (none, paper,
     *  card, felt, a simple one or a measured pb-… one; the page keeps it only when it is one of its own), worn, dirty and glow (2026-12-28) 0 to 1. */
    public static String surfaceProblem(Object v, String where) {
        if (!(v instanceof Map<?, ?> raw)) return where + " is an object: {made, worn, dirty, glow}.";
        Map<String, Object> s = Util.map(raw);
        for (String k : s.keySet()) if (!List.of("made", "worn", "dirty", "glow").contains(k)) return where + " has no “" + k + "”: it takes made, worn, dirty and glow.";
        if (s.containsKey("made") && !(s.get("made") instanceof String m && m.matches("[a-z0-9 -]{2,40}"))) return where + ".made is a material's id (list_3d_world_options lists them), or none.";
        for (String k : List.of("worn", "dirty", "glow")) if (s.containsKey(k) && !(s.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return where + "." + k + " is a number from 0 to 1.";
        return null;
    }

    /** Null when every choice of a world is one the catalog lists. */
    private static String worldProblem(Map<String, Object> world, Map<String, Object> w) {
        if (w.isEmpty()) return "Send world (an object), e.g. {biome: \"forest\", centre: \"village\"}.";
        for (String k : List.of("light", "wind", "waves", "ground", "plants", "water_look", "underwater")) if (w.containsKey(k) && !world.containsKey(k)) return "This kind of world has no " + k + " choice: leave " + k + " out.";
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
            if (!(w.get("models") instanceof List<?> ms) || ms.size() > 8) return "models is a list of up to 8 things: [{image, x, z, up, scale, turn, tilt, roll, walk}].";
            for (Object o : ms) {
                if (!(o instanceof Map<?, ?> m) || !(m.get("image") instanceof String s) || s.isBlank()) return "each of models needs image: the name (or id) of a 3D model in Catalog → Images.";
                for (String k : List.of("x", "z", "up", "scale")) if (m.containsKey(k) && !(m.get(k) instanceof Number)) return "models: " + k + " is a number.";
                if (m.containsKey("turn") && !(m.get("turn") instanceof Number t && t.doubleValue() >= 0 && t.doubleValue() < 4)) return "models: turn is in quarter turns: 0 (faces the camera), 1 (its right), 2 (away) or 3 (its left), or a part of one (0.5).";
                for (String[] r : new String[][] {{"tilt", "90"}, {"roll", "180"}}) if (m.containsKey(r[0]) && !(m.get(r[0]) instanceof Number d && Math.abs(d.doubleValue()) <= Double.parseDouble(r[1]))) return "models: " + r[0] + " is -" + r[1] + " to " + r[1] + " degrees.";
                if (m.containsKey("walk") && !(m.get("walk") instanceof Boolean)) return "models: walk is true or false.";
                if (m.containsKey("made") && !MODEL_MADE.contains(String.valueOf(m.get("made")))) return "models: made is one of " + MODEL_MADE + " (or leave it out: as it is).";
                for (Object k : m.keySet()) if (!List.of("image", "x", "z", "up", "scale", "turn", "tilt", "roll", "walk", "made").contains(String.valueOf(k))) return "a model has no “" + k + "”.";
            }
        }
        if (w.containsKey("surface")) {   // (2026-12-27) what the land and its buildings are made of: only where the catalog has it (smooth worlds)
            if (!world.containsKey("surface")) return "This kind of world has no surface choice: leave surface out.";
            Object made = Util.map(w.get("surface")).get("made");
            String bad = surfaceProblem(w.get("surface"), "surface");
            if (bad == null && made != null && !Util.map(Util.map(world.get("surface")).get("made")).containsKey(String.valueOf(made))) bad = "surface.made is one of " + Util.map(Util.map(world.get("surface")).get("made")).keySet() + ".";
            if (bad != null) return bad;
        }
        if (w.containsKey("pictures")) {
            if (!(w.get("pictures") instanceof List<?> ps)) return "pictures is a list: [{image, side, x, y, size}].";
            String bad = PicturesOn.problem(ps, 12);
            if (bad != null) return bad;
        }
        Object nameKey = w.get("name"); if (nameKey != null) return "Leave name out of world: the tool's name is used.";
        for (String k : w.keySet()) if (!List.of("biome", "water", "centre", "time", "weather", "light", "wind", "waves", "ground", "plants", "water_look", "underwater", "view", "shape", "size", "seed", "trees", "hills", "path", "clouds", "scatter", "models", "pictures", "surface").contains(k)) return "world has no “" + k + "”.";
        return null;
    }

    /** Null when a flight is {move: one of the catalog's, seconds: 3 to 20}. */
    private static String flightProblem(Map<String, Object> flights, Map<String, Object> f) {
        if (!flights.containsKey(Util.str(f, "move"))) return "flight.move is one of " + flights.keySet() + ".";
        if (f.get("seconds") != null && !(f.get("seconds") instanceof Number n && n.doubleValue() >= 3 && n.doubleValue() <= 20)) return "flight.seconds is a number from 3 to 20.";
        for (String k : f.keySet()) if (!List.of("move", "seconds").contains(k)) return "flight has no “" + k + "”.";
        return null;
    }
}
