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

    /** The studio's own (2027-01-02: files, configs/catalog/deliveries/&lt;id&gt;.json, read by Config.builtinCards), by name. The
     *  first ten have the numbers they had in the old emotion table, so older videos sound the same. (2026-12-30, owner) The words
     *  suit Qwen's voice design: the feeling, then pitch, pace and loudness in concrete words, short, and never the speaker's age or
     *  gender (the voice card says those). The two singing ones are the owner's picks of 39 takes; their sound is left alone. A
     *  card whose name or values a person's own delivery couldn't have is left out and named in the log. */
    private static Map<String, Map<String, Object>> ready() {
        List<Map<String, Object>> cards = Config.builtinCards("deliveries");
        if (cards != readFrom) {
            Map<String, Map<String, Object>> out = new LinkedHashMap<>();
            for (Map<String, Object> b : cards) {
                String name = Util.str(b, Keys.NAME), bad = nameError(name);
                if (bad == null) bad = valuesError(b, name);
                if (bad == null && !SOUND.stream().allMatch(k -> b.get(k) instanceof Number)) bad = "emotion '" + name + "' needs each of " + SOUND;
                if (bad != null) { pixelstudios.util.Log.warn("Built-in cards: configs/catalog/deliveries/" + Util.str(b, Keys.ID) + ".json: " + bad + "; left out"); continue; }
                out.putIfAbsent(name, b);
            }
            readyByName = Collections.unmodifiableMap(out);
            readFrom = cards;
        }
        return readyByName;
    }
    private static volatile List<Map<String, Object>> readFrom;
    private static volatile Map<String, Map<String, Object>> readyByName = Map.of();
    /** The sound of a name only an owner has: neutral's; with no neutral card, no change at all (the voice as it is, the usual pause). */
    private static Object neutral(String k) {
        Map<String, Object> n = ready().get(Keys.NEUTRAL);
        return n != null ? n.get(k) : Map.of(Keys.SPEED, 1.0, Keys.PITCH, 0.0, Keys.VOLUME, 0.0, Keys.REVERB, 0.0, Keys.PAUSE, 0.25).get(k);
    }

    /** (2027-01-02) Names older scenes used for a delivery that has another name now: "fear" is read as "frightened" (the old
     *  voice-directions table had both). Saved scenes keep the old name; a delivery of that name of the person's own wins. */
    public static final Map<String, String> READ_AS = Map.of("fear", "frightened");

    /** The delivery a picked name means in this table (a name in it, else the one it is read as, else the name as it is). */
    public static String readAs(Map<String, Object> table, Object picked) {
        String n = nameOf(picked);
        return table.containsKey(n) ? n : READ_AS.getOrDefault(n, n);
    }

    /** How a delivery is named wherever it is picked: small letters, no spaces around it. */
    public static String nameOf(Object o) { return o == null ? "" : String.valueOf(o).toLowerCase(java.util.Locale.ROOT).strip(); }

    /** All of them by name, the studio's own first, then the owner's. */
    public static Map<String, Object> byName() {
        Map<String, Object> out = new LinkedHashMap<>(ready());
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
        for (String k : SOUND) m.put(k, neutral(k));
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
            if (!library.containsKey(e.getKey())) for (String k : SOUND) { Object v = row.remove(k); row.put(k, v == null ? neutral(k) : v); }   // its own, not in the Catalog: nothing else to follow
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
