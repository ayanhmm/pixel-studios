package pixelstudios.addons.autopilot.mcp.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.mcp.dao.McpData;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Model Context Protocol's messages (JSON-RPC 2.0), as the MCP server answers them (2026-12-24): initialize (which
 * opens a session), ping, tools/list and tools/call; notifications and the client's own answers are taken and need no
 * reply. Only tools: no resources, prompts or sampling. The transport (web.McpHttp) checks who may ask first.
 */
public final class McpProtocol {
    private McpProtocol() {}

    /** The protocol versions it speaks, newest first; a client asking for another gets the first one it is likely to know. */
    public static final List<String> VERSIONS = List.of("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");
    static final String FALLBACK = "2025-06-18";
    static final int PARSE = -32700, INVALID = -32600, NO_METHOD = -32601, BAD_PARAMS = -32602, INTERNAL = -32603;

    /** What to send back: an HTTP status, a JSON body (null: nothing), and the session to name in the header (null: none). */
    public record Reply(int status, Object body, String session) {}

    static final String INSTRUCTIONS = """
            Pixel Studios is a video studio running on this computer. These are its Auto-pilot tools that the owner allows: read projects, videos and the Catalog, read the guides, and make and change videos, pictures and 3D things (words, props, characters, worlds, scenes).
            Start with studio_overview, and read_guide main.md for how the studio works. To make a video, read_guide video-json.md, write the video document yourself, keep it with save_draft, check it with check_video_document, then create_video (or update_video for an existing one).
            Everything you change shows in the studio straight away. 3D things are drawn by a studio page: such a call can take up to a minute, and says when to call wait_for_page_jobs. Tools that need Auto-pilot's own models aren't offered here.""";

    /** A message as read (a request, a notification, a batch of them, or JSON that wasn't readable: null). */
    public static Reply handle(Object msg, String session) {
        if (msg == null) return new Reply(400, error(null, PARSE, "The body isn't readable JSON."), null);
        if (msg instanceof List<?> batch) {
            if (batch.isEmpty()) return new Reply(400, error(null, INVALID, "An empty batch."), null);
            Reply gone = noSession(null, session);
            if (gone != null) return gone;
            List<Object> answers = new ArrayList<>();
            for (Object one : batch) {
                Reply r = one instanceof Map<?, ?> m && "initialize".equals(Util.str(Util.map(m), "method"))
                        ? new Reply(400, error(Util.map(m).get("id"), INVALID, "initialize can't be in a batch."), null) : handle(one, session);
                if (r.body() != null) answers.add(r.body());
            }
            return answers.isEmpty() ? new Reply(202, null, null) : new Reply(200, answers, null);
        }
        if (!(msg instanceof Map<?, ?>)) return new Reply(400, error(null, INVALID, "Send a JSON-RPC object."), null);
        Map<String, Object> m = Util.map(msg);
        String method = Util.str(m, "method");
        Object id = m.get("id");
        boolean request = m.containsKey("id");
        if (method.isEmpty()) return m.containsKey("result") || m.containsKey("error") ? new Reply(202, null, null) : new Reply(400, error(id, INVALID, "No method."), null);
        if (!"2.0".equals(Util.str(m, "jsonrpc"))) return new Reply(400, error(id, INVALID, "jsonrpc must be \"2.0\"."), null);
        Map<String, Object> params = Util.map(m.get("params"));
        if (method.equals("initialize")) {
            if (!request) return new Reply(400, error(null, INVALID, "initialize needs an id."), null);
            McpSessionContext s = McpSessions.open();
            String asked = Util.str(params, "protocolVersion");
            String client = Util.str(Util.map(params.get("clientInfo")), "name");
            McpData.log(s.id(), "initialize", true, 0, client.isBlank() ? "an assistant connected" : Util.cut(client, 60) + " connected");
            return new Reply(200, result(id, Util.obj("protocolVersion", VERSIONS.contains(asked) ? asked : FALLBACK,
                    "capabilities", Util.obj("tools", Util.obj("listChanged", false)),
                    "serverInfo", Util.obj("name", "pixel-studios", "title", "Pixel Studios", "version", "1.0"),
                    "instructions", INSTRUCTIONS)), s.id());
        }
        Reply gone = noSession(id, session);
        if (gone != null) return gone;
        McpSessionContext s = McpSessions.get(session);
        if (!request) return new Reply(202, null, null);   // notifications/initialized, cancelled, …: nothing to answer
        return switch (method) {
            case "ping" -> new Reply(200, result(id, new LinkedHashMap<>()), null);
            case "tools/list" -> new Reply(200, result(id, Util.obj("tools", McpToolbox.definitions())), null);
            case "tools/call" -> new Reply(200, call(s, id, params), null);
            default -> new Reply(200, error(id, NO_METHOD, "This server only offers tools (no " + method + ")."), null);
        };
    }

    /** The answer when the session header is missing (400) or names no open session (404: the client starts again), else null. */
    private static Reply noSession(Object id, String session) {
        if (session == null || session.isBlank()) return new Reply(400, error(id, INVALID, "No Mcp-Session-Id: send initialize first."), null);
        if (McpSessions.get(session) == null) return new Reply(404, error(id, INVALID, "That session has ended (or the studio restarted): send initialize again."), null);
        return null;
    }

    private static Map<String, Object> call(McpSessionContext s, Object id, Map<String, Object> params) {
        String name = Util.str(params, "name");
        Object args = params.get("arguments");
        if (args != null && !(args instanceof Map<?, ?>)) return error(id, BAD_PARAMS, "arguments must be an object.");
        Map<String, Object> a = args == null ? new LinkedHashMap<>() : Util.map(args);
        if (McpToolbox.offered().stream().noneMatch((t) -> t.name().equals(name))) {
            McpData.log(s.id(), name, false, 0, "not offered");
            return error(id, BAD_PARAMS, McpToolbox.whyNot(name));
        }
        long t0 = System.currentTimeMillis();
        AutopilotTools.Out o;
        try { o = McpToolbox.call(s, name, a); }
        catch (RuntimeException e) {
            Log.warn("MCP server: " + name + " failed", e);
            McpData.log(s.id(), name, false, System.currentTimeMillis() - t0, "failed: " + e.getMessage());
            return error(id, INTERNAL, "It failed: " + e.getMessage());
        }
        long ms = System.currentTimeMillis() - t0;
        String text = o.text() == null ? "" : o.text();
        McpData.log(s.id(), name, !o.error(), ms, o.error() ? text : name.equals(McpToolbox.SAVE_DRAFT.name()) ? "Kept a draft" : AutopilotToolOffering.summary(name, a));
        List<Object> content = new ArrayList<>(List.of(Util.obj("type", "text", "text", text)));
        for (Map<String, Object> p : s.takeSeen()) content.add(Util.obj("type", "image", "data", Util.str(p, AutopilotKeys.B64), "mimeType", Util.str(p, Keys.MIME)));
        return result(id, Util.obj("content", content, "isError", o.error()));
    }

    static Map<String, Object> result(Object id, Object r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        m.put("result", r);
        return m;
    }

    static Map<String, Object> error(Object id, int code, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        m.put("error", Util.obj("code", (long) code, "message", message));
        return m;
    }
}
