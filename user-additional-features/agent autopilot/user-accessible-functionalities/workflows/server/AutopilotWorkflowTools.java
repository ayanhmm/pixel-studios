package pixelstudios.addons.autopilot.workflows;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: workflows (2026-12-19, owner: "auto pilot should have a tool to edit/create workflows").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the Workflows page calls it
 * (AutopilotTools.RoutePart). Starting a run asks the owner first (AutopilotToolOffering.ASK_FIRST). There's no tool
 * for the owner's OK on a step that waits: that stays the owner's.
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotWorkflowTools extends AutopilotTools.RoutePart {

    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("list_workflows", "workflows", "GET", "autopilot/workflows", null),
        AutopilotTools.rt("read_workflow", "workflows", "GET", "autopilot/workflows/{workflow_id}", null,
            "workflow_id", "string", true),
        AutopilotTools.rt("create_workflow", "workflows", "POST", "autopilot/workflows", "workflow",
            "fields", "object", true),
        AutopilotTools.rt("update_workflow", "workflows", "POST", "autopilot/workflows/{workflow_id}", "workflow",
            "workflow_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("run_workflow", "workflows", "POST", "autopilot/workflows/{workflow_id}/run", null,
            "workflow_id", "string", true, "inputs", "object", false),
        AutopilotTools.rt("list_workflow_runs", "workflows", "GET", "autopilot/workflows/runs?workflow", null,
            "workflow", "string", false),
        AutopilotTools.rt("workflow_run_status", "workflows", "GET", "autopilot/workflows/runs/{run_id}", null,
            "run_id", "string", true),
        AutopilotTools.rt("stop_workflow_run", "workflows", "POST", "autopilot/workflows/runs/{run_id}/stop", null,
            "run_id", "string", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
