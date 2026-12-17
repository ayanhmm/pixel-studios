package pixelstudios.catalog;

import java.util.Collections;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;

/**
 * Catalog → Templates → Poses (2026-12-09, owner: "ready poses (sit, run, point, pray, fight stance) as one-click picks.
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

    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The owner's own, by id, as loaded. Read-only: changed with putMine and removeMine. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);

    public static void putMine(String id, Map<String, Object> entry) { own.put(id, entry); }

    /** What was there, or null. */
    public static Map<String, Object> removeMine(String id) { return own.remove(id); }

    public static Path dir() { return Config.ud().resolve("catalog").resolve("poses"); }

    /** A joint: the part held at these angles. */
    public static Map<String, Object> joint(String part, double deg) { return joint(part, deg, 0, 0); }
    public static Map<String, Object> joint(String part, double deg, double swing, double twist) {
        Map<String, Object> j = Util.obj(Keys.PART, part);
        if (deg != 0) j.put(Keys.DEG, deg);
        if (swing != 0) j.put(Keys.SWING, swing);
        if (twist != 0) j.put(Keys.TWIST, twist);
        return j;
    }
    public static Map<String, Object> moved(String part, double x, double y) {
        Map<String, Object> j = Util.obj(Keys.PART, part);
        if (x != 0) j.put(Keys.X, x);
        if (y != 0) j.put(Keys.Y, y);
        return j;
    }
    public static Map<String, Object> pose(String id, String name, String description, String type, List<Object> tags, List<Object> joints) {
        return Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.TYPE, type, Keys.TAGS, tags, Keys.BUILTIN, true, CatalogKeys.JOINTS, joints);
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
    public static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(BUILTIN);
        out.addAll(AddOnData.poses());
        return out;
    }

    public static void load() {
        own.clear();
        StoreLoader.loadDir(dir(), "id", own, "the poses");
    }

    public static Map<String, Object> get(String id) {
        for (Map<String, Object> b : builtins()) if (Util.str(b, Keys.ID).equals(id)) return b;
        return MINE.get(id);
    }

    /** Yours first (newest first), then the built-in ones. */
    public static List<Object> list() {
        List<Map<String, Object>> mine = new ArrayList<>(MINE.values());
        mine.sort((a, b) -> Util.str(b, Keys.CREATED).compareTo(Util.str(a, Keys.CREATED)));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : mine) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false); out.add(o); }
        out.addAll(builtins());
        return out;
    }

    /** Why this pose can't be on a picture of this type ("" = not rigged), or null. */
    public static String pickError(Object id, String pictureType) {
        if (!(id instanceof String s) || s.isEmpty()) return "pose is the id of one of Catalog → Templates → Poses";
        Map<String, Object> p = get(s);
        if (p == null) return "no pose '" + s + "' in Catalog → Templates → Poses";
        if (pictureType == null) return null;
        if (pictureType.isEmpty()) return "this picture isn't rigged (it has no named parts), so it takes no pose";
        return Movements.typeOf(p).equals(pictureType) ? null : "“" + Util.str(p, Keys.NAME) + "” is a pose for " + (pictureType.equals("3d") ? "drawn (2D) pictures" : "3D objects") + ", and this picture is one of the " + (pictureType.equals("3d") ? "3D characters" : "drawn (2D) pictures");
    }

    /** Whether this part of a picture, template, cast or scene holds the pose. */
    public static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) {
            if (id.equals(m.get(Keys.POSE))) return true;
            for (Object v : m.values()) if (names(v, id)) return true;
        } else if (o instanceof List<?> l) for (Object v : l) if (names(v, id)) return true;
        return false;
    }

}
