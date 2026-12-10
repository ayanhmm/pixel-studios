package areas.builds;

import helpers.Group;

import java.util.Map;

/** The builds groups. */
public final class BuildsGroups {
    private BuildsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("failed_builds", BuildsTests::failedBuilds);
        groups.put("queue", BuildsTests::queue);
        groups.put("compile_stall", CompileTests::compileStall);
        groups.put("compile_stuck", CompileTests::compileStuck);
        groups.put("overlaps_crop", OverlapsCropTests::overlapsCrop);
    }
}
