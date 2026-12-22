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
        AutopilotTools.rt("raise_issue", "issues", "Raised the issue", "Raise an issue about something that went wrong in the studio or in Auto-pilot (asks the owner first). "
            + "Give a one-line title and details: what happened, where it got stuck (the chat or run id), what was expected. Never put keys, passwords or personal details in it.",
            "POST", "autopilot/issues", null,
            "title", "string", "One line: what went wrong (at most 120 characters)", true,
            "details", "string", "What happened, where it got stuck, what was expected, and the chat or run id", true,
            "source", "string", "The chat or run it is about (ch-… or run-…)", false),
        AutopilotTools.rt("list_issues", "issues", "Listed the issues", "The issues raised so far, newest first: title, when, and whether each was sent to the issue form.", "GET", "autopilot/issues", null));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
