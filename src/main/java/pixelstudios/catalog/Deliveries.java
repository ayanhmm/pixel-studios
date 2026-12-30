package pixelstudios.catalog;

import pixelstudios.config.Config;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog → Audio → Dialogue delivery (2026-12-29, owner: "remove this emotion table … instead we will have 'dialog delivery'
 * tab … these will have both the settings we have currently + description of the emotion"). A delivery is a way of saying a
 * line: a name (the {@code emotion} a scene or a line picks), a description in words, for voice models that take written
 * directions, and the sound the studio gives it for the others: speed (× the model's normal), pitch (semitones), volume (dB),
 * reverb (0–1) and the pause after a line (s).
 *
 * <p>The studio's own ship here; the owner's are user-data/catalog/deliveries/&lt;id&gt;.json. A project's and a video's
 * {@code emotions} ({name: {…}}) are its own versions of them: an empty row is the Catalog's as
 * it is, and whatever a row holds is changed there only. A video's go over its project's, and those over the Catalog's.
 */
public final class Deliveries {
    private Deliveries() {}

    public static final int MAX_CHOSEN = 60, MAX_WORDS = 300;
    /** The sound's settings, each with its lowest and highest. */
    public static final List<String> SOUND = List.of("speed", "pitch", "volume", "reverb", "pause");
    private static final double[][] LIMITS = {{0.5, 2}, {-6, 6}, {-12, 12}, {0, 1}, {0, 3}};
    private static final String NAME = "[a-z][a-z0-9 _-]{0,29}";

    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The owner's own, by id, as loaded. Read-only: changed with putMine and removeMine. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);

    public static void putMine(String id, Map<String, Object> entry) { own.put(id, entry); }
    public static void removeMine(String id) { own.remove(id); }
    public static Path dir() { return Config.ud().resolve("catalog").resolve("deliveries"); }
    public static void load() { own.clear(); StoreLoader.loadDir(dir(), "id", own, "the dialogue deliveries"); }

    private static Map<String, Object> ready(String name, String words, double speed, double pitch, double volume, double reverb, double pause, String... tags) {
        return Collections.unmodifiableMap(Util.obj(Keys.ID, "dl-" + name.replace(' ', '-'), Keys.NAME, name, Keys.DESCRIPTION, words, Keys.SPEED, speed, Keys.PITCH, pitch, Keys.VOLUME, volume,
                Keys.REVERB, reverb, Keys.PAUSE, pause, Keys.TAGS, new ArrayList<Object>(List.of(tags)), Keys.BUILTIN, true));
    }

    /** The studio's own. The first ten have the numbers they had in the old emotion table, so older videos sound the same.
     *  (2026-12-30, owner) The words suit Qwen's voice design: the feeling, then pitch, pace and loudness in concrete words, short, and never the
     *  speaker's age or gender (the voice card says those). The two singing ones are the owner's picks of 39 takes; their sound is left alone. */
    static final List<Map<String, Object>> BUILTIN = List.of(
        ready("neutral", "Natural, even speech with clear words, at the voice's own pitch, pace and volume. No strong emotion.", 1.0, 0, 0, 0, 0.25, "plain"),
        ready("happy", "Cheerful, with a smile you can hear. Slightly high, bright pitch that lifts at the ends of phrases; an easy, slightly quick pace; medium volume.", 1.06, 1, 1, 0, 0.25, "bright"),
        ready("excited", "Thrilled and breathless. High pitch with big jumps, fast pace, loud and bright, with the most important words pushed out strongest.", 1.12, 2, 2, 0, 0.2, "bright", "loud"),
        ready("curious", "Full of wonder, leaning in. Medium-high pitch that rises as if asking; an easy pace with a short pause before the surprising part; medium-soft volume.", 1.0, 1, 0, 0, 0.35, "bright"),
        ready("calm", "Relaxed and reassuring. Medium-low, even pitch, slow pace, soft volume, with steady breathing and phrases that settle gently at the end.", 0.92, -0.5, -1, 0.1, 0.45, "quiet"),
        ready("sad", "Grieving, close to tears. Low pitch that falls at the end of each phrase, slow pace, soft and slightly trembling, the last words almost fading away.", 0.86, -1.5, -2, 0.1, 0.6, "quiet"),
        ready("serious", "Firm and direct, no smile. Low, flat pitch, steady pace, medium volume, with a clear stop after each thought.", 0.95, -1, 0, 0, 0.4, "firm"),
        ready("dramatic", "Intense, like a storyteller at the big moment. Low pitch that climbs, slow pace, volume building up, with a held pause before the last words.", 0.9, -1, 1, 0.25, 0.7, "story"),
        ready("whisper", "Whispering close to the microphone, secretive and tense. Breathy, almost no tone in the voice, very soft, slow pace with short phrases.", 0.92, 0, -6, 0.05, 0.35, "quiet", "story"),
        ready("angry", "Furious, almost shouting. Loud, hard, tense voice, fast pace, clipped words, pitch jumping up on the strongest ones.", 1.08, -0.5, 3, 0, 0.2, "loud"),
        ready("warm", "Kind and affectionate, with a soft smile. Medium-low, mellow pitch, unhurried pace, medium-soft volume, close to the microphone, as if to a dear friend.", 0.97, -0.5, 0, 0, 0.35, "quiet"),
        ready("gentle", "Tender and careful, as if to a sleepy child. Soft, light voice, medium pitch with small movements, slow pace, quiet beginnings and endings.", 0.92, 0, -2, 0.05, 0.4, "quiet"),
        ready("energetic", "Confident and lively, full of drive. High, bright pitch that moves a lot, quick pace with a strong beat, loud and clear.", 1.1, 0.5, 2, 0, 0.2, "bright", "loud"),
        ready("mysterious", "Uneasy, as if sharing a secret at night. Low, hushed, breathy voice, slow pace, soft volume, with short pauses between phrases.", 0.9, -1, -2, 0.2, 0.6, "story", "quiet"),
        ready("surprised", "Astonished and disbelieving. A quick breath in, then the pitch jumps high; fast at first, slower on the surprising word, loud and bright.", 1.05, 1.5, 1.5, 0, 0.3, "bright"),
        ready("frightened", "Terrified. High, shaking voice with short, quick breaths; uneven pace that rushes and then stops short, low volume, as if trying not to be heard.", 1.05, 1, -1, 0.05, 0.35, "story"),
        ready("singing ballad", "Belting out the big ballad of the show, soaring melody, every line climbing higher, long notes with vibrato.", 1.0, 0, 0, 0, 0.4, "singing", "loud"),
        ready("singing theatre", "pitch: high, wide range, soaring. speed: very slow, long held notes. volume: loud, projecting. style: Broadway musical ballad, belting, sung with vibrato. emotion: passionate, triumphant.", 1.0, 0, 0, 0, 0.4, "singing", "loud"));

    private static final Map<String, Map<String, Object>> READY = new LinkedHashMap<>();
    static { for (Map<String, Object> b : BUILTIN) READY.put(Util.str(b, Keys.NAME), b); }

    /** How a delivery is named wherever it is picked: small letters, no spaces around it. */
    public static String nameOf(Object o) { return o == null ? "" : String.valueOf(o).toLowerCase(java.util.Locale.ROOT).strip(); }

    /** All of them by name, the studio's own first, then the owner's. */
    public static Map<String, Object> byName() {
        Map<String, Object> out = new LinkedHashMap<>(READY);
        for (Map<String, Object> m : own.values()) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false); out.put(Util.str(m, Keys.NAME), o); }
        return out;
    }

    public static List<Object> list() { return new ArrayList<>(byName().values()); }

    /** What applies: the Catalog's, with these owners' chosen rows over them, the last owner's on top (a project, its
     *  video, then the scene). A name only an owner has starts from neutral. */
    @SafeVarargs
    public static Map<String, Object> resolved(Map<String, Object>... owners) {
        Map<String, Object> out = byName();
        for (Map<String, Object> owner : owners) if (owner != null)
            for (Map.Entry<String, Object> e : Util.map(owner.get(Keys.EMOTIONS)).entrySet()) {
                Map<String, Object> row = new LinkedHashMap<>(out.containsKey(e.getKey()) ? Util.map(out.get(e.getKey())) : bare());
                row.putAll(Util.map(e.getValue()));
                out.put(e.getKey(), row);
            }
        return out;
    }

    private static Map<String, Object> bare() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String k : SOUND) m.put(k, READY.get(Keys.NEUTRAL).get(k));
        m.put(Keys.DESCRIPTION, "");
        return m;
    }

    /** What's wrong with a delivery's name, or null. */
    public static String nameError(String name) { return name.matches(NAME) ? null : "emotion names are lower-case words (at most 30 characters): '" + name + "'"; }

    /** What's wrong with its words and sound ({description?, speed?, pitch?, volume?, reverb?, pause?}), or null. */
    public static String valuesError(Map<String, Object> row, String name) {
        for (int i = 0; i < SOUND.size(); i++) {
            Object x = row.get(SOUND.get(i));
            if (x != null && (!(x instanceof Number n) || n.doubleValue() < LIMITS[i][0] || n.doubleValue() > LIMITS[i][1]))
                return "emotion '" + name + "': " + SOUND.get(i) + " is " + LIMITS[i][0] + " to " + LIMITS[i][1];
        }
        Object d = row.get(Keys.DESCRIPTION);
        return d == null || d instanceof String s && s.length() <= MAX_WORDS ? null : "emotion '" + name + "': the description is text of at most " + MAX_WORDS + " characters";
    }

    /** What's wrong with a project's or video's chosen ones ({name: {…} or {}}), or null. */
    public static String chosenError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) return "emotions must be {name: {description, speed, pitch, volume, reverb, pause}}";
        if (m.size() > MAX_CHOSEN) return "at most " + MAX_CHOSEN + " dialogue deliveries";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String name = String.valueOf(e.getKey()), bad = nameError(name);
            if (bad != null) return bad;
            if (!(e.getValue() instanceof Map<?, ?> row)) return "emotion '" + name + "' must be {description, speed, pitch, volume, reverb, pause}, or {} for the Catalog's as it is";
            bad = valuesError(Util.map(row), name);
            if (bad != null) return bad;
        }
        return null;
    }

    /** The values as kept: only what was sent, so the rest still follows the Catalog. */
    public static Map<String, Object> cleanValues(Map<String, Object> in) {
        Map<String, Object> row = new LinkedHashMap<>();
        if (in.get(Keys.DESCRIPTION) instanceof String s) row.put(Keys.DESCRIPTION, s.strip());
        for (String k : SOUND) if (in.get(k) instanceof Number n) row.put(k, n.doubleValue());
        return row;
    }

    /** Puts the chosen ones sent into a project or video; none = nothing kept. */
    public static void applyChosen(Map<String, Object> target, Map<String, Object> body) {
        if (!body.containsKey(Keys.EMOTIONS)) return;
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> library = byName();
        for (Map.Entry<String, Object> e : Util.map(body.get(Keys.EMOTIONS)).entrySet()) {
            Map<String, Object> row = cleanValues(Util.map(e.getValue()));
            if (!library.containsKey(e.getKey())) for (String k : SOUND) { Object v = row.remove(k); row.put(k, v == null ? READY.get(Keys.NEUTRAL).get(k) : v); }   // its own, not in the Catalog: nothing else to follow
            out.put(e.getKey(), row);
        }
        if (out.isEmpty()) target.remove(Keys.EMOTIONS); else target.put(Keys.EMOTIONS, out);
    }

    /** (2026-12-30) A scene's own versions: only what differs from its video's; a row with nothing in it is not kept. */
    public static void applyScene(Map<String, Object> scene, Map<String, Object> sent) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : sent.entrySet()) { Map<String, Object> row = cleanValues(Util.map(e.getValue())); if (!row.isEmpty()) out.put(e.getKey(), row); }
        if (out.isEmpty()) scene.remove(Keys.EMOTIONS); else scene.put(Keys.EMOTIONS, out);
    }

    /** The names a scene picks: its own and its lines'. */
    public static List<String> pickedBy(Map<String, Object> scene) {
        List<String> out = new ArrayList<>();
        String s = nameOf(scene.get(Keys.EMOTION));
        if (!s.isEmpty()) out.add(s);
        for (Map<String, Object> l : Util.maps(scene.get(Keys.LINES))) { String n = nameOf(l.get(Keys.EMOTION)); if (!n.isEmpty() && !out.contains(n)) out.add(n); }
        return out;
    }
}
