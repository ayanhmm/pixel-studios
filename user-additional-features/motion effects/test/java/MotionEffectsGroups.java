package addontests.motioneffects;

import testsupport.helpers.Group;

import java.util.Map;

/** The motion effects groups. */
public final class MotionEffectsGroups {
    private MotionEffectsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("motion_effects", MotionEffectsTests::motionEffects);
    }
}
