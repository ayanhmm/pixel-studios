package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catalog → Templates → Movements (2026-11-30): one shared set of movements a rigged picture can do. A movement has a
 * name, a description and tags, and either an action the studio draws itself (talk, blink, nod, wave, walk, idle) or
 * steps: one or more of the drawing's named parts, each with one move (swing, nod, bob, pulse, spin, blink, glow, shake;
 * several steps can share a part, so a part can swing and pulse at once). A picture's Movements tab (image.moves) only
 * picks movements from here, each with its own speed, amount, when and note.
 *
 * <p>Built-in ones ship with the app; the owner's are user-data/catalog/movements/&lt;id&gt;.json. GET /movements;
 * POST /movements {id?, from?, name, description?, tags?, steps?, when?}; DELETE /movements/&lt;id&gt; (into Recently deleted).
 */
final class Movements {
    private Movements() {}

    static final List<String> ACTIONS = List.of("talk", "blink", "nod", "wave", "walk", "idle");
    /** What a movement (or a movable aspect) is for (2026-12-03, Ayan): drawn pictures with named parts, or 3D models. A
     *  picture is offered, and takes, only those of its own type; the built-in actions are done each type's own way. */
    static final List<String> TYPES = List.of("rigged-2d", "3d");
    static String typeOf(Map<String, Object> m) { return U.truthy(m, "type") ? U.str(m, "type") : "rigged-2d"; }
    /** A picture's type: "3d" with a model, "rigged-2d" with named parts, "" for any other: it does no movements. */
    static String pictureType(Map<String, Object> picture) { return U.truthy(picture, "model") ? "3d" : !U.list(picture.get("rig")).isEmpty() ? "rigged-2d" : ""; }
    private static String typeName(String type) { return type.equals("3d") ? "3D objects" : "drawn (2D) pictures"; }
    /** Why this movement can't be on a picture of this type, or null. */
    static String typeError(Map<String, Object> movement, String pictureType) {
        if (pictureType.isEmpty()) return "this picture isn't rigged (it has no named parts), so it does no movements";
        return typeOf(movement).equals(pictureType) ? null : "“" + U.str(movement, "name") + "” is a movement for " + typeName(typeOf(movement)) + ", and this picture is one of the " + typeName(pictureType);
    }
    private static Map<String, Object> typed(Map<String, Object> m) {
        Map<String, Object> o = new LinkedHashMap<>(m);
        o.put("type", typeOf(m));
        return o;
    }

