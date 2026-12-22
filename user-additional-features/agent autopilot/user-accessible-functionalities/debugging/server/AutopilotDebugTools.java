package pixelstudios.addons.autopilot.debugging;

import pixelstudios.addons.autopilot.tools.AutopilotTools;
import java.util.List;

/**
 * Auto-pilot: debugging (2026-12-21, owner: "it will take the input of any chat name, rather ID, or workflow session name or
 * ID, and then it will investigate what all happened in that and tell where the chat stuck or lagged behind or faced an
 * issue"). Two studio routes that only read (AutopilotTools.RoutePart): a chat's digest and a workflow run's digest
 * (failed tool steps, errors, tools that kept failing, the longest quiet gaps, what it waits on, and a one-line guess).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotDebugTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("investigate_chat", "debugging", "Looked into the chat", "Look into one Auto-pilot chat (a workflow step's chat too): its state, the tool steps that failed and why, tools that kept failing, "
            + "the longest quiet gaps, what it waits on, its last lines, and a one-line verdict on where it got stuck. Read-only.", "GET", "autopilot/debug/chat?chat", null,
            "chat", "string", "The chat's id (ch-…) or words of its title", true),
        AutopilotTools.rt("investigate_run", "debugging", "Looked into the run", "Look into one workflow run: each step's state, tries and time, the step chats that failed or were sent back (with their own verdicts), "
            + "what it waits on, its last lines, and a one-line verdict. Read-only.", "GET", "autopilot/debug/run?run", null,
            "run", "string", "The run's id (run-…), or a workflow's id or name for its newest run", true),
        AutopilotTools.rt("list_chats", "debugging", "Listed the chats", "Find chats by words in their title or log (newest first): their ids, titles and states.", "GET", "autopilot/chats?q", null,
            "q", "string", "Words to look for, or leave out for all", false));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
