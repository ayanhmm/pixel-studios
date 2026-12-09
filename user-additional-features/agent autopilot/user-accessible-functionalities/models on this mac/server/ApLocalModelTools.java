package pixelstudios;

import java.util.List;

/**
 * Auto-pilot: models on this Mac (2026-12-09, Ayan: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (ApTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class ApLocalModelTools extends ApTools.RoutePart {
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("start_local_model", "localmodels", "Started the local model", "Start a model on this Mac (ids in studio_overview → local_models).", "POST", "local-models/{model_id}/start", null, "model_id", "string", "Its id", true),
        ApTools.rt("stop_local_model", "localmodels", "Stopped the local model", "Stop a model on this Mac.", "POST", "local-models/{model_id}/stop", null, "model_id", "string", "Its id", true),
        ApTools.rt("check_local_model", "localmodels", "Checked the local model", "Is it running?", "POST", "local-models/{model_id}/check", null, "model_id", "string", "Its id", true),
        ApTools.rt("local_model_log", "localmodels", "Read the log of", "The last lines a local model printed.", "GET", "local-models/{model_id}/log", null, "model_id", "string", "Its id", true));
    @Override List<ApTools.RouteTool> routes() { return ROUTES; }
}
