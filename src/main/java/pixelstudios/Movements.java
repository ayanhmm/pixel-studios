package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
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
    static final List<String> KINDS = List.of("swing", "nod", "bob", "pulse", "spin", "blink", "glow", "shake");
    static final List<String> WHEN = List.of("always", "talking", "still");
    static final Map<String, Map<String, Object>> MINE = new LinkedHashMap<>();

    static Path dir() { return Config.UD.resolve("catalog").resolve("movements"); }

    private static Map<String, Object> step(String part, String kind, double amount, boolean mirror) {
        Map<String, Object> s = U.obj("part", part, "kind", kind);
        if (amount != 1) s.put("amount", amount);
        if (mirror) s.put("mirror", true);
        return s;
    }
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
        builtin("m-glow", "Glow", "A part (ps-glow) fades softly in and out, like a light.", List.of("light"), null, List.of(step("glow", "glow", 1, false)), "always"),
        builtin("m-spin", "Spin", "A part (ps-spin) turns round and round, like a wheel or a fan.", List.of("machine"), null, List.of(step("spin", "spin", 1, false)), "always"));

    static void load() {
        MINE.clear();
        try {
            if (!Files.isDirectory(dir())) return;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.json")) {
                List<Path> fs = new ArrayList<>(); ds.forEach(fs::add); fs.sort(null);
                for (Path f : fs) { Map<String, Object> x = Store.readJson(f); if (x != null && U.truthy(x, "id")) MINE.put(U.str(x, "id"), U.clean(x)); }
            }
        } catch (IOException e) { System.err.println("Couldn't read the movements: " + e.getMessage()); }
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
        for (Map<String, Object> b : BUILTIN) if (U.str(b, "id").equals(id)) return withOverlay(b);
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
            List<Object> tags = Library.tags(x.get("tags"));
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
            Map<String, Object> x = U.map(o), c = U.obj("tags", Library.tags(x.get("tags")));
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
        for (Map<String, Object> m : mine) { if (overlay(m)) continue; Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false); out.add(o); }
        for (Map<String, Object> b : BUILTIN) out.add(withOverlay(b));
        return out;
    }

    static String stepsError(Object v) {
        if (!(v instanceof List) || U.list(v).isEmpty() || U.list(v).size() > 12) return "steps must be a list of 1 to 12 {part, kind}";
        for (Object o : U.list(v)) {
            Map<String, Object> s = U.map(o);
            for (String k : s.keySet()) if (!List.of("part", "kind", "amount", "speed", "mirror").contains(k)) return "a step has part, kind, amount, speed and mirror";
            if (!U.str(s, "part").matches("[a-z][a-z0-9-]{0,30}")) return "a step names one of the drawing's parts (e.g. head, tail, arm-l)";
            if (!KINDS.contains(U.str(s, "kind"))) return "a step's kind is one of " + KINDS;
            if (s.get("amount") != null && (!(s.get("amount") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 3)) return "amount is 0 to 3";
            if (s.get("speed") != null && (!(s.get("speed") instanceof Number n) || n.doubleValue() < 0.25 || n.doubleValue() > 4)) return "speed is 0.25 to 4";
            if (s.get("mirror") != null && !(s.get("mirror") instanceof Boolean)) return "mirror is true or false";
        }
        return null;
    }

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("movements")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Api.Resp.ok(U.obj("movements", list()));
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            boolean isBuiltin = BUILTIN.stream().anyMatch(b -> U.str(b, "id").equals(id));
            if (isBuiltin) {   // a built-in one: only its ways for kinds of picture (variants) can be set
                for (String k : body.keySet()) if (!List.of("id", "variants").contains(k)) return Api.Resp.err(400, "Built-in movements can't be changed, only given ways for kinds of picture (variants): duplicate it (send from) to change the rest.");
                String badV = variantsError(body.get("variants"));
                if (badV != null) return Api.Resp.err(400, badV);
                List<Object> vs = cleanVariants(body.get("variants"));
                if (vs.isEmpty()) { MINE.remove(id); Store.touch(dir().resolve(id + ".json")); try { Files.deleteIfExists(dir().resolve(id + ".json")); } catch (IOException ignored) { /* gone */ } }
                else { Map<String, Object> ov = U.obj("id", id, "overlay", true, "variants", vs, "updated", U.stamp()); MINE.put(id, ov); Store.writeJson(dir().resolve(id + ".json"), ov); }
                return Api.Resp.ok(get(id));
            }
            Map<String, Object> mine = id.isEmpty() ? null : MINE.get(id);
            if (!id.isEmpty() && (mine == null || overlay(mine))) return Api.Resp.err(400, "No such movement.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? get(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Api.Resp.err(400, "No movement to start from: " + U.str(body, "from"));
            if (from != null && U.truthy(from, "action")) return Api.Resp.err(400, "“" + U.str(from, "name") + "” is drawn by the studio itself: it can't be copied. Make a new movement from parts instead.");
            Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", "mv-" + U.hex(3), "created", U.stamp());
            String name = body.containsKey("name") ? U.str(body, "name").strip() : from != null ? U.str(from, "name") + " (mine)" : U.str(m, "name");
            if (name.isEmpty() || name.length() > 40) return Api.Resp.err(400, "Give the movement a name of at most 40 characters.");
            for (Map<String, Object> o : MINE.values()) if (!U.str(o, "id").equals(U.str(m, "id")) && U.str(o, "name").equalsIgnoreCase(name)) return Api.Resp.err(400, "There's already a movement called “" + name + "”.");
            for (Map<String, Object> o : BUILTIN) if (U.str(o, "name").equalsIgnoreCase(name)) return Api.Resp.err(400, "“" + name + "” is a built-in movement's name: pick another.");
            m.put("name", name);
            String desc = body.containsKey("description") ? U.str(body, "description").strip() : from != null ? U.str(from, "description") : U.str(m, "description");
            if (desc.length() > 300) return Api.Resp.err(400, "The description is at most 300 characters.");
            m.put("description", desc);
            Object tagsIn = body.containsKey("tags") ? body.get("tags") : from != null ? from.get("tags") : m.get("tags");
            List<Object> tags = Library.tags(tagsIn == null ? List.of() : tagsIn);
            if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
            m.put("tags", tags);
            Object steps = body.containsKey("steps") ? body.get("steps") : from != null ? from.get("steps") : m.get("steps");
            String bad = stepsError(steps);
            if (bad != null) return Api.Resp.err(400, bad);
            List<Object> clean = new ArrayList<>();
            for (Object o : U.list(steps)) clean.add(U.clean(U.map(o)));
            m.put("steps", clean);
            String when = body.containsKey("when") ? U.str(body, "when") : from != null ? U.str(from, "when") : U.str(m, "when");
            if (when.isEmpty()) when = "always";
            if (!WHEN.contains(when)) return Api.Resp.err(400, "when is always, talking or still");
            m.put("when", when);
            if (body.containsKey("variants")) {
                String badV = variantsError(body.get("variants"));
                if (badV != null) return Api.Resp.err(400, badV);
                List<Object> vs = cleanVariants(body.get("variants"));
                if (vs.isEmpty()) m.remove("variants"); else m.put("variants", vs);
            } else if (from != null && from.get("variants") != null) m.put("variants", from.get("variants"));
            m.put("updated", U.stamp());
            MINE.put(U.str(m, "id"), m);
            Store.writeJson(dir().resolve(U.str(m, "id") + ".json"), m);
            Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false);
            return Api.Resp.ok(o);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String id = p.get(1);
            if (BUILTIN.stream().anyMatch(b -> U.str(b, "id").equals(id))) return Api.Resp.err(400, "Built-in movements can't be removed.");
            Map<String, Object> gone = MINE.get(id);
            if (gone == null) return Api.Resp.err(404, "No such movement.");
            List<String> users = new ArrayList<>();
            for (Map<String, Object> im : Store.IMAGES.values())
                for (Object c : U.list(U.map(im.get("moves")).get("custom"))) if (U.str(U.map(c), "movement").equals(id)) users.add(U.str(im, "name"));
            if (!users.isEmpty()) return Api.Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
            MINE.remove(id);
            Bin.put("movement", U.str(gone, "name"), List.of(dir().resolve(id + ".json")), U.obj("id", id));
            Store.touch(dir().resolve(id + ".json"));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
