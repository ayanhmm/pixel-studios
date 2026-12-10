package pixelstudios.catalog;

import pixelstudios.addons.AddOnData;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.U;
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

    static final List<String> KINDS = List.of("character", "place", "thing");
    static final List<String> PIVOTS = List.of("top", "bottom", "centre", "left", "right");
    static final Map<String, Map<String, Object>> MINE = new LinkedHashMap<>();

    static Path dir() { return Config.UD.resolve("catalog").resolve("aspects"); }

    private static Map<String, Object> a(String id, String name, String description, List<Object> tags, String pivot, List<Object> positions) {
        Map<String, Object> m = U.obj("id", id, "name", name, "description", description, "tags", tags, "pivot", pivot, "builtin", true);
        if (positions != null) m.put("positions", positions);
        return m;
    }
    private static Map<String, Object> pos(String id, String name, String note) { return U.obj("id", id, "name", name, "note", note); }

    static final List<Map<String, Object>> BUILTIN = List.of(
        a("head", "Head", "The head (with hair and face). Nods and tilts while talking; turns at its bottom (the neck).", List.of("character"), "bottom", null),
        a("eyes", "Eyes", "Both eyes together: they blink every few seconds. Their positions are expressions a movement can show (a show step); open is how they rest (drawn as ps-eyes).", List.of("character", "thing"), "centre",
            List.of(pos("open", "Open", "how they rest (the layer ps-eyes)"), pos("wide", "Wide", "surprised, scared"), pos("narrow", "Narrowed", "angry, suspicious"),
                pos("happy", "Happy", "closed in smiling arcs: laughing"), pos("closed", "Closed", "asleep, wincing"), pos("left", "Looking left", "as seen in the picture"), pos("right", "Looking right", "as seen in the picture"))),
        a("brows", "Eyebrows", "Both eyebrows together, above the eyes, inside the head. Their positions are expressions a movement can show; rest is how they sit.", List.of("character"), "centre",
            List.of(pos("rest", "Rest", "how they sit"), pos("raised", "Raised", "surprised, curious"), pos("angry", "Angry", "inner ends down"), pos("worried", "Worried", "inner ends up: sad, scared"))),
        a("mouth", "Mouth", "Opens and closes with each spoken word. Its other positions are expressions a movement can show (a show step); while one is shown it stays, words or not.", List.of("character"), "centre",
            List.of(pos("closed", "Closed", "shown when not speaking"), pos("open", "Open", "shown while a word is spoken"), pos("smile", "Smile", "a wide smile"), pos("grin", "Grin", "teeth showing"),
                pos("laugh", "Laugh", "wide open, teeth and tongue"), pos("angry", "Angry", "gritted teeth"), pos("shout", "Shout", "wide open, yelling"), pos("surprised", "Surprised", "a round o"), pos("frown", "Frown", "turned down"))),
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
        a("petals", "Petals", "Breathe open and closed a little.", List.of("thing", "place"), "bottom", null),
        a("leaves", "Leaves", "Sway in a breeze.", List.of("thing", "place"), "bottom", null),
        a("spin", "Spinning part", "Turns round and round: a wheel, a fan, a windmill's sails.", List.of("thing", "place"), "centre", null),
        a("glow", "Glow", "Fades softly in and out: a lamp, a halo, a magic light.", List.of("thing", "place"), "centre", null),
        a("flame", "Flame", "Flickers: a candle, a fire, a torch.", List.of("thing", "place"), "bottom", null));

    public static void load() {
        MINE.clear();
        StoreLoader.loadDir(dir(), "id", MINE, "the movable aspects");
    }

    /** The studio's own parts, and the installed add-ons' (the 3D player's, of type "3d"). */
    static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(BUILTIN);
        out.addAll(AddOnData.aspects());
        return out;
    }
    static Map<String, Object> builtin(String id) { for (Map<String, Object> b : builtins()) if (U.str(b, "id").equals(id)) return b; return null; }
    private static Map<String, Object> typed(Map<String, Object> m) { Map<String, Object> o = new LinkedHashMap<>(m); o.put("type", Movements.typeOf(m)); return o; }

    /** A part as it is now: a built-in one as the owner changed it (kept in a file of its id), else as built. */
    static Map<String, Object> get(String id) {
        Map<String, Object> b = builtin(id), m = MINE.get(id);
        if (b != null && m != null) { Map<String, Object> o = typed(m); o.put("builtin", true); o.put("edited", true); return o; }
        if (b != null) return typed(b);
        if (m == null) return null;
        Map<String, Object> o = typed(m); o.put("builtin", false); return o;
    }

    public static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (String id : MINE.keySet()) if (builtin(id) == null) out.add(get(id));
        for (Map<String, Object> b : builtins()) out.add(get(U.str(b, "id")));
        return out;
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("aspects")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Resp.ok(U.obj("aspects", list()));
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id").strip().replaceFirst("^ps-", "");
            if (!id.matches(Movements.PART_RE)) return Resp.err(400, "Its id is the part's name in drawings: lower-case letters, numbers and -, e.g. trunk or antenna-l.");
            Map<String, Object> was = MINE.get(id), b0 = builtin(id);   // a built-in part can be changed too (as built comes back with DELETE)
            Map<String, Object> m = was != null ? new LinkedHashMap<>(was) : b0 != null ? new LinkedHashMap<>(b0) : U.obj("id", id, "created", U.stamp());
            m.remove("builtin"); m.remove("edited");
            String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(m, "name");
            if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give it a name of at most 40 characters.");
            m.put("name", name);
            String desc = body.containsKey("description") ? U.str(body, "description").strip() : U.str(m, "description");
            if (desc.length() > 300) return Resp.err(400, "The description is at most 300 characters.");
            m.put("description", desc);
            List<Object> tags = MediaDetails.tags(body.containsKey("tags") ? body.get("tags") : m.getOrDefault("tags", List.of()));
            if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
            if (tags.stream().noneMatch(t -> KINDS.contains(String.valueOf(t)))) return Resp.err(400, "Tag it with what can have it: character, place or thing (one or more).");
            m.put("tags", tags);
            Map<String, Object> before = was != null ? was : b0;
            String type = body.containsKey("type") ? U.str(body, "type") : before != null ? Movements.typeOf(before) : "rigged-2d";
            if (!Movements.TYPES.contains(type)) return Resp.err(400, "type is one of " + Movements.TYPES + " (what has this part)");
            if (before != null && !type.equals(Movements.typeOf(before))) return Resp.err(400, "A part's type can't change: make a new one.");
            m.put("type", type);
            String pivot = body.containsKey("pivot") ? U.str(body, "pivot") : U.str(m, "pivot");
            if (pivot.isEmpty()) pivot = "centre";
            if (!PIVOTS.contains(pivot)) return Resp.err(400, "pivot is where it turns from: " + PIVOTS);
            m.put("pivot", pivot);
            if (body.containsKey("positions")) {
                Object ps = body.get("positions");
                if (ps != null && (!(ps instanceof List) || U.list(ps).size() > 12)) return Resp.err(400, "positions are a list of at most 12 {id, name, note?}");
                List<Object> clean = new ArrayList<>();
                for (Object o : U.list(ps)) {
                    Map<String, Object> x = U.map(o);
                    if (!U.str(x, "id").matches("[a-z][a-z0-9]{0,15}") || U.str(x, "name").isBlank() || U.str(x, "name").length() > 30 || U.str(x, "note").length() > 120)
                        return Resp.err(400, "Each position has an id (lower-case letters), a name of at most 30 characters and an optional note.");
                    clean.add(U.obj("id", U.str(x, "id"), "name", U.str(x, "name").strip(), "note", U.str(x, "note").strip()));
                }
                if (clean.size() == 1) return Resp.err(400, "Positions come at least in twos (open and closed), or none.");
                if (clean.isEmpty()) m.remove("positions"); else m.put("positions", clean);
            }
            m.put("updated", U.stamp());
            MINE.put(id, m);
            StoreFiles.writeJson(dir().resolve(id + ".json"), m);
            return Resp.ok(get(id));
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String id = p.get(1);
            if (!MINE.containsKey(id)) return Resp.err(builtin(id) != null ? 400 : 404, builtin(id) != null ? "It's as built: a built-in part can't be removed." : "No such part.");
            Map<String, Object> gone = MINE.remove(id);
            if (builtin(id) != null) {   // a changed built-in part: back to as built
                Bin.put("aspect", "Changes to “" + U.str(gone, "name") + "”", List.of(dir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted (2026-12-02)
                StoreChanges.touch(dir().resolve(id + ".json"));
                return Resp.ok(U.obj("ok", true, "aspect", get(id)));
            }
            Bin.put("aspect", U.str(gone, "name"), List.of(dir().resolve(id + ".json")), U.obj("id", id));
            StoreChanges.touch(dir().resolve(id + ".json"));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
