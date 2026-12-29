package pixelstudios.addons.player3d.movements;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.catalog.Poses;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;

/** The 3D poses, joints and movable parts. */
public final class Player3dPoses {
    private Player3dPoses() {}

    private static Map<String, Object> part(String id, String name, String description, String pivot) {
        return Util.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.TAGS, List.of("character"), Keys.PIVOT, pivot, Keys.TYPE, "3d", Keys.BUILTIN, true);
    }
    private static final List<String> FACE_BOTH = List.of("eye-closure", "eye-opened-up", "eye-slit", "eyebrows-down", "eyebrows-extern-up", "eyebrows-inner-up", "eyebrows-up", "nose-dilatation", "nose-elevation");
    private static final List<String> FACE_ONE = List.of("mouth-compression", "mouth-corner-puller", "mouth-depression", "mouth-depression-retraction", "mouth-elevation", "mouth-eversion", "mouth-open", "mouth-parling",
            "mouth-part-later", "mouth-protusion", "mouth-pursing", "mouth-retraction", "mouth-upward-retraction", "neck-platysma", "nose-compression", "nose-depression");
    /** The parts only a 3D body has (Catalog → Templates → Movable aspects): the whole body, hands, feet, fingers, toes and every face shape. */
    public static List<Map<String, Object>> aspects() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(part("body", "Body (3D, turns round)", "The whole 3D character: turned round (deg), tipped (swing) or moved (x, y).", "bottom"));
        out.add(part("scarf", "Scarf (3D)", "A checked scarf the player draws. A keys step's deg says how it is worn from that key on: 1 round the neck, 2 an end in each hand, 3 across the face, 4 wound, ends in the hands, 5 wound, ends let fall.", "centre"));
        out.add(part("worn-leaves", "Leaves, worn (3D)", "A crown and shoulders of leaves the player draws on the character. A keys step's deg says how they move: 1 stirring in a breeze, 2 blown by a strong wind.", "bottom"));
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
    public static List<Map<String, Object>> poses() {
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
                joints(armJoints("r", Player3dMovements.NAMASTE), armJoints("l", Player3dMovements.NAMASTE), Poses.joint("head", 0, 9, 0))),
            Poses.pose("p3d-fight", "Fight stance (3D)", "3D: fists up on guard, feet apart, knees a little bent.", "3d", List.of("3d", "action", "fight"),
                joints(armJoints("r", Player3dMovements.GUARD), armJoints("l", Player3dMovements.GUARD), Poses.joint("fingers-l", 82), Poses.joint("fingers-r", 82),
                    Poses.joint("leg-l", 10, -8, 0), Poses.joint("leg-r", -10, -8, 0), Poses.joint("shin-l", 0, 16, 0), Poses.joint("shin-r", 0, 16, 0), Poses.moved("body", 0, 2))),
            Poses.pose("p3d-arms-up", "Arms up (3D)", "3D: both arms thrown up: joy, victory.", "3d", List.of("3d", "gesture", "happy"),
                joints(Poses.joint("arm-l", 138), Poses.joint("arm-r", -138))),
            Poses.pose("p3d-hands-on-hips", "Hands on hips (3D)", "3D: both hands on the hips: confident, waiting.", "3d", List.of("3d", "rest", "attitude"),
                joints(armJoints("r", Player3dMovements.ON_HIP), armJoints("l", Player3dMovements.ON_HIP), Poses.joint("fingers-l", 25), Poses.joint("fingers-r", 25))));
    }
}
