package pixelstudios.web.instructions;

import testsupport.helpers.Group;

import java.util.Map;

/** The instructions groups. */
public final class InstructionsGroups {
    private InstructionsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("instructions", InstructionsTests::instructions);
        groups.put("guides", InstructionsTests::guides);
    }
}
