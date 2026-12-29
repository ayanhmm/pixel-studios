package pixelstudios.addons.player3d.movements;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.function.DoubleUnaryOperator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static pixelstudios.addons.player3d.api.Movement3d.m;

/**
 * The movements the 3D player brings (2026-12-03, owner): ready ones that only a 3D body can do. They sit in Catalog →
 * Templates → Movements beside the studio's own while this add-on is installed, and are offered only to pictures that have
 * every part they move (so to 3D characters: the parts {@code body}, fingers, toes and the face shapes {@code f-…}).
 *
 * <p>Parts and signs: "-l" is on the screen's left, as everywhere. {@code body} turns the whole character (deg: 90 faces
 * the screen's right, -90 its left; x and y move it). In keys, {@code deg} turns in the picture's plane (for body: round;
 * for a finger or toe: curl; for a face shape: how much, 0 to 100), {@code swing} turns forward (-) and back (+).
 */
public final class Player3dMovements {
    private Player3dMovements() {}

    private static List<Object> keys(String field, double... atValue) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i + 1 < atValue.length; i += 2) out.add(Util.obj(Keys.AT, atValue[i], field, atValue[i + 1]));
        return out;
    }
    private static Map<String, Object> k(String part, double duration, String field, double... atValue) {
        return Util.obj(Keys.PART, part, Keys.KIND, "keys", Keys.DURATION, duration, Keys.KEYS, keys(field, atValue));
    }
    private static Map<String, Object> hold(String part, String field, double value) { return k(part, 2, field, 0, value, 1, value); }
    /** The body turned to a side while it bobs (y: percent of its height, up is negative). */
    private static Map<String, Object> turned(double deg, double duration, double bob) {
        List<Object> out = new ArrayList<>();
        double[] at = {0, 0.25, 0.5, 0.75, 1};
        for (int i = 0; i < at.length; i++) out.add(Util.obj(Keys.AT, at[i], Keys.DEG, deg, Keys.Y, i % 2 == 1 ? -bob : 0));
        return Util.obj(Keys.PART, "body", Keys.KIND, "keys", Keys.DURATION, duration, Keys.KEYS, out);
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
    static final double[] REST = {0, 0, 0, 0, 0, 0, 0, 0, 0},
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
            for (int i = 0; i < at.length; i++) keys.add(Util.obj(Keys.AT, at[i], Keys.DEG, flip * poses[i][j * 3], Keys.SWING, poses[i][j * 3 + 1], Keys.TWIST, flip * poses[i][j * 3 + 2]));
            out.add(Util.obj(Keys.PART, parts[j] + side, Keys.KIND, "keys", Keys.DURATION, duration, Keys.KEYS, keys));
        }
        return out;
    }
    private static List<Object> held(String side, double[] pose) { return arm(side, 2, new double[]{0, 1}, pose, pose); }
    /** A step started a part of its cycle late. */
    private static Map<String, Object> late(Map<String, Object> step, double phase) { Map<String, Object> s = new LinkedHashMap<>(step); s.put(Keys.PHASE, phase); return s; }
    private static List<Object> late(List<Object> steps, double phase) { return steps.stream().<Object>map(x -> late(Util.map(x), phase)).toList(); }
    /** An expression: the model's own shape for it, and (a built character) its small face shapes on top, which read much better. A
     *  name ending in * is both sides. */
    private static List<Object> face(String position, Object... shapes) {
        List<Object> out = new ArrayList<>(List.of(Util.obj(Keys.PART, "mouth", Keys.KIND, "show", Keys.POSITION, position, Keys.DURATION, 2.5)));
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
            Map<String, Object> key = Util.obj(Keys.AT, Math.round(i / 12.0 * 10000) / 10000.0);
            for (int f = 0; f + 1 < fieldThenWave.length; f += 2) {
                double v = ((DoubleUnaryOperator) fieldThenWave[f + 1]).applyAsDouble((i % 12) / 12.0);
                key.put((String) fieldThenWave[f], Math.round(v * 100) / 100.0);
            }
            key.put(Keys.EASE, "linear");
            keys.add(key);
        }
        return Util.obj(Keys.PART, part, Keys.KIND, "keys", Keys.DURATION, duration, Keys.KEYS, keys);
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
                steps(Util.obj(Keys.PART, "pelvis", Keys.KIND, "keys", Keys.DURATION, 0.8, Keys.KEYS, List.of(Util.obj(Keys.AT, 0, Keys.Y, 0.9, Keys.SWING, 10), Util.obj(Keys.AT, 0.5, Keys.Y, -1.3, Keys.SWING, -16), Util.obj(Keys.AT, 1, Keys.Y, 0.9, Keys.SWING, 10))),
                    k("body", 0.8, "y", 0, 0.9, 0.5, 0, 1, 0.9), k("shin-l", 0.8, "swing", 0, 14, 0.5, 4, 1, 14), k("shin-r", 0.8, "swing", 0, 14, 0.5, 4, 1, 14),
                    k("leg-l", 0.8, "swing", 0, -7, 0.5, -2, 1, -7), k("leg-r", 0.8, "swing", 0, -7, 0.5, -2, 1, -7), held("r", ON_HIP), held("l", ON_HIP))),
            m("m3d-walk-pretty", "Pretty walk", "3D, grown-up built characters only: a model's walk facing the front: a full stride with bending knees, hips swaying over the standing leg, shoulders answering, one hand on the hip, chest and seat bouncing with each step. Loops without a seam; over and over, or as the way in.", "always", false, prettyWalk()));
    }




    private static Map<String, Object> loose(Map<String, Object> m) { m.put(CatalogKeys.LOOSE, true); return m; }
    /** The whole model rocking to its sides (deg), rising (y, minus) and drifting (x). */
    private static Map<String, Object> rock(double duration, DoubleUnaryOperator deg, DoubleUnaryOperator y) {
        Map<String, Object> s = cycle("whole", duration, "deg", deg, "y", y);
        s.put(CatalogKeys.AXIS, "sideways");
        return s;
    }
    /** (2026-12-29, owner: "Wind and Waves … as a option in movement in rigging as well") The wind blows to the screen's right. The leaves are
     *  drawn by the player (part worn-leaves: deg 1 stirring, 2 blown); a prop's own part called leaves sways too. */
    private static List<Map<String, Object>> weather() {
        return List.of(
            loose(m("m3d-wind-gentle", "Wind, gentle breeze (3D)", "3D: a light wind: it sways a little, a character's arms and head drift with it. For characters and things.", "always", false,
                List.of(rock(4, u -> 0.8 - 0.8 * cos(u), u -> 0), cycle("spine", 4, "deg", w(u -> 1.2 - 1.2 * cos(u))), cycle("head", 4, "deg", w(u -> 1.5 * sin(u))),
                    cycle("arm-l", 3.2, "deg", w(u -> 2 - 2 * cos(u))), cycle("arm-r", 3.2, "deg", w(u -> -4 - 2 * cos(u))), cycle("leaves", 2.2, "deg", w(u -> 4 - 5 * cos(u)))))),
            loose(m("m3d-wind-strong", "Wind, strong (3D)", "3D: a strong wind: it leans and trembles, a character's body bends and its arms are blown out. For characters and things.", "always", false,
                List.of(rock(2.6, u -> 4 - 1.5 * cos(u) - 0.8 * cos(2 * u), u -> 0), cycle("spine", 2.6, "deg", w(u -> 5 - 2 * cos(u))), cycle("head", 1.3, "deg", w(u -> 4 + 2 * sin(u))),
                    cycle("arm-l", 1.3, "deg", w(u -> 8 - 4 * cos(u))), cycle("arm-r", 1.3, "deg", w(u -> -22 - 6 * cos(u))), cycle("leaves", 0.9, "deg", w(u -> 18 - 7 * cos(u)))))),
            m("m3d-wind-leaves", "Leaves in the wind (3D)", "3D characters: a crown and shoulders of green leaves the player draws on it, blown by a strong wind.", "always", false,
                List.of(hold("worn-leaves", "deg", 2), cycle("spine", 3, "deg", w(u -> 2.5 - 1.5 * cos(u))), cycle("arm-r", 1.6, "deg", w(u -> -10 - 4 * cos(u))))),
            loose(m("m3d-waves-gentle", "Waves, floating gently (3D)", "3D: floats on calm water: rises, falls and rocks slowly. For characters, boats and things.", "always", false, List.of(rock(4, u -> 3 * cos(u), u -> -2.2 * sin(u))))),
            loose(m("m3d-waves-stormy", "Waves, stormy (3D)", "3D: tossed by big waves: rises and drops far and rocks hard.", "always", false, List.of(rock(2.4, u -> 9 * cos(u), u -> -6 * sin(u) - 1.2 * sin(2 * u))))));
    }

    public static List<Map<String, Object>> all() {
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
                List.of(Util.obj(Keys.PART, "index-l", Keys.KIND, "swing", Keys.AMOUNT, 2.4), Util.obj(Keys.PART, "middle-l", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.2), Util.obj(Keys.PART, "ring-l", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.4), Util.obj(Keys.PART, "pinky-l", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.6),
                    Util.obj(Keys.PART, "index-r", Keys.KIND, "swing", Keys.AMOUNT, 2.4), Util.obj(Keys.PART, "middle-r", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.2), Util.obj(Keys.PART, "ring-r", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.4), Util.obj(Keys.PART, "pinky-r", Keys.KIND, "swing", Keys.AMOUNT, 2.4, Keys.PHASE, 0.6))),
            m("m3d-wiggle-toes", "Wiggle toes", "3D: the toes curl and stretch (bare feet).", "always", false, List.of(Util.obj(Keys.PART, "toes-l", Keys.KIND, "swing", Keys.AMOUNT, 3), Util.obj(Keys.PART, "toes-r", Keys.KIND, "swing", Keys.AMOUNT, 3, Keys.PHASE, 0.5))),
            m("m3d-wink", "Wink", "3D face: one eye shuts for a moment.", "always", true, List.of(k("f-eye-closure-r", 0.9, "deg", 0, 0, 0.25, 100, 0.65, 100, 1, 0))),
            m("m3d-brow", "Raise one eyebrow", "3D face: one eyebrow goes up: doubt, a question.", "always", false, List.of(hold("f-eyebrows-up-r", "deg", 100), hold("f-eyebrows-extern-up-r", "deg", 100))),
            m("m3d-obj-spin", "Spin round (3D)", "3D: turns round on the spot, over and over: a thing shown from every side.", "always", false, List.of(Util.obj(Keys.PART, "whole", Keys.KIND, "spin"))),
            m("m3d-obj-bob", "Bob up and down (3D)", "3D: the whole model rises and settles: floating, hovering.", "always", false, List.of(Util.obj(Keys.PART, "whole", Keys.KIND, "bob"))),
            m("m3d-obj-pulse", "Pulse (3D)", "3D: the whole model swells a little and back.", "always", false, List.of(Util.obj(Keys.PART, "whole", Keys.KIND, "pulse"))),
            m("m3d-obj-shake", "Shake (3D)", "3D: the whole model trembles side to side.", "always", false, List.of(Util.obj(Keys.PART, "whole", Keys.KIND, "shake"))),
            m("m3d-pout", "Pout", "3D face: lips pushed out.", "always", false, List.of(hold("f-mouth-pursing", "deg", 75)))));
        out.addAll(more());
        out.addAll(weather());
        return out;
    }
}
