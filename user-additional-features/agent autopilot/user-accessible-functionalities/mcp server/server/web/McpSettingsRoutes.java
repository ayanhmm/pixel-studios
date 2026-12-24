package pixelstudios.addons.autopilot.mcp.web;

import pixelstudios.util.Computer;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.mcp.dao.McpData;
import pixelstudios.addons.autopilot.mcp.service.McpSessions;
import pixelstudios.addons.autopilot.mcp.service.McpToolbox;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Tool;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The studio's routes for the MCP server's panel (Site Settings → Auto-pilot → MCP server): GET /api/autopilot-mcp (its
 * settings, whether it is listening, the groups and tools it offers, the latest calls), POST it to change on, port and
 * groups (the listener follows at once), POST /api/autopilot-mcp/log/clear.
 */
public final class McpSettingsRoutes {
    private McpSettingsRoutes() {}

    static final String ROOT = "autopilot-mcp";

    public static Response route(Request q) {
        if (q.parts().isEmpty() || !q.parts().get(0).equals(ROOT)) return null;
        if (q.is("GET", ROOT)) return Response.ok(state());
        if (q.is("POST", ROOT)) {
            String bad = McpData.save(q.body());
            if (bad != null) return Response.err(400, bad);
            McpHttp.apply();
            return Response.ok(state());
        }
        if (q.is("POST", ROOT, "log", "clear")) { McpData.clearLog(); return Response.ok(state()); }
        return Response.err(404, "No route " + q.method() + " /api/" + String.join("/", q.parts()));
    }

    static Map<String, Object> state() {
        Map<String, Object> s = McpData.settings();
        List<Object> tools = new ArrayList<>();
        for (Tool t : McpToolbox.offered()) tools.add(Util.obj(Keys.NAME, t.name(), "group", t.group()));
        return Util.obj("settings", s, "status", McpHttp.status(), "groups", McpToolbox.groupStates(), "tools", tools,
                "paused", Util.truthy(AutopilotData.settings(), AutopilotKeys.PAUSED), "sessions", (long) McpSessions.count(),
                "calls", new ArrayList<>(McpData.calls(30)), "bridge", AddOns.folder(McpData.ID).resolve(Computer.WINDOWS ? "stdio-bridge.bat" : "stdio-bridge.sh").toAbsolutePath().toString());
    }
}
