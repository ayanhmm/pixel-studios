package pixelstudios.addons.autopilot.issues;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: raising issues (2026-12-21, owner: "for raising issues, add that as a tool … link to a Google form which the
 * tool can fill"). raise_issue keeps the issue in the studio and sends it to the form that the add-on's issues.json names
 * (the form's address is only ever in that file, never in code; while it holds the placeholder, nothing is sent).
 * Raising an issue asks the owner first (AutopilotToolOffering.ASK_FIRST), even when the group is Allowed.
 */
public final class AutopilotIssueTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("raise_issue", "issues",
            "POST", "autopilot/issues", null,
            "title", "string", true,
            "details", "string", true,
            "source", "string", false),
        AutopilotTools.rt("list_issues", "issues", "GET", "autopilot/issues", null));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
