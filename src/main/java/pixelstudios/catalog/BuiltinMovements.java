package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;
import java.util.List;

/** The movements every studio starts with. */
public final class BuiltinMovements {
    private BuiltinMovements() {}

    private static Map<String, Object> step(String part, String kind, double amount, boolean mirror) {
        Map<String, Object> s = Util.obj(Keys.PART, part, Keys.KIND, kind);
        if (amount != 1) s.put(Keys.AMOUNT, amount);
        if (mirror) s.put(CatalogKeys.MIRROR, true);
        return s;
    }
    private static Map<String, Object> show(String part, String position, double duration) { return Util.obj(Keys.PART, part, Keys.KIND, "show", Keys.POSITION, position, Keys.DURATION, duration); }
    private static Map<String, Object> builtin(String id, String name, String description, List<Object> tags, String action, List<Object> steps, String when) {
        Map<String, Object> m = Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.TAGS, tags, Keys.BUILTIN, true);
        if (action != null) m.put(Keys.ACTION, action);
        if (steps != null) m.put(Keys.STEPS, steps);
        if (when != null) m.put(Keys.WHEN, when);
        return m;
    }
    /** Fits any picture that can move as a whole; the parts it has besides (leaves, hair, a cape) move too, the rest is left out. */
    private static Map<String, Object> loose(Map<String, Object> m) { m.put(CatalogKeys.LOOSE, true); return m; }
    /** A step of beats: at, turn (degrees), across and down (% of the part), again and again. */
    private static Map<String, Object> beats(String part, double duration, double phase, double... atDegXY) {
        List<Object> keys = new java.util.ArrayList<>();
        for (int i = 0; i + 3 < atDegXY.length; i += 4) keys.add(Util.obj(Keys.AT, atDegXY[i], Keys.DEG, atDegXY[i + 1], Keys.X, atDegXY[i + 2], Keys.Y, atDegXY[i + 3]));
        Map<String, Object> s = Util.obj(Keys.PART, part, Keys.KIND, "keys", Keys.DURATION, duration, Keys.KEYS, keys);
        if (phase > 0) s.put(Keys.PHASE, phase);
        return s;
    }
    /** (2026-12-29, owner: "Wind and Waves … can we have this as a option in movement in rigging as well") The wind blows to the screen's right:
     *  leaves stand on their stalks and lean with it, hair and cloth hang from their tops and swing out. */
    private static final List<Map<String, Object>> WEATHER = List.of(
        loose(builtin("m-wind-gentle", "Wind, gentle breeze", "A light wind: it sways a little, and its leaves, petals, hair, cape or scarf stir (ps-leaves, ps-petals, ps-hair, ps-cloth, ps-tail: whichever it has).", List.of("weather", "wind"), null,
            List.of(beats("whole", 4, 0, 0, 0, 0, 0, 0.5, 1.4, 0, 0, 1, 0, 0, 0), beats("leaves", 2.2, 0, 0, -2, 0, 0, 0.45, 9, 0, 0, 1, -2, 0, 0), beats("petals", 2.6, 0.2, 0, 0, 0, 0, 0.5, 4, 0, 0, 1, 0, 0, 0),
                beats("hair", 3, 0.1, 0, 0, 0, 0, 0.5, -3, 0, 0, 1, 0, 0, 0), beats("cloth", 2.4, 0.15, 0, -1, 0, 0, 0.5, -9, 0, 0, 1, -1, 0, 0), beats("tail", 2.8, 0.1, 0, 0, 0, 0, 0.5, -6, 0, 0, 1, 0, 0, 0)), "always")),
        loose(builtin("m-wind-strong", "Wind, strong", "A strong wind: it leans with the wind, and its leaves, petals, hair, cape or scarf stream and flutter (whichever it has).", List.of("weather", "wind"), null,
            List.of(beats("whole", 2.6, 0, 0, 3, 0, 0, 0.3, 6, 0.6, 0, 0.55, 4, 0.2, 0, 0.8, 7, 0.8, 0, 1, 3, 0, 0), beats("leaves", 0.9, 0, 0, 14, 0, 0, 0.3, 27, 0, 0, 0.6, 17, 0, 0, 0.8, 24, 0, 0, 1, 14, 0, 0),
                beats("petals", 1, 0.2, 0, 5, 0, 0, 0.5, 11, 0, 0, 1, 5, 0, 0), beats("hair", 1.1, 0.1, 0, -4, 0, 0, 0.5, -8, 0, 0, 1, -4, 0, 0),
                beats("cloth", 0.8, 0.15, 0, -18, 0, 0, 0.35, -30, 0, 0, 0.65, -21, 0, 0, 0.85, -27, 0, 0, 1, -18, 0, 0), beats("tail", 1, 0.1, 0, -8, 0, 0, 0.5, -16, 0, 0, 1, -8, 0, 0)), "always")),
        loose(builtin("m-waves-gentle", "Waves, floating gently", "Floats on calm water: it rises, falls and rocks slowly, like a boat or a swimmer.", List.of("weather", "water", "waves"), null,
            List.of(beats("whole", 4, 0, 0, 2.5, 0, 0, 0.25, 0, 0, -2.4, 0.5, -2.5, 0, 0, 0.75, 0, 0, 2.4, 1, 2.5, 0, 0)), "always")),
        loose(builtin("m-waves-stormy", "Waves, stormy", "Tossed by big waves: it rises and drops far and rocks hard.", List.of("weather", "water", "waves"), null,
            List.of(beats("whole", 2.4, 0, 0, 8, 0.8, 0, 0.25, 1, 0, -6, 0.5, -9, -0.8, 0, 0.75, -1, 0, 6, 1, 8, 0.8, 0)), "always")));
    /** The ones every studio has. The first six are drawn by the studio itself (they follow the words, the scene's block). */
    static final List<Map<String, Object>> BUILTIN = java.util.stream.Stream.concat(List.of(
        builtin("talk", "Talk", "The mouth opens and closes with each spoken word; the first character in a scene speaks. Needs ps-mouth-open (and ps-mouth-closed).", List.of("face", "speech"), "talk", null, null),
        builtin("blink", "Blink", "The eyes close for a moment every few seconds. Needs ps-eyes, or ps-eye-l and ps-eye-r.", List.of("face"), "blink", null, null),
        builtin("nod", "Nod while talking", "The head tilts a little, side to side, while it speaks. Needs ps-head.", List.of("head", "speech"), "nod", null, null),
        builtin("wave", "Wave hello", "An arm swings up and waves, then comes down (a scene's character block Wave hello). Needs ps-arm-l or ps-arm-r.", List.of("arms", "greeting"), "wave", null, null),
        builtin("walk", "Walk in", "Legs and arms swing as it walks in (character block Walk in). Needs ps-leg-l and ps-leg-r.", List.of("legs"), "walk", null, null),
        builtin("idle", "Idle loops", "Named parts like a tail, wings, ears, fins, petals or a flame keep their own small loop all through the scene.", List.of("loop"), "idle", null, null),
        builtin("m-tail-wag", "Tail wag", "The tail swings side to side.", List.of("animal", "tail"), null, List.of(step("tail", "swing", 1.2, false)), "always"),
        builtin("m-wing-flap", "Wing flap", "Both wings flap together.", List.of("bird", "wings"), null, List.of(step("wing-l", "swing", 1.5, false), step("wing-r", "swing", 1.5, true)), "always"),
        builtin("m-head-bob", "Head bob", "The head bobs up and down, like keeping a beat.", List.of("head"), null, List.of(step("head", "bob", 1, false)), "always"),
        builtin("m-arm-swing", "Arms swing", "Both arms swing gently, taking turns.", List.of("arms"), null, List.of(step("arm-l", "swing", 0.6, false), step("arm-r", "swing", 0.6, true)), "always"),
        builtin("m-ear-twitch", "Ear twitch", "The ears flick now and then.", List.of("animal", "ears"), null, List.of(step("ear-l", "nod", 1, false), step("ear-r", "nod", 1, true)), "always"),
        builtin("m-excited", "Excited", "The head bobs and pulses while both arms swing: a happy, bouncy mood.", List.of("mood", "happy"), null,
            List.of(step("head", "bob", 1.2, false), step("head", "pulse", 0.8, false), step("arm-l", "swing", 1.2, false), step("arm-r", "swing", 1.2, true)), "talking"),
        builtin("m-shiver", "Shiver", "Head and arms shake a little: cold or scared.", List.of("mood", "scared"), null,
            List.of(step("head", "shake", 0.6, false), step("arm-l", "shake", 0.6, false), step("arm-r", "shake", 0.6, false)), "always"),
        // faces (2026-12-01): expressions shown on a face's positions (eyes, brows, mouth), for 2 s (an action) or all the time
        builtin("m-face-laugh", "Laugh (face)", "Laughs: the mouth wide open, the eyes closed in happy arcs, the head bobbing. Needs ps-mouth-laugh and ps-eyes-happy (each part only if drawn).", List.of("face", "expression", "happy"), null,
            List.of(show("mouth", "laugh", 2), show("eyes", "happy", 2), step("head", "bob", 0.8, false)), "always"),
        builtin("m-face-smile", "Smile (face)", "A wide smile with happy eyes. Needs ps-mouth-smile (ps-eyes-happy if drawn).", List.of("face", "expression", "happy"), null,
            List.of(show("mouth", "smile", 2), show("eyes", "happy", 2)), "always"),
        builtin("m-face-angry", "Angry (face)", "Brows down, eyes narrowed, teeth gritted. Needs ps-brows-angry, ps-eyes-narrow, ps-mouth-angry (each part only if drawn).", List.of("face", "expression", "angry"), null,
            List.of(show("brows", "angry", 2), show("eyes", "narrow", 2), show("mouth", "angry", 2)), "always"),
        builtin("m-face-shout", "Shout (face)", "Brows down, eyes wide, mouth wide open: a battle cry. Needs ps-mouth-shout (brows and eyes if drawn).", List.of("face", "expression", "angry"), null,
            List.of(show("brows", "angry", 1.5), show("eyes", "wide", 1.5), show("mouth", "shout", 1.5)), "always"),
        builtin("m-face-surprised", "Surprised (face)", "Brows up, eyes wide, a round o of a mouth. Needs ps-brows-raised, ps-eyes-wide, ps-mouth-surprised (each only if drawn).", List.of("face", "expression", "surprised"), null,
            List.of(show("brows", "raised", 1.5), show("eyes", "wide", 1.5), show("mouth", "surprised", 1.5)), "always"),
        builtin("m-face-worried", "Worried (face)", "Brows up in the middle, a frown. Needs ps-brows-worried, ps-mouth-frown (each only if drawn).", List.of("face", "expression", "sad"), null,
            List.of(show("brows", "worried", 2), show("mouth", "frown", 2)), "always"),
        builtin("m-face-wince", "Wince (face)", "Eyes shut, teeth gritted, brows pinched: hit, or straining. Needs ps-eyes-closed, ps-mouth-angry (brows if drawn).", List.of("face", "expression", "pain"), null,
            List.of(show("eyes", "closed", 1), show("mouth", "angry", 1), show("brows", "worried", 1)), "always"),
        builtin("m-glow", "Glow", "A part (ps-glow) fades softly in and out, like a light.", List.of("light"), null, List.of(step("glow", "glow", 1, false)), "always"),
        builtin("m-spin", "Spin", "A part (ps-spin) turns round and round, like a wheel or a fan.", List.of("machine"), null, List.of(step("spin", "spin", 1, false)), "always")).stream(), WEATHER.stream()).toList();
}
