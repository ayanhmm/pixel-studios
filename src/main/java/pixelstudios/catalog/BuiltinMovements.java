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
    /** The ones every studio has. The first six are drawn by the studio itself (they follow the words, the scene's block). */
    static final List<Map<String, Object>> BUILTIN = List.of(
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
        builtin("m-spin", "Spin", "A part (ps-spin) turns round and round, like a wheel or a fan.", List.of("machine"), null, List.of(step("spin", "spin", 1, false)), "always"));
}
