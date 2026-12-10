package pixelstudios.catalog;

import pixelstudios.addons.AddOnData;
import pixelstudios.store.TemplateData;
import pixelstudios.util.Ranges;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.file.Path;

/**
 * Catalog → Templates → Poses (2026-12-09, Ayan: "ready poses (sit, run, point, pray, fight stance) as one-click picks.
 * They're only joint angles, so they work on every jointed character"). A pose is a name, a description, tags, a type
 * (rigged-2d: drawn pictures with named parts; 3d: 3D characters, as for movements) and its joints:
 * [{part, deg?, swing?, twist?, x?, y?}], the angles each part is held at (the same fields and signs as a movement's
 * keys: deg turns in the picture's plane, + lifts arm-l outward and - lifts arm-r; swing and twist only for 3D; x and y
 * move it, % of the part).
 *
 * <p>A picture holds one as {@code moves.pose} (its Movements tab), a template's or scene's character as {@code pose}. The
 * players hold those parts there before any movement plays, so movements still play over a pose; parts a picture hasn't got
 * are skipped. Built-in ones ship with the studio (2D) and with the 3D player add-on (3D); the owner's are
 * user-data/catalog/poses/&lt;id&gt;.json. GET /poses; POST /poses {id?, from?, name, description?, tags?, type?, joints};
 * DELETE /poses/&lt;id&gt; (into Recently deleted).
 */
public final class Poses {
    private Poses() {}

    static final Map<String, Map<String, Object>> MINE = new LinkedHashMap<>();
    static final int MAX_JOINTS = 40;
    static final List<String> ANGLES = List.of("deg", "swing", "twist"), MOVES = List.of("x", "y");

    static Path dir() { return Config.UD.resolve("catalog").resolve("poses"); }

    /** A joint: the part held at these angles. */
    public static Map<String, Object> joint(String part, double deg) { return joint(part, deg, 0, 0); }
    public static Map<String, Object> joint(String part, double deg, double swing, double twist) {
        Map<String, Object> j = U.obj("part", part);
        if (deg != 0) j.put("deg", deg);
        if (swing != 0) j.put("swing", swing);
        if (twist != 0) j.put("twist", twist);
        return j;
    }
    public static Map<String, Object> moved(String part, double x, double y) {
        Map<String, Object> j = U.obj("part", part);
        if (x != 0) j.put("x", x);
        if (y != 0) j.put("y", y);
        return j;
    }
    public static Map<String, Object> pose(String id, String name, String description, String type, List<Object> tags, List<Object> joints) {
        return U.obj("id", id, "name", name, "description", description, "type", type, "tags", tags, "builtin", true, "joints", joints);
    }

    /** The studio's own, for drawn (2D) jointed characters seen from the front: arms and legs hang from shoulders and hips
     *  (ps-arm-*, ps-forearm-* inside its arm, ps-leg-*, ps-shin-*), as the drawing desk draws them. */
    static final List<Map<String, Object>> BUILTIN = List.of(
        pose("pose-sit", "Sit", "Sits cross-legged: lowered, knees out, feet in, hands resting on the knees.", "rigged-2d", List.of("rest", "sit"),
            List.of(moved("whole", 0, 12), joint("leg-l", 38), joint("leg-r", -38), joint("shin-l", -70), joint("shin-r", 70),
                joint("arm-l", 22), joint("arm-r", -22), joint("forearm-l", -18), joint("forearm-r", 18))),
        pose("pose-run", "Run", "Mid-stride: elbows bent, one knee up, the other leg pushing off.", "rigged-2d", List.of("action", "run"),
            List.of(joint("arm-l", 28), joint("forearm-l", -95), joint("arm-r", -34), joint("forearm-r", 80),
                joint("leg-l", -14), joint("shin-l", 48), joint("leg-r", 16), joint("shin-r", -8), moved("whole", 0, -3))),
        pose("pose-point", "Point", "The arm on the screen's right points straight out.", "rigged-2d", List.of("gesture", "point"),
            List.of(joint("arm-r", -88), joint("forearm-r", -4))),
        pose("pose-pray", "Pray", "Hands joined in front of the chest, head bowed a little.", "rigged-2d", List.of("gesture", "pray"),
            List.of(joint("arm-l", -22), joint("forearm-l", -118), joint("arm-r", 22), joint("forearm-r", 118), moved("head", 0, 3))),
        pose("pose-fight", "Fight stance", "Feet apart, fists up guarding the face.", "rigged-2d", List.of("action", "fight"),
            List.of(joint("arm-l", 24), joint("forearm-l", -140), joint("arm-r", -24), joint("forearm-r", 140),
                joint("leg-l", 14), joint("leg-r", -14), moved("whole", 0, 3))),
        pose("pose-arms-up", "Arms up", "Both arms thrown up: joy, victory.", "rigged-2d", List.of("gesture", "happy"),
            List.of(joint("arm-l", 155), joint("arm-r", -155), joint("forearm-l", 10), joint("forearm-r", -10))),
        pose("pose-hands-on-hips", "Hands on hips", "Elbows out, hands on the hips: confident, waiting, telling off.", "rigged-2d", List.of("rest", "attitude"),
            List.of(joint("arm-l", 42), joint("forearm-l", -105), joint("arm-r", -42), joint("forearm-r", 105))));

