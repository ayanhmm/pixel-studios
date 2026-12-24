package pixelstudios.addons.autopilot.mcp;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.mcp.web.McpHttp;
import pixelstudios.addons.autopilot.mcp.web.McpSettingsRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;

/**
 * Auto-pilot: MCP server (2026-12-24, the owner). Lets AI assistants on this computer (Claude Code, Claude Desktop and
 * other MCP clients) use the studio through Auto-pilot's own tools, as the Model Context Protocol offers them. Off until
 * the owner turns it on in Site Settings → Auto-pilot → MCP server; it then listens on this computer only. Without this
 * folder, that panel says the add-on isn't installed.
 */
public final class McpServerAddOn implements AddOns.Server {
    @Override public Response route(Request q) { return McpSettingsRoutes.route(q); }
    @Override public void start() { McpHttp.apply(); }
}
