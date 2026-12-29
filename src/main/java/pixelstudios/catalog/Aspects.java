package pixelstudios.catalog;

import java.util.Collections;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog → Templates → Movable aspects (2026-11-30): every named part a rigged drawing can have, so drawings and
 * movements agree on names. Each has an id (the part's name in the drawing: id="ps-&lt;id&gt;", or ps-&lt;id&gt;-&lt;position&gt;
 * when it has positions), a name, a description, tags (character, place, thing: what kind of drawing can have it) and
 * positions (a mouth open and closed: one drawn layer each; the first is its rest, shown unless a movement's "show" step
 * shows another, drawn as ps-&lt;id&gt; or ps-&lt;id&gt;-&lt;first&gt;; the others are hidden until shown). Faces (2026-12-01): eyes,
 * brows and mouth have expression positions. The drawing board offers a part as a layer only when it
 * is here with the drawing's kind among its tags.
 *
 * <p>Built-in ones ship with the app; the owner's are user-data/catalog/aspects/&lt;id&gt;.json. GET /aspects;
 * POST /aspects {id, name, description?, tags, positions?, pivot?}; DELETE /aspects/&lt;id&gt;.
 */
public final class Aspects {
    private Aspects() {}

    public static final List<String> KINDS = List.of("character", "place", "thing");
    public static final List<String> PIVOTS = List.of("top", "bottom", "centre", "left", "right");
    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The owner's own, by id, as loaded. Read-only: changed with putMine and removeMine. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);

    public static void putMine(String id, Map<String, Object> entry) { own.put(id, entry); }

    /** What was there, or null. */
    public static Map<String, Object> removeMine(String id) { return own.remove(id); }

    public static Path dir() { return Config.ud().resolve("catalog").resolve("aspects"); }

