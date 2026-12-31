package pixelstudios.addons.player3d.validation;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Checks a 3D scene that is sent to be kept: its parts, how many of each, and that nothing in it can carry markup into a page. */
public final class StageValidator {
    private StageValidator() {}

    static final int MAX_CAST = 8, MAX_STEPS = 20, MAX_SHOTS = 20, MAX_PROPS = 12, MAX_EFFECTS = 10, MAX_TEXT = 120_000;
    private static final List<String> STEPS = List.of("walk", "talk", "wave", "nod", "turn", "face", "move", "hold", "give", "drop", "wait", "look", "point", "shake", "bow", "jump", "sit", "lie", "stand", "show", "hide", "ride", "off");
    private static final List<String> THING_STEPS = List.of("go", "spin", "hop", "grow", "tip", "show", "hide", "wait"), EFFECTS = List.of("fire", "smoke", "dust", "sparkles", "burst", "confetti", "petals", "leaves", "fireflies", "hearts");

    /** Why this can't be kept as a 3D scene, or null. */
    public static String error(Object scene) {
        if (!(scene instanceof Map<?, ?> m)) return "Send {id, scene}.";
        Map<String, Object> stage = Util.map(m);
        if (Json.write(stage).length() > MAX_TEXT) return "That 3D scene is too big.";
        if (!(stage.get("world") instanceof Map<?, ?> world) || world.isEmpty()) return "scene.world is the land's recipe.";
        if (!(stage.get("cast") instanceof List<?> cast) || cast.size() > MAX_CAST) return "scene.cast is a list of at most " + MAX_CAST + " characters.";
        if (!(stage.get("shots") instanceof List<?> shots) || shots.size() > MAX_SHOTS) return "scene.shots is a list of at most " + MAX_SHOTS + " shots.";
        for (Map<String, Object> one : Util.maps(cast)) {
            if (Util.str(one, "image").isEmpty()) return "Each of the cast names its 3D model: image.";
            List<Map<String, Object>> steps = Util.maps(one.get("steps"));
            if (steps.size() > MAX_STEPS) return "A character has at most " + MAX_STEPS + " steps.";
            for (Map<String, Object> step : steps) { if (!STEPS.contains(Util.str(step, "do"))) return "A step's do is one of " + String.join(", ", STEPS) + "."; if (soundError(step.get("sound")) != null) return soundError(step.get("sound")); }
        }
        if (stage.get("props") != null) {
            if (!(stage.get("props") instanceof List<?> props) || props.size() > MAX_PROPS) return "scene.props is a list of at most " + MAX_PROPS + " things.";
            for (Map<String, Object> one : Util.maps(props)) {
                if (Util.str(one, "image").isEmpty()) return "Each of the things names its 3D model: image.";
                List<Map<String, Object>> steps = Util.maps(one.get("steps"));
                if (steps.size() > MAX_STEPS) return "A thing has at most " + MAX_STEPS + " steps.";
                for (Map<String, Object> step : steps) { if (!THING_STEPS.contains(Util.str(step, "do"))) return "A thing's step's do is one of " + String.join(", ", THING_STEPS) + "."; if (soundError(step.get("sound")) != null) return soundError(step.get("sound")); }
            }
        }
        if (stage.get("effects") != null) {
            if (!(stage.get("effects") instanceof List<?> effects) || effects.size() > MAX_EFFECTS) return "scene.effects is a list of at most " + MAX_EFFECTS + " effects.";
            for (Map<String, Object> one : Util.maps(effects)) { if (!EFFECTS.contains(Util.str(one, "kind"))) return "An effect's kind is one of " + String.join(", ", EFFECTS) + "."; if (soundError(one.get("sound")) != null) return soundError(one.get("sound")); }
        }
        if (stage.get("sounds") != null && !(stage.get("sounds") instanceof Boolean)) return "scene.sounds is true (its steps and effects make their sounds) or false.";
        for (Map<String, Object> shot : Util.maps(shots)) if (!(shot.get("from") instanceof Map<?, ?>) && Util.str(shot, "flight").isEmpty()) return "A shot has a camera (from) or a flight.";
        return plain(stage, 0);
    }

    /** (2026-12-28) A step's, a thing step's or an effect's sound: left out (the movement's own), "none", or {audio: a Catalog → Audio id, volume?: 0–300}. The message, or null. */
    static String soundError(Object sound) {
        if (sound == null || "none".equals(sound)) return null;
        String why = "A sound is \"none\" or {audio: a Catalog → Audio id, volume?: 0–300}.";
        if (!(sound instanceof Map<?, ?> m) || !(m.get("audio") instanceof String a) || !a.matches("[A-Za-z0-9_-]{1,80}")) return why;
        Object v = m.get("volume");
        return v == null || v instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 300 ? null : why;
    }

    /** (2026-12-30) On a beat: a step, a thing's step, an effect, a shot or a wobble may start on one of the scene's named marks instead of a word. */
    static final String BEAT = "mark:[a-z][a-z0-9-]{0,23}:(first|last|\\d{1,3})";

    /** A cue's beat: "mark:<list>:<n|first|last>" (the core's named marks on a scene). The message, or null. */
    static String beatError(Object beat) {
        return beat instanceof String b && b.matches(BEAT) ? null : "A beat is \"mark:<list>:<number from 0, first or last>\", one of the scene's named marks.";
    }

    private static String plain(Object value, int depth) {
        if (depth > 8) return "scene: it's nested too deeply.";
        if (value instanceof Map<?, ?> m) { for (var e : m.entrySet()) { String bad = "beat".equals(e.getKey()) ? beatError(e.getValue()) : plain(String.valueOf(e.getKey()), depth + 1); if (bad == null) bad = plain(e.getValue(), depth + 1); if (bad != null) return bad; } return null; }
        if (value instanceof List<?> l) { for (Object o : l) { String bad = plain(o, depth + 1); if (bad != null) return bad; } return null; }
        if (value instanceof Number n && !Double.isFinite(n.doubleValue())) return "scene: every number is a real number.";
        if (value instanceof String s && (s.length() > 200 || s.matches("(?s).*[<>`].*"))) return "scene: its text can't have < > or ` (or be over 200 characters).";
        return null;
    }
}
