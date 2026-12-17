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
        AutopilotTools.rt("start_local_model", "localmodels", "Started the local model", "Start a model on this Mac (ids in studio_overview → local_models).", "POST", "local-models/{model_id}/start", null, "model_id", "string", "Its id", true),
        AutopilotTools.rt("score_catalog_item", "localmodels", "Scored", "Give a Catalog item an accuracy score and keep it. via: a scorer from list_scorers. A model on this Mac answers at once (start it first if it isn't running); for a scoring website, send output: what the owner says the website answered. Only when the owner asks for a score.", "POST", "{kind}/{id}/score", null, "kind", "string", "images, audio or videos", true, "id", "string", "The item's id", true, "via", "string", "The scorer's id", true, "output", "string", "A website scorer's answer, as the owner gave it", false),
        AutopilotTools.rt("stop_local_model", "localmodels", "Stopped the local model", "Stop a model on this Mac.", "POST", "local-models/{model_id}/stop", null, "model_id", "string", "Its id", true),
        AutopilotTools.rt("check_local_model", "localmodels", "Checked the local model", "Is it running?", "POST", "local-models/{model_id}/check", null, "model_id", "string", "Its id", true),
        AutopilotTools.rt("local_model_log", "localmodels", "Read the log of", "The last lines a local model printed.", "GET", "local-models/{model_id}/log", null, "model_id", "string", "Its id", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