    /** Once (2026-12-03, Ayan): movements of the other type are taken off pictures (they stay in the catalog). What was taken
     *  off, with its settings, is listed in settings/movement-types.json (the marker) and in the log. Under the lock. */
    static void splitTypes() {
        Path marker = Config.UD.resolve("settings").resolve("movement-types.json");
        if (Files.exists(marker)) return;
        List<Object> removed = new ArrayList<>();
        for (Map<String, Object> img : Store.IMAGES.values()) {
            boolean changed = takeOff(img, img, pictureType(img), "", removed);
            for (Map<String, Object> v : Variants.list(img)) changed |= takeOff(img, v, pictureType(v).isEmpty() ? pictureType(img) : pictureType(v), U.str(v, "name"), removed);
            if (changed) MediaStore.saveImage(img);
        }
        StoreFiles.writeJson(marker, U.obj("done", U.stamp(), "removed", removed));
        if (removed.isEmpty()) System.out.println("Movement types (2D and 3D): no picture had a movement of the other type.");
        else for (Object o : removed) { Map<String, Object> r = U.map(o); System.out.println("Movement types: took “" + U.str(r, "name") + "” off “" + U.str(r, "picture") + "”" + (U.truthy(r, "variant") ? " (variant “" + U.str(r, "variant") + "”)" : "") + "; it stays in the catalog."); }
        if (!removed.isEmpty()) MediaStore.writeIndex();
    }
    private static boolean takeOff(Map<String, Object> img, Map<String, Object> holder, String type, String variant, List<Object> removed) {
        if (!(holder.get("moves") instanceof Map)) return false;
        Map<String, Object> moves = U.map(holder.get("moves"));
        List<Object> keep = new ArrayList<>(), custom = U.list(moves.get("custom"));
        for (Object o : custom) {
            Map<String, Object> c = U.map(o), mv = c.containsKey("movement") ? get(U.str(c, "movement")) : null;
            if (!type.isEmpty() && (mv == null || typeOf(mv).equals(type))) { keep.add(o); continue; }   // (an unknown one is left)
            Map<String, Object> r = U.obj("picture", U.str(img, "name"), "id", U.str(img, "id"), "name", mv != null ? U.str(mv, "name") : U.str(c, "name"), "was", o);
            if (!variant.isEmpty()) r.put("variant", variant);
            removed.add(r);
        }
        if (keep.size() == custom.size()) return false;
        Map<String, Object> now = new LinkedHashMap<>(moves);
        if (keep.isEmpty()) now.remove("custom"); else now.put("custom", keep);
        if (U.map(now.get("moves")).isEmpty() && keep.isEmpty()) holder.remove("moves"); else holder.put("moves", now);
        return true;
    }
    static final List<String> KINDS = List.of("swing", "nod", "bob", "pulse", "spin", "blink", "glow", "shake", "keys", "show");
    /** show (2026-12-01): a part with positions (Movable aspects: eyes, brows, mouth…) shows one of them, the part's
     *  other positions hidden, for its duration (0.1–20 s, else 1.5): all the time for a movement that's always on,
     *  once for an action. {part: "mouth", kind: "show", position: "laugh", duration: 2}. */
    static final String POSITION_RE = "[a-z][a-z0-9]{0,15}";
    /** keys (2026-12-01): a step's own keyframes, for beats a fixed shape can't do (hold, wind-up, a fast strike, a
     *  settle): [{at: 0–1 of its cycle, deg?: turn -360–360, x?/y?: move -100–100 (% of the part's own box), ease?}],
     *  2 to 16, in order of at; its cycle is duration seconds (0.1–20, else 1.2), then speed. ease: how it goes on to the
     *  next key. */
    static final List<String> KEY_EASES = List.of("linear", "ease", "in", "out", "in-out", "snap", "back");
    static String keysError(Object v) {
        if (!(v instanceof List) || U.list(v).size() < 2 || U.list(v).size() > 16) return "keys is a list of 2 to 16 {at, deg?, x?, y?, ease?}";
        double last = -1;
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each key is {at, deg?, x?, y?, ease?}";
            Map<String, Object> k = U.map(o);
            for (String f : k.keySet()) if (!List.of("at", "deg", "x", "y", "ease", "swing", "twist").contains(f)) return "a key has at, deg, x, y and ease (and, for a 3D character, swing and twist)";
            if (!(k.get("at") instanceof Number a) || a.doubleValue() < 0 || a.doubleValue() > 1) return "a key's at is 0 to 1 (how far through its cycle)";
            if (a.doubleValue() <= last) return "keys go in order of at, each later than the one before";
            last = a.doubleValue();
            if (!TemplateNeeds.inRange(k.get("deg"), -360, 360) || (k.get("deg") != null && !(k.get("deg") instanceof Number))) return "a key's deg is -360 to 360";
            for (String f : List.of("swing", "twist")) if (k.get(f) != null && (!(k.get(f) instanceof Number) || !TemplateNeeds.inRange(k.get(f), -360, 360))) return "a key's " + f + " is -360 to 360";
            for (String f : List.of("x", "y")) if (k.get(f) != null && (!(k.get(f) instanceof Number) || !TemplateNeeds.inRange(k.get(f), -100, 100))) return "a key's " + f + " is -100 to 100 (% of the part)";
            if (k.get("ease") != null && !KEY_EASES.contains(U.str(k, "ease"))) return "a key's ease is one of " + KEY_EASES;
        }
        return null;
    }
    static final List<String> WHEN = List.of("always", "talking", "still");
    /** A part's name in drawings (its ps-… class): lower-case letters, numbers and -, e.g. head, tail, arm-l. */
    static final String PART_RE = "[a-z][a-z0-9-]{0,30}";

    /** speed (0.25 to 4) and amount (0 to 3) of a step or move, each optional; {@code hint} follows the message. */
    static String speedAmountError(Map<String, Object> x, String hint) {
        if (x.get("speed") != null && (!(x.get("speed") instanceof Number n) || n.doubleValue() < 0.25 || n.doubleValue() > 4)) return "speed is 0.25 to 4" + hint;
        if (x.get("amount") != null && (!(x.get("amount") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 3)) return "amount is 0 to 3" + hint;
        return null;
    }
    static final Map<String, Map<String, Object>> MINE = new LinkedHashMap<>();

    static Path dir() { return Config.UD.resolve("catalog").resolve("movements"); }

    private static Map<String, Object> step(String part, String kind, double amount, boolean mirror) {
        Map<String, Object> s = U.obj("part", part, "kind", kind);
        if (amount != 1) s.put("amount", amount);
        if (mirror) s.put("mirror", true);
        return s;
    }
    private static Map<String, Object> show(String part, String position, double duration) { return U.obj("part", part, "kind", "show", "position", position, "duration", duration); }
    private static Map<String, Object> builtin(String id, String name, String description, List<Object> tags, String action, List<Object> steps, String when) {
        Map<String, Object> m = U.obj("id", id, "name", name, "description", description, "tags", tags, "builtin", true);
        if (action != null) m.put("action", action);
        if (steps != null) m.put("steps", steps);
        if (when != null) m.put("when", when);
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

    /** The studio's own ready ones, and the installed add-ons' (2026-12-03: the 3D player's). */
    static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(BUILTIN);
        out.addAll(AddOns.movements());
        return out;
    }

    static void load() {
        MINE.clear();
        StoreLoader.loadDir(dir(), "id", MINE, "the movements");
    }

    /** A built-in movement with the owner's ways for kinds of picture added (kept in a file of its id). */
    static Map<String, Object> withOverlay(Map<String, Object> b) {
        Map<String, Object> ov = MINE.get(U.str(b, "id"));
        if (ov == null || U.list(ov.get("variants")).isEmpty()) return b;
        Map<String, Object> o = new LinkedHashMap<>(b);
        o.put("variants", ov.get("variants"));
        return o;
    }
    static boolean overlay(Map<String, Object> m) { return U.truthy(m, "overlay"); }

    static Map<String, Object> get(String id) {
        for (Map<String, Object> b : builtins()) if (U.str(b, "id").equals(id)) return withOverlay(b);
        Map<String, Object> m = MINE.get(id);
        return m == null || overlay(m) ? null : m;
    }

    /** Ways for kinds of picture: [{tags: [1–6], steps, when?}]: a picture tagged with all of a way's tags moves its way. */
    static String variantsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 8) return "variants must be a list of at most 8 {tags, steps, when?}";
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("tags", "steps", "when").contains(k)) return "a way has tags, steps and when";
            List<Object> tags = MediaDetails.tags(x.get("tags"));
            if (tags == null || tags.isEmpty() || tags.size() > 6) return "each way is for pictures with 1 to 6 tags (e.g. animal)";
            String bad = stepsError(x.get("steps"));
            if (bad != null) return "a way's " + bad;
            if (x.get("when") != null && !U.str(x, "when").isEmpty() && !WHEN.contains(U.str(x, "when"))) return "when is always, talking or still";
        }
        return null;
    }
    static List<Object> cleanVariants(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.map(o), c = U.obj("tags", MediaDetails.tags(x.get("tags")));
            List<Object> steps = new ArrayList<>();
            for (Object s : U.list(x.get("steps"))) steps.add(U.clean(U.map(s)));
            c.put("steps", steps);
            if (!U.str(x, "when").isEmpty()) c.put("when", U.str(x, "when"));
            out.add(c);
        }
        return out;
    }

    /** All movements, yours first (newest first), then the built-in ones. */
    static List<Object> list() {
        List<Map<String, Object>> mine = new ArrayList<>(MINE.values());
        mine.sort((a, b) -> U.str(b, "created").compareTo(U.str(a, "created")));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : mine) { if (overlay(m)) continue; Map<String, Object> o = typed(m); o.put("builtin", false); out.add(o); }
        for (Map<String, Object> b : builtins()) out.add(typed(withOverlay(b)));
        return out;
    }

    static String stepsError(Object v) {
        if (!(v instanceof List) || U.list(v).isEmpty() || U.list(v).size() > 24) return "steps must be a list of 1 to 24 {part, kind}";
        for (Object o : U.list(v)) {
            Map<String, Object> s = U.map(o);
            for (String k : s.keySet()) if (!List.of("name", "part", "kind", "amount", "speed", "mirror", "keys", "duration", "phase", "delay", "position", "axis", "once", "hold").contains(k)) return "a step has name, part, kind, position, amount, speed, mirror, keys, duration, phase and delay";
            if (s.containsKey("name") && (!(s.get("name") instanceof String n) || n.isBlank() || n.length() > 40)) return "a step's name is 1 to 40 characters (2026-12-08: steps can be named, like \"wind up\")";
            if (!U.str(s, "part").matches(PART_RE)) return "a step names one of the drawing's parts (e.g. head, tail, arm-l; whole = the whole picture)";
            if (!KINDS.contains(U.str(s, "kind"))) return "a step's kind is one of " + KINDS;
            if (U.str(s, "kind").equals("keys")) { String bad = keysError(s.get("keys")); if (bad != null) return bad; }
            else if (s.get("keys") != null) return "keys go with kind keys";
            if (U.str(s, "kind").equals("show") && !U.str(s, "position").matches(POSITION_RE)) return "a show step names the position it shows (e.g. mouth laugh, eyes happy, brows angry: the drawing's ps-<part>-<position>)";
            if (!U.str(s, "kind").equals("show") && s.get("position") != null) return "position goes with kind show";
            for (String[] r : new String[][]{{"duration", "0.1", "20"}, {"phase", "0", "1"}, {"delay", "0", "30"}})
                if (s.get(r[0]) != null && (!(s.get(r[0]) instanceof Number) || !TemplateNeeds.inRange(s.get(r[0]), Double.parseDouble(r[1]), Double.parseDouble(r[2])))) return "a step's " + r[0] + " is " + r[1] + " to " + r[2] + (r[0].equals("phase") ? " (how far behind in its cycle: 0.25 = a quarter)" : " s");
            String badSA = speedAmountError(s, "");
            if (badSA != null) return badSA;
            if (s.get("mirror") != null && !(s.get("mirror") instanceof Boolean)) return "mirror is true or false";
            String badT = turnError(s);
            if (badT != null) return badT;
        }
        return null;
    }
    /** (2026-12-09, Ayan: "rotate a character slowly around some axis") a whole character's turn: axis round (about its
     *  own up line: a 3D character really turns, a drawn one does a coin turn, squashed and mirrored, its side and back
     *  variants shown at the quarter turns), forward (tips forward or back: 3D only) or sideways (tips over to a side, or a
     *  drawn picture's plain turn), on a spin or keys step of the whole or body. once: a spin turns round one time; hold: keys
     *  play once and stay at their last key (turn to an angle and hold). */
    static final List<String> AXES = List.of("round", "forward", "sideways");
    static String turnError(Map<String, Object> s) {
        String kind = U.str(s, "kind"), part = U.str(s, "part");
        if (s.get("axis") != null) {
            if (!AXES.contains(U.str(s, "axis"))) return "a step's axis is one of " + AXES;
            if (!part.equals("whole") && !part.equals("body")) return "axis is for the whole character (part whole or body)";
            if (!kind.equals("spin") && !kind.equals("keys")) return "axis goes with a spin or keys step";
        }
        if (s.get("once") != null && (!(s.get("once") instanceof Boolean) || !kind.equals("spin"))) return "once (true or false) goes with a spin step: it turns round one time";
        if (s.get("hold") != null && (!(s.get("hold") instanceof Boolean) || !kind.equals("keys"))) return "hold (true or false) goes with a keys step: it stays at its last key";
        return null;
    }
    /** A drawn (2D) movement can't tip forward or back: it has no depth. */
    static String typeTurnError(Object steps, String type) {
        if (!"rigged-2d".equals(type) || !(steps instanceof List)) return null;
        for (Object o : U.list(steps)) if (o instanceof Map && "forward".equals(U.str(U.map(o), "axis"))) return "a drawn (2D) picture can't tip forward or back: use round (a coin turn) or sideways";
        return null;
    }

    /** Whether this part of a template, cast or element list names the movement: a character's moves, an action's move,
     *  an element's moves. */
    static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> x = U.map(m);
            if (id.equals(x.get("movement")) || id.equals(x.get("move"))) return true;
            if (x.get("moves") instanceof List<?> l && l.contains(id)) return true;
            for (Object v : x.values()) if (names(v, id)) return true;
        } else if (o instanceof List<?> l) for (Object v : l) if (names(v, id)) return true;
        return false;
    }

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("movements")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Api.Resp.ok(U.obj("movements", list()));
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            boolean isBuiltin = builtins().stream().anyMatch(b -> U.str(b, "id").equals(id));
            if (isBuiltin) {   // a built-in one: only its ways for kinds of picture (variants) can be set
                for (String k : body.keySet()) if (!List.of("id", "variants").contains(k)) return Api.Resp.err(400, "Built-in movements can't be changed, only given ways for kinds of picture (variants): duplicate it (send from) to change the rest.");
                String badV = variantsError(body.get("variants"));
                if (badV != null) return Api.Resp.err(400, badV);
                List<Object> vs = cleanVariants(body.get("variants"));
                if (vs.isEmpty()) { MINE.remove(id); Bin.put("movement", "Ways of “" + U.str(get(id), "name") + "”", List.of(dir().resolve(id + ".json")), U.obj("id", id)); StoreChanges.touch(dir().resolve(id + ".json")); }   // into Recently deleted (2026-12-02)
                else { Map<String, Object> ov = U.obj("id", id, "overlay", true, "variants", vs, "updated", U.stamp()); MINE.put(id, ov); StoreFiles.writeJson(dir().resolve(id + ".json"), ov); }
                return Api.Resp.ok(typed(get(id)));
            }
            Map<String, Object> mine = id.isEmpty() ? null : MINE.get(id);
            if (!id.isEmpty() && (mine == null || overlay(mine))) return Api.Resp.err(400, "No such movement.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? get(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Api.Resp.err(400, "No movement to start from: " + U.str(body, "from"));
            if (from != null && U.truthy(from, "action")) return Api.Resp.err(400, "“" + U.str(from, "name") + "” is drawn by the studio itself: it can't be copied. Make a new movement from parts instead.");
            Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("mv"), "created", U.stamp());
            String name = body.containsKey("name") ? U.str(body, "name").strip() : from != null ? U.str(from, "name") + " (mine)" : U.str(m, "name");
            if (name.isEmpty() || name.length() > 40) return Api.Resp.err(400, "Give the movement a name of at most 40 characters.");
            for (Map<String, Object> o : MINE.values()) if (!U.str(o, "id").equals(U.str(m, "id")) && U.str(o, "name").equalsIgnoreCase(name)) return Api.Resp.err(400, "There's already a movement called “" + name + "”.");
            for (Map<String, Object> o : builtins()) if (U.str(o, "name").equalsIgnoreCase(name)) return Api.Resp.err(400, "“" + name + "” is a built-in movement's name: pick another.");
            m.put("name", name);
            String type = body.containsKey("type") ? U.str(body, "type") : mine != null ? typeOf(mine) : from != null ? typeOf(from) : "rigged-2d";
            if (!TYPES.contains(type)) return Api.Resp.err(400, "type is one of " + TYPES + " (what the movement is for)");
            if (mine != null && !type.equals(typeOf(mine))) return Api.Resp.err(400, "A movement's type can't change: make a new one.");
            m.put("type", type);
            String desc = body.containsKey("description") ? U.str(body, "description").strip() : from != null ? U.str(from, "description") : U.str(m, "description");
            if (desc.length() > 300) return Api.Resp.err(400, "The description is at most 300 characters.");
            m.put("description", desc);
            Object tagsIn = body.containsKey("tags") ? body.get("tags") : from != null ? from.get("tags") : m.get("tags");
            List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
            if (tags == null) return Api.Resp.err(400, MediaDetails.TAGS_ERROR);
            m.put("tags", tags);
            Object steps = body.containsKey("steps") ? body.get("steps") : from != null ? from.get("steps") : m.get("steps");
            String bad = stepsError(steps);
            if (bad == null) bad = typeTurnError(steps, type);
            if (bad != null) return Api.Resp.err(400, bad);
            List<Object> clean = new ArrayList<>();
            for (Object o : U.list(steps)) clean.add(U.clean(U.map(o)));
            m.put("steps", clean);
            String when = body.containsKey("when") ? U.str(body, "when") : from != null ? U.str(from, "when") : U.str(m, "when");
            if (when.isEmpty()) when = "always";
            if (!WHEN.contains(when)) return Api.Resp.err(400, "when is always, talking or still");
            m.put("when", when);
            // plays once (2026-12-01): each step one cycle, from when it starts (else over and over)
            Object once = body.containsKey("once") ? body.get("once") : from != null ? from.get("once") : m.get("once");
            if (once != null && !(once instanceof Boolean)) return Api.Resp.err(400, "once is true or false");
            if (Boolean.TRUE.equals(once)) m.put("once", true); else m.remove("once");
            if (body.containsKey("variants")) {
                String badV = variantsError(body.get("variants"));
                if (badV != null) return Api.Resp.err(400, badV);
                List<Object> vs = cleanVariants(body.get("variants"));
                if (vs.isEmpty()) m.remove("variants"); else m.put("variants", vs);
            } else if (from != null && from.get("variants") != null) m.put("variants", from.get("variants"));
            m.put("updated", U.stamp());
            MINE.put(U.str(m, "id"), m);
            StoreFiles.writeJson(dir().resolve(U.str(m, "id") + ".json"), m);
            Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false);
            return Api.Resp.ok(o);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String id = p.get(1);
            if (builtins().stream().anyMatch(b -> U.str(b, "id").equals(id))) return Api.Resp.err(400, "Built-in movements can't be removed.");
            Map<String, Object> gone = MINE.get(id);
            if (gone == null) return Api.Resp.err(404, "No such movement.");
            List<String> users = new ArrayList<>();
            for (Map<String, Object> im : Store.IMAGES.values()) {
                for (Object c : U.list(U.map(im.get("moves")).get("custom"))) if (U.str(U.map(c), "movement").equals(id)) users.add(U.str(im, "name"));
                for (Map<String, Object> v : Variants.list(im))   // (code review 2026-12-08 #10) a variant's own movements too
                    for (Object c : U.list(U.map(v.get("moves")).get("custom"))) if (U.str(U.map(c), "movement").equals(id)) { users.add(U.str(im, "name") + " – " + U.str(v, "name")); break; }
            }
            // (code review 2026-12-02 #22) templates' casts and elements, projects' and videos' elements, scenes' own casts
            // and elements: a template using a deleted movement could no longer be saved
            for (Map<String, Object> t : Templates.MY_TEMPLATES.values()) if (names(t, id)) users.add("template “" + U.str(t, "name") + "”");
            for (Map<String, Object> pr : Store.PROJECTS.values()) if (names(pr.get("elements"), id)) users.add("project “" + U.str(pr, "name") + "”");
            for (Map<String, Object> r : Store.REELS.values()) {
                if (names(r.get("elements"), id)) users.add("video “" + U.str(r, "title") + "”");
                else for (Map<String, Object> c : U.maps(r.get("clips"))) if (names(c.get("cast"), id) || names(c.get("elements"), id)) { users.add("a scene of “" + U.str(r, "title") + "”"); break; }
            }
            if (!users.isEmpty()) return Api.Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
            MINE.remove(id);
            Bin.put("movement", U.str(gone, "name"), List.of(dir().resolve(id + ".json")), U.obj("id", id));
            StoreChanges.touch(dir().resolve(id + ".json"));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

}
