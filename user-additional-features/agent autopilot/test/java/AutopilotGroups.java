package addontests.autopilot;

import testsupport.helpers.Group;

import java.util.Map;

/** The autopilot groups. */
public final class AutopilotGroups {
    private AutopilotGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("autopilot_missing_group", AutopilotMissingGroupTests::autopilotMissingGroup);
        groups.put("autopilot", AutopilotTests::autopilot);
        groups.put("autopilot_review", AutopilotReviewTests::autopilotReview);
        groups.put("autopilot_workflows", AutopilotWorkflowTests::autopilotWorkflows);
        groups.put("autopilot_mcp", AutopilotMcpTests::autopilotMcp);
    }
}
