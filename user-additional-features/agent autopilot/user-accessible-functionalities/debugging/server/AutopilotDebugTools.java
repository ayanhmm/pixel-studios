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
        AutopilotTools.rt("investigate_chat", "debugging", "GET", "autopilot/debug/chat?chat", null,
            "chat", "string", true),
        AutopilotTools.rt("investigate_run", "debugging", "GET", "autopilot/debug/run?run", null,
            "run", "string", true),
        AutopilotTools.rt("list_chats", "debugging", "GET", "autopilot/chats?q", null,
            "q", "string", false));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }
}
