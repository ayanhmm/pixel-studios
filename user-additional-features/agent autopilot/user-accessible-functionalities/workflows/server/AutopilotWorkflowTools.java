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
    private static final String WORKFLOW = "A workflow: {name, description?, tags?, inputs?: [{name, type, required?, description?}], "
        + "nodes?: [{id, kind: start | step | condition, name, x, y; a step: instruction, prompts? (step-wise prompts, in order, at most 20), groups (tool groups), models? (provider/model), "
        + "guides? (gd-…), inputs?: [{from: node id, field: name or *, optional?}], output?: [{name, type, required?, description?}], "
        + "pause_before?, max_steps?, fresh? (true: a reader who isn't told the brief or of earlier tries; give it no groups), one_by_one? (one of its input fields, read line by line); a condition: from, field, op (is, is_not, contains, more_than, less_than, is_empty, not_empty), value}], "
        + "links?: [{from, to, when?: yes | no (from a condition), back?: true (a send-back to an earlier step), max?: 1–5}]}. "
        + "Read the guide's Workflows part first.";

    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("list_workflows", "workflows", "Listed the workflows", "Every workflow: its id, name, tags, steps, its alerts' counts and its last run.", "GET", "autopilot/workflows", null),
        AutopilotTools.rt("read_workflow", "workflows", "Read the workflow", "One workflow whole (nodes, links, inputs), its alerts (must = fix before it can run, should = worth a look) and its runs.", "GET", "autopilot/workflows/{workflow_id}", null,
            "workflow_id", "string", "The workflow's id (wf-…)", true),
        AutopilotTools.rt("create_workflow", "workflows", "Made the workflow", "Make a new workflow. " + WORKFLOW + " Or {from: a workflow id} to copy one.", "POST", "autopilot/workflows", "workflow",
            "fields", "object", "The workflow", true),
        AutopilotTools.rt("update_workflow", "workflows", "Changed the workflow", "Change a workflow: send only what changes; nodes and links are sent whole. " + WORKFLOW + " The answer lists its alerts.", "POST", "autopilot/workflows/{workflow_id}", "workflow",
            "workflow_id", "string", "The workflow's id (wf-…)", true, "fields", "object", "What changes", true),
        AutopilotTools.rt("run_workflow", "workflows", "Started a run of", "Start a run of a workflow (asks the owner first): each step is a chat of its own that only uses its step's tools. Refused while a must-fix alert is left.", "POST", "autopilot/workflows/{workflow_id}/run", null,
            "workflow_id", "string", "The workflow's id (wf-…)", true, "inputs", "object", "The run's inputs, by the workflow's input names", false),
        AutopilotTools.rt("list_workflow_runs", "workflows", "Listed the runs", "The runs, newest first (of one workflow when given).", "GET", "autopilot/workflows/runs?workflow", null,
            "workflow", "string", "A workflow's id (wf-…), or leave out for all", false),
        AutopilotTools.rt("workflow_run_status", "workflows", "Read the run", "One run: its state, each step's state, output and chat, and what it waits on.", "GET", "autopilot/workflows/runs/{run_id}", null,
            "run_id", "string", "The run's id (run-…)", true),
        AutopilotTools.rt("stop_workflow_run", "workflows", "Stopped the run", "Stop a run: its working steps stop, the rest don't start.", "POST", "autopilot/workflows/runs/{run_id}/stop", null,
            "run_id", "string", "The run's id (run-…)", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
