package pixelstudios.addons.autopilot.localmodels;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: models on this Mac (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotLocalModelTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("start_local_model", "localmodels", "POST", "local-models/{model_id}/start", null, "model_id", "string", true),
        AutopilotTools.rt("score_catalog_item", "localmodels", "POST", "{kind}/{id}/score", null, "kind", "string", true, "id", "string", true, "via", "string", true, "output", "string", false),
        AutopilotTools.rt("stop_local_model", "localmodels", "POST", "local-models/{model_id}/stop", null, "model_id", "string", true),
        AutopilotTools.rt("check_local_model", "localmodels", "POST", "local-models/{model_id}/check", null, "model_id", "string", true),
        AutopilotTools.rt("local_model_memory", "localmodels", "GET", "local-models/{model_id}/memory", null, "model_id", "string", true),
        AutopilotTools.rt("set_local_model_settings", "localmodels", "POST", "local-models", null, "id", "string", true, "settings", "object", true),
        AutopilotTools.rt("list_model_setups", "localmodels", "GET", "local-models/setup", null),
        AutopilotTools.rt("local_model_log", "localmodels", "GET", "local-models/{model_id}/log", null, "model_id", "string", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
