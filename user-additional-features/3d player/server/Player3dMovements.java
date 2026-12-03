package pixelstudios;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The movements the 3D player brings (2026-12-03, Ayan): ready ones that only a 3D body can do. They sit in Catalog →
 * Templates → Movements beside the studio's own while this add-on is installed, and are offered only to pictures that have
 * every part they move (so to 3D characters: the parts {@code body}, fingers, toes and the face shapes {@code f-…}).
 *
 * <p>Parts and signs: "-l" is on the screen's left, as everywhere. {@code body} turns the whole character (deg: 90 faces
 * the screen's right, -90 its left; x and y move it). In keys, {@code deg} turns in the picture's plane (for body: round;
 * for a finger or toe: curl; for a face shape: how much, 0 to 100), {@code swing} turns forward (-) and back (+).
 */
final class Player3dMovements {
    private Player3dMovements() {}

    private static List<Object> keys(String field, double... atValue) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i + 1 < atValue.length; i += 2) out.add(U.obj("at", atValue[i], field, atValue[i + 1]));
        return out;
    }
    private static Map<String, Object> k(String part, double duration, String field, double... atValue) {
        return U.obj("part", part, "kind", "keys", "duration", duration, "keys", keys(field, atValue));
    }
    private static Map<String, Object> hold(String part, String field, double value) { return k(part, 2, field, 0, value, 1, value); }
    /** The body turned to a side while it bobs (y: percent of its height, up is negative). */
    private static Map<String, Object> turned(double deg, double duration, double bob) {
        List<Object> out = new ArrayList<>();
        double[] at = {0, 0.25, 0.5, 0.75, 1};
        for (int i = 0; i < at.length; i++) out.add(U.obj("at", at[i], "deg", deg, "y", i % 2 == 1 ? -bob : 0));
        return U.obj("part", "body", "kind", "keys", "duration", duration, "keys", out);
    }
    private static Map<String, Object> m(String id, String name, String description, String when, boolean once, List<Object> steps) {
        Map<String, Object> m = U.obj("id", id, "name", name, "description", description, "tags", List.of("3d"), "type", "3d", "builtin", true, "steps", steps, "when", when);
        if (once) m.put("once", true);
        return m;
    }

    private static List<Object> walk(double side) {
        return List.of(turned(side, 1, 1.2),
            k("leg-l", 1, "swing", 0, -28, 0.5, 28, 1, -28), k("leg-r", 1, "swing", 0, 28, 0.5, -28, 1, 28),
            k("shin-l", 1, "swing", 0, 6, 0.5, 6, 0.75, 52, 1, 6), k("shin-r", 1, "swing", 0, 6, 0.25, 52, 0.5, 6, 1, 6),
            k("arm-l", 1, "swing", 0, 24, 0.5, -24, 1, 24), k("arm-r", 1, "swing", 0, -24, 0.5, 24, 1, -24),
            hold("forearm-l", "swing", -18), hold("forearm-r", "swing", -18));
    }
    private static List<Object> run(double side) {
        return List.of(turned(side, 0.62, 3.5),
            k("leg-l", 0.62, "swing", 0, -48, 0.5, 38, 1, -48), k("leg-r", 0.62, "swing", 0, 38, 0.5, -48, 1, 38),
            k("shin-l", 0.62, "swing", 0, 20, 0.5, 30, 0.75, 105, 1, 20), k("shin-r", 0.62, "swing", 0, 30, 0.25, 105, 0.5, 20, 1, 30),
            k("arm-l", 0.62, "swing", 0, 45, 0.5, -45, 1, 45), k("arm-r", 0.62, "swing", 0, -45, 0.5, 45, 1, -45),
            hold("forearm-l", "swing", -80), hold("forearm-r", "swing", -80), hold("spine", "swing", 10), hold("fingers-l", "deg", 48), hold("fingers-r", "deg", 48));
    }
    private static List<Object> fingers(String side, double thumb, double index, double rest) {
        return List.of(hold("thumb-" + side, "deg", thumb), hold("index-" + side, "deg", index),
            hold("middle-" + side, "deg", rest), hold("ring-" + side, "deg", rest), hold("pinky-" + side, "deg", rest));
    }

    private static Map<String, Object> part(String id, String name, String description, String pivot) {
        return U.obj("id", id, "name", name, "description", description, "tags", List.of("character"), "pivot", pivot, "type", "3d", "builtin", true);
    }
    private static final List<String> FACE_BOTH = List.of("eye-closure", "eye-opened-up", "eye-slit", "eyebrows-down", "eyebrows-extern-up", "eyebrows-inner-up", "eyebrows-up", "nose-dilatation", "nose-elevation");
    private static final List<String> FACE_ONE = List.of("mouth-compression", "mouth-corner-puller", "mouth-depression", "mouth-depression-retraction", "mouth-elevation", "mouth-eversion", "mouth-open", "mouth-parling",
            "mouth-part-later", "mouth-protusion", "mouth-pursing", "mouth-retraction", "mouth-upward-retraction", "neck-platysma", "nose-compression", "nose-depression");

    /** The parts only a 3D body has (Catalog → Templates → Movable aspects): the whole body, hands, feet, fingers, toes and every face shape. */
    static List<Map<String, Object>> aspects() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(part("body", "Body (3D, turns round)", "The whole 3D character: turned round (deg), tipped (swing) or moved (x, y).", "bottom"));
        for (String s : List.of("l", "r")) {
            String side = s.equals("l") ? "left of the screen" : "right of the screen";
            out.add(part("hand-" + s, "Hand, " + side + " (3D)", "Turns at the wrist.", "top"));
            out.add(part("foot-" + s, "Foot, " + side + " (3D)", "Turns at the ankle.", "top"));
            out.add(part("fingers-" + s, "All fingers, " + side + " (3D)", "Every finger of that hand curls (deg).", "top"));
            for (String f : List.of("thumb", "index", "middle", "ring", "pinky")) out.add(part(f + "-" + s, Character.toUpperCase(f.charAt(0)) + f.substring(1) + " finger, " + side + " (3D)", "Curls (deg).", "top"));
            out.add(part("toes-" + s, "All toes, " + side + " (3D)", "Every toe of that foot curls (deg).", "top"));
            for (int i = 1; i <= 5; i++) out.add(part("toe" + i + "-" + s, "Toe " + i + ", " + side + " (3D)", "Curls (deg); toe 1 is the big one.", "top"));
        }
        for (String f : FACE_BOTH) for (String s : List.of("l", "r")) out.add(part("f-" + f + "-" + s, "Face: " + f.replace('-', ' ') + ", " + (s.equals("l") ? "left" : "right") + " of the screen (3D)", "A face shape, 0 to 100.", "centre"));
        for (String f : FACE_ONE) out.add(part(("f-" + f), "Face: " + f.replace('-', ' ') + " (3D)", "A face shape, 0 to 100.", "centre"));
        return out;
    }

    static List<Map<String, Object>> all() {
        List<Object> point = new ArrayList<>(fingers("r", 35, 0, 82));
        point.add(k("arm-r", 2, "deg", 0, -62, 1, -62));
        point.add(hold("arm-r", "swing", -35));
        return List.of(
            m("m3d-walk-right", "Walk, side view (to the right)", "3D: turns side on, facing right, and walks with bending knees and swinging arms. In a walk-in scene or a cast member's way in, it walks side on while it comes in, then faces the front.", "always", false, walk(90)),
            m("m3d-walk-left", "Walk, side view (to the left)", "3D: turns side on, facing left, and walks.", "always", false, walk(-90)),
            m("m3d-run-right", "Run, side view (to the right)", "3D: runs side on, facing right, leaning a little forward.", "always", false, run(90)),
            m("m3d-run-left", "Run, side view (to the left)", "3D: runs side on, facing left.", "always", false, run(-90)),
            m("m3d-side-right", "Stand side on, facing right", "3D: a side view, facing the screen's right.", "always", false, List.of(hold("body", "deg", 90))),
            m("m3d-side-left", "Stand side on, facing left", "3D: a side view, facing the screen's left.", "always", false, List.of(hold("body", "deg", -90))),
            m("m3d-turn-right", "Three-quarter, facing right", "3D: half turned to the screen's right: talking to someone there while still seen.", "always", false, List.of(hold("body", "deg", 38))),
            m("m3d-turn-left", "Three-quarter, facing left", "3D: half turned to the screen's left.", "always", false, List.of(hold("body", "deg", -38))),
            m("m3d-turn-around", "Turn all the way round", "3D: one full turn on the spot.", "always", true, List.of(k("body", 2.4, "deg", 0, 0, 1, 360))),
            m("m3d-bow", "Bow", "3D: bends forward from the waist, holds a moment and comes up.", "always", true,
                List.of(k("spine", 2.4, "swing", 0, 0, 0.3, 42, 0.7, 42, 1, 0), k("head", 2.4, "swing", 0, 0, 0.3, 14, 0.7, 14, 1, 0))),
            m("m3d-cheer", "Cheer, both arms up", "3D: both arms thrown up and pumping: joy, victory.", "always", false,
                List.of(k("arm-l", 0.7, "deg", 0, 128, 0.5, 148, 1, 128), k("arm-r", 0.7, "deg", 0, -128, 0.5, -148, 1, -128), k("body", 0.7, "y", 0, 0, 0.5, -2, 1, 0))),
            m("m3d-jump", "Jump", "3D: crouches, jumps and lands.", "always", true,
                List.of(k("body", 1.2, "y", 0, 0, 0.22, 4, 0.52, -13, 0.8, 4, 1, 0), k("leg-l", 1.2, "swing", 0, 0, 0.22, -28, 0.52, -6, 0.8, -28, 1, 0),
                    k("leg-r", 1.2, "swing", 0, 0, 0.22, -28, 0.52, -6, 0.8, -28, 1, 0), k("shin-l", 1.2, "swing", 0, 0, 0.22, 52, 0.52, 12, 0.8, 52, 1, 0),
                    k("shin-r", 1.2, "swing", 0, 0, 0.22, 52, 0.52, 12, 0.8, 52, 1, 0), k("arm-l", 1.2, "deg", 0, 0, 0.52, 95, 1, 0), k("arm-r", 1.2, "deg", 0, 0, 0.52, -95, 1, 0))),
            m("m3d-sit", "Sit", "3D: sits (thighs forward, knees bent), lowered to a seat's height. Draw the seat behind, or turn it three-quarter to see it better.", "always", false,
                List.of(hold("body", "y", 21), hold("leg-l", "swing", -86), hold("leg-r", "swing", -86), hold("shin-l", "swing", 86), hold("shin-r", "swing", 86))),
            m("m3d-fist", "Make fists", "3D: both hands closed.", "always", false, List.of(hold("fingers-l", "deg", 82), hold("fingers-r", "deg", 82))),
            m("m3d-point", "Point (one arm out)", "3D: the arm on the screen's right goes out and the index finger points.", "always", false, point),
            m("m3d-wiggle-fingers", "Wiggle fingers", "3D: the fingers move one after another.", "always", false,
                List.of(U.obj("part", "index-l", "kind", "swing", "amount", 2.4), U.obj("part", "middle-l", "kind", "swing", "amount", 2.4, "phase", 0.2), U.obj("part", "ring-l", "kind", "swing", "amount", 2.4, "phase", 0.4), U.obj("part", "pinky-l", "kind", "swing", "amount", 2.4, "phase", 0.6),
                    U.obj("part", "index-r", "kind", "swing", "amount", 2.4), U.obj("part", "middle-r", "kind", "swing", "amount", 2.4, "phase", 0.2), U.obj("part", "ring-r", "kind", "swing", "amount", 2.4, "phase", 0.4), U.obj("part", "pinky-r", "kind", "swing", "amount", 2.4, "phase", 0.6))),
            m("m3d-wiggle-toes", "Wiggle toes", "3D: the toes curl and stretch (bare feet).", "always", false, List.of(U.obj("part", "toes-l", "kind", "swing", "amount", 3), U.obj("part", "toes-r", "kind", "swing", "amount", 3, "phase", 0.5))),
            m("m3d-wink", "Wink", "3D face: one eye shuts for a moment.", "always", true, List.of(k("f-eye-closure-r", 0.9, "deg", 0, 0, 0.25, 100, 0.65, 100, 1, 0))),
            m("m3d-brow", "Raise one eyebrow", "3D face: one eyebrow goes up: doubt, a question.", "always", false, List.of(hold("f-eyebrows-up-r", "deg", 100), hold("f-eyebrows-extern-up-r", "deg", 100))),
            m("m3d-obj-spin", "Spin round (3D)", "3D: turns round on the spot, over and over: a thing shown from every side.", "always", false, List.of(U.obj("part", "whole", "kind", "spin"))),
            m("m3d-obj-bob", "Bob up and down (3D)", "3D: the whole model rises and settles: floating, hovering.", "always", false, List.of(U.obj("part", "whole", "kind", "bob"))),
            m("m3d-obj-pulse", "Pulse (3D)", "3D: the whole model swells a little and back.", "always", false, List.of(U.obj("part", "whole", "kind", "pulse"))),
            m("m3d-obj-shake", "Shake (3D)", "3D: the whole model trembles side to side.", "always", false, List.of(U.obj("part", "whole", "kind", "shake"))),
            m("m3d-pout", "Pout", "3D face: lips pushed out.", "always", false, List.of(hold("f-mouth-pursing", "deg", 75))));
    }
}