    /** The studio's own and the installed add-ons' (the 3D player's). */
    static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(BUILTIN);
        out.addAll(AddOnData.poses());
        return out;
    }

    public static void load() {
        MINE.clear();
        StoreLoader.loadDir(dir(), "id", MINE, "the poses");
    }

    static Map<String, Object> get(String id) {
        for (Map<String, Object> b : builtins()) if (U.str(b, "id").equals(id)) return b;
        return MINE.get(id);
    }

    /** Yours first (newest first), then the built-in ones. */
    public static List<Object> list() {
        List<Map<String, Object>> mine = new ArrayList<>(MINE.values());
        mine.sort((a, b) -> U.str(b, "created").compareTo(U.str(a, "created")));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : mine) { Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false); out.add(o); }
        out.addAll(builtins());
        return out;
    }

    static String jointsError(Object v, String type) {
        if (!(v instanceof List) || U.list(v).isEmpty() || U.list(v).size() > MAX_JOINTS) return "joints is a list of 1 to " + MAX_JOINTS + " {part, deg?, swing?, twist?, x?, y?}";
        Set<String> seen = new HashSet<>();
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each joint is {part, deg?, swing?, twist?, x?, y?}";
            Map<String, Object> j = U.map(o);
            for (String k : j.keySet()) if (!List.of("part", "deg", "swing", "twist", "x", "y").contains(k)) return "a joint has part, deg, swing, twist, x and y";
            if (!U.str(j, "part").matches(Movements.PART_RE)) return "a joint names one of the drawing's parts (e.g. arm-l, forearm-r, head; whole = the whole picture)";
            if (!seen.add(U.str(j, "part"))) return "the part " + U.str(j, "part") + " is held twice: one joint per part";
            for (String f : ANGLES) if (j.get(f) != null && (!(j.get(f) instanceof Number) || !Ranges.inRange(j.get(f), -360, 360))) return "a joint's " + f + " is -360 to 360";
            for (String f : MOVES) if (j.get(f) != null && (!(j.get(f) instanceof Number) || !Ranges.inRange(j.get(f), -100, 100))) return "a joint's " + f + " is -100 to 100 (% of the part)";
            if (!type.equals("3d") && (j.get("swing") != null || j.get("twist") != null)) return "swing and twist are for 3D objects' poses; a drawn picture's parts only turn (deg) and move (x, y)";
        }
        return null;
    }

    /** Why this pose can't be on a picture of this type ("" = not rigged), or null. */
    public static String pickError(Object id, String pictureType) {
        if (!(id instanceof String s) || s.isEmpty()) return "pose is the id of one of Catalog → Templates → Poses";
        Map<String, Object> p = get(s);
        if (p == null) return "no pose '" + s + "' in Catalog → Templates → Poses";
        if (pictureType == null) return null;
        if (pictureType.isEmpty()) return "this picture isn't rigged (it has no named parts), so it takes no pose";
        return Movements.typeOf(p).equals(pictureType) ? null : "“" + U.str(p, "name") + "” is a pose for " + (pictureType.equals("3d") ? "drawn (2D) pictures" : "3D objects") + ", and this picture is one of the " + (pictureType.equals("3d") ? "3D characters" : "drawn (2D) pictures");
    }

    /** Whether this part of a picture, template, cast or scene holds the pose. */
    static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) {
            if (id.equals(m.get("pose"))) return true;
            for (Object v : m.values()) if (names(v, id)) return true;
        } else if (o instanceof List<?> l) for (Object v : l) if (names(v, id)) return true;
        return false;
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("poses")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Resp.ok(U.obj("poses", list()));
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            if (builtins().stream().anyMatch(b -> U.str(b, "id").equals(id))) return Resp.err(400, "Built-in poses can't be changed: duplicate it (send from) to change it.");
            Map<String, Object> mine = id.isEmpty() ? null : MINE.get(id);
            if (!id.isEmpty() && mine == null) return Resp.err(400, "No such pose.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? get(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Resp.err(400, "No pose to start from: " + U.str(body, "from"));
            for (String k : body.keySet()) if (!List.of("id", "from", "name", "description", "tags", "type", "joints").contains(k)) return Resp.err(400, "A pose has name, description, tags, type and joints.");
            Map<String, Object> m = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("ps"), "created", U.stamp());
            String name = body.containsKey("name") ? U.str(body, "name").strip() : from != null ? U.str(from, "name") + " (mine)" : U.str(m, "name");
            if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give the pose a name of at most 40 characters.");
            for (Object o : list()) { Map<String, Object> x = U.map(o); if (!U.str(x, "id").equals(U.str(m, "id")) && U.str(x, "name").equalsIgnoreCase(name)) return Resp.err(400, "There's already a pose called “" + name + "”."); }
            m.put("name", name);
            String type = body.containsKey("type") ? U.str(body, "type") : mine != null ? Movements.typeOf(mine) : from != null ? Movements.typeOf(from) : "rigged-2d";
            if (!Movements.TYPES.contains(type)) return Resp.err(400, "type is one of " + Movements.TYPES + " (what the pose is for)");
            if (mine != null && !type.equals(Movements.typeOf(mine))) return Resp.err(400, "A pose's type can't change: make a new one.");
            m.put("type", type);
            String desc = body.containsKey("description") ? U.str(body, "description").strip() : from != null ? U.str(from, "description") : U.str(m, "description");
            if (desc.length() > 300) return Resp.err(400, "The description is at most 300 characters.");
            m.put("description", desc);
            Object tagsIn = body.containsKey("tags") ? body.get("tags") : from != null ? from.get("tags") : m.get("tags");
            List<Object> tags = MediaDetails.tags(tagsIn == null ? List.of() : tagsIn);
            if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
            m.put("tags", tags);
            Object joints = body.containsKey("joints") ? body.get("joints") : from != null ? from.get("joints") : m.get("joints");
            String bad = jointsError(joints, type);
            if (bad != null) return Resp.err(400, bad);
            List<Object> clean = new ArrayList<>();
            for (Object o : U.list(joints)) clean.add(U.clean(U.map(o)));
            m.put("joints", clean);
            m.put("updated", U.stamp());
            MINE.put(U.str(m, "id"), m);
            StoreFiles.writeJson(dir().resolve(U.str(m, "id") + ".json"), m);
            Map<String, Object> o = new LinkedHashMap<>(m); o.put("builtin", false);
            return Resp.ok(o);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String id = p.get(1);
            if (builtins().stream().anyMatch(b -> U.str(b, "id").equals(id))) return Resp.err(400, "Built-in poses can't be removed.");
            Map<String, Object> gone = MINE.get(id);
            if (gone == null) return Resp.err(404, "No such pose.");
            List<String> users = new ArrayList<>();
            for (Map<String, Object> im : Store.IMAGES.values()) {
                if (names(im.get("moves"), id)) users.add(U.str(im, "name"));
                else for (Map<String, Object> v : Variants.list(im)) if (names(v.get("moves"), id)) { users.add(U.str(im, "name") + " – " + U.str(v, "name")); break; }
            }
            for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (names(t, id)) users.add("template “" + U.str(t, "name") + "”");
            for (Map<String, Object> r : Store.REELS.values())
                for (Map<String, Object> c : U.maps(r.get("clips"))) if (names(c.get("cast"), id)) { users.add("a scene of “" + U.str(r, "title") + "”"); break; }
            if (!users.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
            MINE.remove(id);
            Bin.put("pose", U.str(gone, "name"), List.of(dir().resolve(id + ".json")), U.obj("id", id));
            StoreChanges.touch(dir().resolve(id + ".json"));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
