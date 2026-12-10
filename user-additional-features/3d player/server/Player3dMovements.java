package pixelstudios;

import pixelstudios.util.U;
import java.util.function.DoubleUnaryOperator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
    static Map<String, Object> m(String id, String name, String description, String when, boolean once, List<Object> steps) {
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

    // (2026-12-03) arm poses, as {arm turn, swing, twist, forearm turn, swing, twist, hand turn, swing, twist} for the arm on the
    // screen's right; worked out on a built character so the wrist lands where the pose needs it. The left arm mirrors it.
    private static final double[] REST = {0, 0, 0, 0, 0, 0, 0, 0, 0},
            NAMASTE = {6, 8, -24, 21, -22, -42, -32, -49, -20}, CLAP_OPEN = {6, 0, -10, 26, -54, 2, -10, -11, -19}, CLAP_SHUT = {16, 1, -23, -4, -22, -42, -21, -27, 17},
            THINK = {32, -41, 0, 70, -30, -30, 15, 2, 7}, THINK_REST = {15, 13, -53, 26, 6, -28, 2, 12, -19}, ON_HIP = {-20, 34, -22, 56, -34, 24, -16, -12, 4},
            SALUTE = {-45, -96, -26, 14, -48, -41, 11, -11, 2}, SHRUG = {4, 26, -36, -30, -111, 58, 16, -23, 18}, TALK_A = {-8, -31, 46, 84, -12, 18, 0, -5, -12},
            TALK_B = {-2, 11, -13, 10, -97, 33, -15, -26, 25}, RAISED = {-38, -136, -42, -9, 17, -42, -2, 4, 19}, GUARD = {15, -17, -18, 11, -58, -32, -12, -9, 2},
            PUNCH = {13, -47, -50, -19, 20, -8, -18, 30, -13};
    /** One arm (side "r" or "l") going through poses at moments of its cycle: at[i] with poses[i]. */
    private static List<Object> arm(String side, double duration, double[] at, double[]... poses) {
        List<Object> out = new ArrayList<>();
        String[] parts = {"arm-", "forearm-", "hand-"};
        double flip = side.equals("l") ? -1 : 1;
        for (int j = 0; j < 3; j++) {
            List<Object> keys = new ArrayList<>();
            for (int i = 0; i < at.length; i++) keys.add(U.obj("at", at[i], "deg", flip * poses[i][j * 3], "swing", poses[i][j * 3 + 1], "twist", flip * poses[i][j * 3 + 2]));
            out.add(U.obj("part", parts[j] + side, "kind", "keys", "duration", duration, "keys", keys));
        }
        return out;
    }
    private static List<Object> held(String side, double[] pose) { return arm(side, 2, new double[]{0, 1}, pose, pose); }
    /** A step started a part of its cycle late. */
    private static Map<String, Object> late(Map<String, Object> step, double phase) { Map<String, Object> s = new LinkedHashMap<>(step); s.put("phase", phase); return s; }
    private static List<Object> late(List<Object> steps, double phase) { return steps.stream().<Object>map(x -> late(U.map(x), phase)).toList(); }
    /** An expression: the model's own shape for it, and (a built character) its small face shapes on top, which read much better. A
     *  name ending in * is both sides. */
    private static List<Object> face(String position, Object... shapes) {
        List<Object> out = new ArrayList<>(List.of(U.obj("part", "mouth", "kind", "show", "position", position, "duration", 2.5)));
        for (int i = 0; i + 1 < shapes.length; i += 2) {
            String n = (String) shapes[i];
            double v = (Integer) shapes[i + 1];
            if (n.endsWith("*")) for (String side : List.of("l", "r")) out.add(hold("f-" + n.substring(0, n.length() - 1) + "-" + side, "deg", v));
            else out.add(hold("f-" + n, "deg", v));
        }
        return out;
    }
    private static List<Object> steps(Object... lists) {
        List<Object> out = new ArrayList<>();
        for (Object o : lists) if (o instanceof List<?> l) out.addAll(l); else out.add(o);
        return out;
    }

    /** A part going through one seamless cycle: each field is a wave of u (0 to 1, a whole number of waves in it, so the end is
     *  the start), taken at twelve even keys with straight lines between them: it never pauses at a key. */
    private static Map<String, Object> cycle(String part, double duration, Object... fieldThenWave) {
        List<Object> keys = new ArrayList<>();
        for (int i = 0; i <= 12; i++) {
            Map<String, Object> key = U.obj("at", Math.round(i / 12.0 * 10000) / 10000.0);
            for (int f = 0; f + 1 < fieldThenWave.length; f += 2) {
                double v = ((DoubleUnaryOperator) fieldThenWave[f + 1]).applyAsDouble((i % 12) / 12.0);
                key.put((String) fieldThenWave[f], Math.round(v * 100) / 100.0);
            }
            key.put("ease", "linear");
            keys.add(key);
        }
        return U.obj("part", part, "kind", "keys", "duration", duration, "keys", keys);
    }
    private static DoubleUnaryOperator w(DoubleUnaryOperator f) { return f; }
    private static double sin(double u) { return Math.sin(2 * Math.PI * u); }
    private static double cos(double u) { return Math.cos(2 * Math.PI * u); }
    /** One stride of each leg. u 0: the left leg of the screen passes the standing right one, going forward; 0.25: it is furthest
     *  forward; 0.5: the right one passes; 0.75: the right one is furthest forward. */
    private static List<Object> prettyWalk() {
        double t = 1.2;
        List<Object> out = new ArrayList<>();
        out.add(cycle("body", t, "x", w(u -> 1.3 * cos(u)), "y", w(u -> 0.7 - 0.8 * cos(2 * u))));   // over the standing leg; highest as the other passes, down as the feet part
        out.add(cycle("pelvis", t, "deg", w(u -> 9 * cos(u))));
        out.add(cycle("spine", t, "deg", w(u -> -4 * cos(u)), "twist", w(u -> 6 * sin(u))));
        out.add(cycle("head", t, "deg", w(u -> 3.5 * cos(u)), "twist", w(u -> -5 * sin(u))));
        for (String side : List.of("l", "r")) {
            double half = side.equals("l") ? 0 : 0.5, in = side.equals("l") ? -1 : 1;
            DoubleUnaryOperator thigh = u -> -19 * sin(u + half) - 2, knee = u -> 4 + 46 * Math.pow(Math.max(0, cos(u + half)), 2);
            out.add(cycle("leg-" + side, t, "swing", thigh, "deg", w(u -> in * (3 + 2.5 * Math.max(0, sin(u + half))))));   // each foot lands in front of the other
            out.add(cycle("shin-" + side, t, "swing", knee));
            out.add(cycle("foot-" + side, t, "swing", w(u -> -0.55 * (thigh.applyAsDouble(u) + knee.applyAsDouble(u)))));
        }
        out.addAll(held("l", ON_HIP));
        out.add(cycle("arm-r", t, "swing", w(u -> -20 * sin(u)), "deg", w(u -> -9)));
        out.add(cycle("forearm-r", t, "swing", w(u -> -22 - 10 * Math.max(0, sin(u)))));
        out.add(cycle("breast-r", t, "y", w(u -> 0.9 * sin(2 * u - 0.12))));
        out.add(cycle("breast-l", t, "y", w(u -> 0.9 * sin(2 * u - 0.2))));
        out.add(cycle("seat-r", t, "y", w(u -> 0.85 * sin(2 * u - 0.1))));
        out.add(cycle("seat-l", t, "y", w(u -> -0.85 * sin(2 * u - 0.1))));
        return out;
    }

    /** Gestures, feelings and body moves (2026-12-03). */
    private static List<Map<String, Object>> more() {
        double[] t2 = {0, 1}, upDown = {0, 0.25, 0.75, 1};
        return List.of(
            m("m3d-nod-yes", "Nod yes", "3D: two quick nods of the head: agreeing.", "always", true, List.of(k("head", 1.3, "swing", 0, 0, 0.2, 18, 0.4, -3, 0.62, 16, 1, 0))),
            m("m3d-shake-no", "Shake head no", "3D: the head turns side to side: refusing, disbelief.", "always", true, List.of(k("head", 1.5, "twist", 0, 0, 0.16, -28, 0.4, 28, 0.62, -22, 0.82, 14, 1, 0))),
            m("m3d-tilt-head", "Tilt head", "3D: the head leans to one side: curious, unsure.", "always", false, List.of(hold("head", "deg", 15))),
            m("m3d-look-around", "Look around", "3D: head and shoulders turn to one side, then the other: searching, wary.", "always", false,
                List.of(k("head", 4.5, "twist", 0, 0, 0.18, -38, 0.38, -38, 0.62, 38, 0.82, 38, 1, 0), k("spine", 4.5, "twist", 0, 0, 0.18, -10, 0.38, -10, 0.62, 10, 0.82, 10, 1, 0))),
            m("m3d-look-down", "Look down", "3D: head bowed and shoulders dropped: sad, ashamed.", "always", false, List.of(hold("head", "swing", 24), hold("spine", "swing", 8))),
            m("m3d-smile", "Smile (3D face)", "3D face: smiling. Needs a face with a smile shape (every built character has one).", "always", false, face("smile", "mouth-corner-puller", 100, "mouth-elevation", 35, "eye-slit*", 35)),
            m("m3d-surprised", "Surprised (3D face)", "3D face: surprised, leaning back a little.", "always", false, steps(face("surprised", "eyebrows-up*", 100, "eyebrows-extern-up*", 70, "eye-opened-up*", 100, "mouth-open", 35), hold("spine", "swing", -5), hold("head", "swing", -6))),
            m("m3d-angry", "Angry (3D face)", "3D face: angry, chin down, fists closed.", "always", false, steps(face("angry", "eyebrows-down*", 100, "mouth-compression", 70, "nose-elevation*", 60, "eye-slit*", 30), hold("head", "swing", 9), hold("fingers-l", "deg", 80), hold("fingers-r", "deg", 80))),
            m("m3d-worried", "Worried (3D face)", "3D face: worried, head down and to one side.", "always", false, steps(face("worried", "eyebrows-inner-up*", 100, "mouth-depression", 85), hold("head", "swing", 10), hold("head", "deg", 9))),
            m("m3d-explain", "Explain with the hands", "3D: both hands move in front as it talks, one after the other.", "talking", false,
                steps(arm("r", 3.2, new double[]{0, 0.3, 0.55, 0.8, 1}, TALK_A, TALK_B, TALK_A, TALK_A, TALK_A), arm("l", 3.2, new double[]{0, 0.3, 0.55, 0.8, 1}, TALK_A, TALK_A, TALK_A, TALK_B, TALK_A))),
            m("m3d-hands-on-hips", "Hands on hips", "3D: both hands on the hips: confident, waiting, telling off.", "always", false, steps(held("r", ON_HIP), held("l", ON_HIP), hold("fingers-l", "deg", 25), hold("fingers-r", "deg", 25))),
            m("m3d-think", "Think (hand on chin)", "3D: one hand to the chin, the other across the waist, head tilted.", "always", false,
                steps(held("r", THINK), held("l", THINK_REST), hold("head", "deg", 7), hold("fingers-r", "deg", 45))),
            m("m3d-namaste", "Namaste", "3D: palms joined in front of the chest, head bowed a little.", "always", false, steps(held("r", NAMASTE), held("l", NAMASTE), hold("head", "swing", 9))),
            m("m3d-clap", "Clap", "3D: claps in front of the chest.", "always", false,
                steps(arm("r", 0.55, new double[]{0, 0.5, 1}, CLAP_OPEN, CLAP_SHUT, CLAP_OPEN), arm("l", 0.55, new double[]{0, 0.5, 1}, CLAP_OPEN, CLAP_SHUT, CLAP_OPEN))),
            m("m3d-raise-hand", "Raise a hand", "3D: the arm on the screen's right goes straight up: asking, volunteering, hailing.", "always", false, held("r", RAISED)),
            m("m3d-salute", "Salute", "3D: its right hand (left of the screen) to the brow, then down.", "always", true, arm("l", 2.4, upDown, REST, SALUTE, SALUTE, REST)),
            m("m3d-shrug", "Shrug", "3D: forearms out, palms up, head tilted: no idea.", "always", true,
                steps(arm("r", 1.8, upDown, REST, SHRUG, SHRUG, REST), arm("l", 1.8, upDown, REST, SHRUG, SHRUG, REST), k("head", 1.8, "deg", 0, 0, 0.25, 12, 0.75, 12, 1, 0))),
            m("m3d-punch", "Punch, left and right", "3D: fists up, jabbing with one then the other.", "always", false,
                steps(arm("r", 1.1, new double[]{0, 0.18, 0.42, 1}, GUARD, PUNCH, GUARD, GUARD), arm("l", 1.1, new double[]{0, 0.5, 0.68, 0.92, 1}, GUARD, GUARD, PUNCH, GUARD, GUARD),
                    hold("fingers-l", "deg", 82), hold("fingers-r", "deg", 82), hold("body", "deg", 24))),
            m("m3d-kick", "Kick, side view", "3D: turns side on to the right and kicks forward.", "always", true,
                List.of(k("body", 1.5, "deg", 0, 0, 0.15, 90, 0.85, 90, 1, 0), k("leg-r", 1.5, "swing", 0, 0, 0.35, -35, 0.52, -84, 0.72, -35, 1, 0), k("shin-r", 1.5, "swing", 0, 0, 0.35, 95, 0.52, 4, 0.72, 60, 1, 0),
                    k("spine", 1.5, "swing", 0, 0, 0.52, -14, 1, 0), k("arm-r", 1.5, "swing", 0, 0, 0.52, 35, 1, 0), k("arm-l", 1.5, "swing", 0, 0, 0.52, -45, 1, 0))),
            m("m3d-crouch", "Crouch", "3D: knees deeply bent, body low, leaning forward: hiding, ready to spring.", "always", false,
                List.of(hold("body", "y", 18), hold("leg-l", "swing", -58), hold("leg-r", "swing", -58), hold("shin-l", "swing", 104), hold("shin-r", "swing", 104), hold("foot-l", "swing", -46), hold("foot-r", "swing", -46),
                    hold("spine", "swing", 24), hold("head", "swing", -16), hold("arm-l", "swing", -30), hold("arm-r", "swing", -30), hold("forearm-l", "swing", -40), hold("forearm-r", "swing", -40))),
            m("m3d-kneel", "Kneel on one knee", "3D: down on one knee, the other foot planted: respect, proposing, tying a lace.", "always", false,
                List.of(hold("body", "deg", 38), hold("body", "y", 23), hold("leg-r", "swing", -88), hold("shin-r", "swing", 88), hold("leg-l", "swing", 4), hold("shin-l", "swing", 88), hold("foot-l", "swing", 40))),
            m("m3d-dance", "Dance", "3D: bouncing, swaying, arms swinging up in turn.", "always", false,
                steps(k("body", 1.2, "y", 0, 0, 0.25, 2.4, 0.5, 0, 0.75, 2.4, 1, 0), k("spine", 1.2, "deg", 0, -9, 0.5, 9, 1, -9), k("head", 1.2, "deg", 0, 7, 0.5, -7, 1, 7),
                    k("arm-r", 1.2, "deg", 0, -20, 0.5, -115, 1, -20), k("arm-l", 1.2, "deg", 0, 115, 0.5, 20, 1, 115), k("forearm-r", 1.2, "swing", 0, -80, 0.5, -45, 1, -80), k("forearm-l", 1.2, "swing", 0, -45, 0.5, -80, 1, -45),
                    k("shin-l", 1.2, "swing", 0, 4, 0.25, 26, 0.5, 4, 1, 4), k("shin-r", 1.2, "swing", 0, 4, 0.5, 4, 0.75, 26, 1, 4))),
            // the chest, seat and hips: only a character built aged 25 or more plays these (page/runtime/model.js)
            m("m3d-pec-bounce", "Pec bounce", "3D, grown-up built characters only: the chest goes up and down one side at a time, right, left, right.", "always", false,
                List.of(k("breast-r", 0.9, "y", 0, 0, 0.14, -2.3, 0.3, 0.5, 0.42, 0, 1, 0), late(k("breast-l", 0.9, "y", 0, 0, 0.14, -2.3, 0.3, 0.5, 0.42, 0, 1, 0), 0.5))),
            m("m3d-pelvic", "Pelvic bounce", "3D, grown-up built characters only: the hips rock and the crotch goes up and down, knees giving a little. A dance move.", "always", false,
                steps(U.obj("part", "pelvis", "kind", "keys", "duration", 0.8, "keys", List.of(U.obj("at", 0, "y", 0.9, "swing", 10), U.obj("at", 0.5, "y", -1.3, "swing", -16), U.obj("at", 1, "y", 0.9, "swing", 10))),
                    k("body", 0.8, "y", 0, 0.9, 0.5, 0, 1, 0.9), k("shin-l", 0.8, "swing", 0, 14, 0.5, 4, 1, 14), k("shin-r", 0.8, "swing", 0, 14, 0.5, 4, 1, 14),
                    k("leg-l", 0.8, "swing", 0, -7, 0.5, -2, 1, -7), k("leg-r", 0.8, "swing", 0, -7, 0.5, -2, 1, -7), held("r", ON_HIP), held("l", ON_HIP))),
            m("m3d-walk-pretty", "Pretty walk", "3D, grown-up built characters only: a model's walk facing the front: a full stride with bending knees, hips swaying over the standing leg, shoulders answering, one hand on the hip, chest and seat bouncing with each step. Loops without a seam; over and over, or as the way in.", "always", false, prettyWalk()));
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
        out.add(part("scarf", "Scarf (3D)", "A checked scarf the player draws. A keys step's deg says how it is worn from that key on: 1 round the neck, 2 an end in each hand, 3 across the face, 4 wound, ends in the hands, 5 wound, ends let fall.", "centre"));
        out.add(part("belt", "Belt (3D)", "A belt the player draws round the waist; its sides ride with the hands. A keys step with deg 1.", "centre"));
        out.add(part("collar", "Collar (3D)", "The clothes' collar, pulled towards a hand that has hold of it. A keys step with deg 1.", "centre"));
        out.add(part("cigarette", "Cigarette (3D, grown-up)", "A cigarette the player draws. A keys step's deg says where it is from that key on: 1 in the mouth, 2 between the fingers (screen's right hand), 3 thrown. Only on a built character aged 25 or more.", "centre"));
        out.add(part("pelvis", "Pelvis (3D, grown-up)", "The pelvis rocks (swing, deg) and rides up or down (y). Only on a built character aged 25 or more.", "centre"));
        for (String s : List.of("l", "r")) {
            String side = s.equals("l") ? "left of the screen" : "right of the screen";
            out.add(part("breast-" + s, "Chest, " + side + " (3D, grown-up)", "Goes up (y, minus) and down. Only on a built character aged 25 or more.", "centre"));
            out.add(part("seat-" + s, "Seat, " + side + " (3D, grown-up)", "That side of the bottom bounces (y). Only on a built character aged 25 or more.", "centre"));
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

    /** (2026-12-09) The arm of a pose ({arm turn, swing, twist, forearm…, hand…} for the screen's right; "l" mirrors it) as joints. */
    private static List<Object> armJoints(String side, double[] pose) {
        double flip = side.equals("l") ? -1 : 1;
        String[] parts = {"arm-", "forearm-", "hand-"};
        List<Object> out = new ArrayList<>();
        for (int j = 0; j < 3; j++) out.add(Poses.joint(parts[j] + side, flip * pose[j * 3], pose[j * 3 + 1], flip * pose[j * 3 + 2]));
        return out;
    }
    private static List<Object> joints(Object... parts) {
        List<Object> out = new ArrayList<>();
        for (Object o : parts) if (o instanceof List<?> l) out.addAll(l); else out.add(o);
        return out;
    }
    private static List<Object> fingerJoints(String side, double thumb, double index, double rest) {
        return List.of(Poses.joint("thumb-" + side, thumb), Poses.joint("index-" + side, index), Poses.joint("middle-" + side, rest), Poses.joint("ring-" + side, rest), Poses.joint("pinky-" + side, rest));
    }
    /** The ready poses for 3D characters (Catalog → Templates → Poses): the same held angles as the movements below. */
    static List<Map<String, Object>> poses() {
        return List.of(
            Poses.pose("p3d-sit", "Sit (3D)", "3D: sits, thighs forward and knees bent, lowered to a seat's height.", "3d", List.of("3d", "rest", "sit"),
                joints(Poses.moved("body", 0, 21), Poses.joint("leg-l", 0, -86, 0), Poses.joint("leg-r", 0, -86, 0), Poses.joint("shin-l", 0, 86, 0), Poses.joint("shin-r", 0, 86, 0))),
            Poses.pose("p3d-run", "Run (3D)", "3D: mid-stride, elbows bent, leaning into it.", "3d", List.of("3d", "action", "run"),
                joints(Poses.joint("leg-l", 0, -48, 0), Poses.joint("leg-r", 0, 38, 0), Poses.joint("shin-l", 0, 20, 0), Poses.joint("shin-r", 0, 105, 0),
                    Poses.joint("arm-l", 0, 45, 0), Poses.joint("arm-r", 0, -45, 0), Poses.joint("forearm-l", 0, -80, 0), Poses.joint("forearm-r", 0, -80, 0),
                    Poses.joint("spine", 0, 10, 0), Poses.joint("fingers-l", 48), Poses.joint("fingers-r", 48))),
            Poses.pose("p3d-point", "Point (3D)", "3D: the arm on the screen's right out, the index finger pointing.", "3d", List.of("3d", "gesture", "point"),
                joints(Poses.joint("arm-r", -62, -35, 0), fingerJoints("r", 35, 0, 82))),
            Poses.pose("p3d-pray", "Pray (3D)", "3D: palms joined in front of the chest, head bowed a little.", "3d", List.of("3d", "gesture", "pray"),
                joints(armJoints("r", NAMASTE), armJoints("l", NAMASTE), Poses.joint("head", 0, 9, 0))),
            Poses.pose("p3d-fight", "Fight stance (3D)", "3D: fists up on guard, feet apart, knees a little bent.", "3d", List.of("3d", "action", "fight"),
                joints(armJoints("r", GUARD), armJoints("l", GUARD), Poses.joint("fingers-l", 82), Poses.joint("fingers-r", 82),
                    Poses.joint("leg-l", 10, -8, 0), Poses.joint("leg-r", -10, -8, 0), Poses.joint("shin-l", 0, 16, 0), Poses.joint("shin-r", 0, 16, 0), Poses.moved("body", 0, 2))),
            Poses.pose("p3d-arms-up", "Arms up (3D)", "3D: both arms thrown up: joy, victory.", "3d", List.of("3d", "gesture", "happy"),
                joints(Poses.joint("arm-l", 138), Poses.joint("arm-r", -138))),
            Poses.pose("p3d-hands-on-hips", "Hands on hips (3D)", "3D: both hands on the hips: confident, waiting.", "3d", List.of("3d", "rest", "attitude"),
                joints(armJoints("r", ON_HIP), armJoints("l", ON_HIP), Poses.joint("fingers-l", 25), Poses.joint("fingers-r", 25))));
    }

    static List<Map<String, Object>> all() {
        List<Object> point = new ArrayList<>(fingers("r", 35, 0, 82));
        point.add(k("arm-r", 2, "deg", 0, -62, 1, -62));
        point.add(hold("arm-r", "swing", -35));
        List<Map<String, Object>> out = new ArrayList<>(List.of(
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
            m("m3d-pout", "Pout", "3D face: lips pushed out.", "always", false, List.of(hold("f-mouth-pursing", "deg", 75)))));
        out.addAll(more());
        return out;
    }
}