    private static Map<String, Object> a(String id, String name, String description, List<Object> tags, String pivot, List<Object> positions) {
        Map<String, Object> m = Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.TAGS, tags, Keys.PIVOT, pivot, Keys.BUILTIN, true);
        if (positions != null) m.put(CatalogKeys.POSITIONS, positions);
        return m;
    }
    private static Map<String, Object> pos(String id, String name, String note) { return Util.obj(Keys.ID, id, Keys.NAME, name, Keys.NOTE, note); }

    static final List<Map<String, Object>> BUILTIN = List.of(
        a("head", "Head", "The head (with hair and face). Nods and tilts while talking; turns at its bottom (the neck).", List.of("character"), "bottom", null),
        a("eyes", "Eyes", "Both eyes together: they blink every few seconds. Their positions are expressions a movement can show (a show step); open is how they rest (drawn as ps-eyes).", List.of("character", "thing"), "centre",
            List.of(pos("open", "Open", "how they rest (the layer ps-eyes)"), pos("wide", "Wide", "surprised, scared"), pos("narrow", "Narrowed", "angry, suspicious"),
                pos("happy", "Happy", "closed in smiling arcs: laughing"), pos("closed", "Closed", "asleep, wincing"), pos("left", "Looking left", "as seen in the picture"), pos("right", "Looking right", "as seen in the picture"))),
        a("brows", "Eyebrows", "Both eyebrows together, above the eyes, inside the head. Their positions are expressions a movement can show; rest is how they sit.", List.of("character"), "centre",
            List.of(pos("rest", "Rest", "how they sit"), pos("raised", "Raised", "surprised, curious"), pos("angry", "Angry", "inner ends down"), pos("worried", "Worried", "inner ends up: sad, scared"))),
        a("mouth", "Mouth", "Opens and closes with each spoken word, or takes the shape of each sound when its lip-sync positions (a to h, x) are drawn. Its other positions are expressions a movement can show (a show step); while one is shown it stays, words or not.", List.of("character"), "centre",
            List.of(pos("closed", "Closed", "shown when not speaking"), pos("open", "Open", "shown while a word is spoken"), pos("smile", "Smile", "a wide smile"), pos("grin", "Grin", "teeth showing"),
                pos("laugh", "Laugh", "wide open, teeth and tongue"), pos("angry", "Angry", "gritted teeth"), pos("shout", "Shout", "wide open, yelling"), pos("surprised", "Surprised", "a round o"), pos("frown", "Frown", "turned down"),
                // (2026-12-11, owner) lip sync: the nine mouth shapes of Rhubarb Lip Sync's scheme, one per kind of sound; a
                // character with some of them drawn speaks with them (a missing one is stood in for by the nearest drawn)
                pos("a", "Lip sync A", "lips pressed together: M, B, P"), pos("b", "Lip sync B", "a little open, teeth together: K, S, T, EE"),
                pos("c", "Lip sync C", "open: EH, AE"), pos("d", "Lip sync D", "wide open: AA"), pos("e", "Lip sync E", "a little rounded: AO, ER"),
                pos("f", "Lip sync F", "puckered: OO, W"), pos("g", "Lip sync G", "upper teeth on the lower lip: F, V"), pos("h", "Lip sync H", "tongue up behind the teeth: L"),
                pos("x", "Lip sync X", "at rest, between words"))),
        a("arm-l", "Arm, left", "Swings and waves; turns at its top (the shoulder).", List.of("character"), "top", null),
        a("arm-r", "Arm, right", "Swings and waves; turns at its top (the shoulder).", List.of("character"), "top", null),
        a("leg-l", "Leg, left", "Walks; turns at its top (the hip).", List.of("character"), "top", null),
        a("leg-r", "Leg, right", "Walks; turns at its top (the hip).", List.of("character"), "top", null),
        a("tail", "Tail", "Wags side to side; turns at the end that joins the body.", List.of("character", "thing"), "left", null),
        a("wing-l", "Wing, left", "Flaps; turns where it joins the body.", List.of("character", "thing"), "right", null),
        a("wing-r", "Wing, right", "Flaps; turns where it joins the body.", List.of("character", "thing"), "left", null),
        a("ear-l", "Ear, left", "Twitches now and then; turns at its bottom.", List.of("character"), "bottom", null),
        a("ear-r", "Ear, right", "Twitches now and then; turns at its bottom.", List.of("character"), "bottom", null),
        a("fin", "Fin", "Sways like a fish's fin.", List.of("character", "thing"), "left", null),
        a("petals", "Petals", "Breathe open and closed a little.", List.of("thing", "place", "character"), "bottom", null),
        a("leaves", "Leaves", "Sway in a breeze: a plant's leaves, or leaves a character wears. The Wind movements blow them.", List.of("thing", "place", "character"), "bottom", null),
        // (2026-12-29, owner: "add some movable parts like leaves or something in characters")
        a("hair", "Hair", "Long hair hanging behind: stirs a little by itself, and the Wind movements blow it. Turns at its top.", List.of("character"), "top", null),
        a("cloth", "Loose cloth", "A cape, a scarf's end, a flag, a skirt's hem: stirs a little by itself, and the Wind movements blow it. Turns at its top.", List.of("character", "thing", "place"), "top", null),
        a("spin", "Spinning part", "Turns round and round: a wheel, a fan, a windmill's sails.", List.of("thing", "place"), "centre", null),
        a("glow", "Glow", "Fades softly in and out: a lamp, a halo, a magic light.", List.of("thing", "place"), "centre", null),
        a("flame", "Flame", "Flickers: a candle, a fire, a torch.", List.of("thing", "place"), "bottom", null));

    public static void load() {
        own.clear();
        StoreLoader.loadDir(dir(), "id", own, "the movable aspects");
    }

    /** The studio's own parts, and the installed add-ons' (the 3D player's, of type "3d"). */
    static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(BUILTIN);
        out.addAll(AddOnData.aspects());
        return out;
    }
    public static Map<String, Object> builtin(String id) { for (Map<String, Object> b : builtins()) if (Util.str(b, Keys.ID).equals(id)) return b; return null; }
    private static Map<String, Object> typed(Map<String, Object> m) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.TYPE, Movements.typeOf(m)); return o; }

    /** A part as it is now: a built-in one as the owner changed it (kept in a file of its id), else as built. */
    public static Map<String, Object> get(String id) {
        Map<String, Object> b = builtin(id), m = MINE.get(id);
        if (b != null && m != null) { Map<String, Object> o = typed(m); o.put(Keys.BUILTIN, true); o.put(Keys.EDITED, true); return o; }
        if (b != null) return typed(b);
        if (m == null) return null;
        Map<String, Object> o = typed(m); o.put(Keys.BUILTIN, false); return o;
    }

    public static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (String id : MINE.keySet()) if (builtin(id) == null) out.add(get(id));
        for (Map<String, Object> b : builtins()) out.add(get(Util.str(b, Keys.ID)));
        return out;
    }

}
