package pixelstudios.addons.autopilot.mcp.service;

import pixelstudios.util.Util;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The MCP sessions open now (2026-12-24). Each AI assistant that connects gets one at initialize, with its own working
 * space ({@link McpSessionContext}); it ends when the assistant ends it, after an hour unused, or when the studio stops.
 */
public final class McpSessions {
    private McpSessions() {}

    static final long IDLE_MS = 60 * 60 * 1000L;
    static final int MOST = 50;
    private static final Map<String, McpSessionContext> OPEN = new ConcurrentHashMap<>();

    /** A new session; the oldest unused one goes when there are too many. */
    public static McpSessionContext open() {
        tidy();
        if (OPEN.size() >= MOST) OPEN.values().stream().max((a, b) -> Long.compare(a.idleMs(), b.idleMs())).ifPresent((s) -> OPEN.remove(s.id()));
        McpSessionContext s = new McpSessionContext("mcp-" + Util.hex(8));
        OPEN.put(s.id(), s);
        return s;
    }

    /** The session with this id, or null (never opened, ended, or gone after an hour unused). */
    public static McpSessionContext get(String id) {
        tidy();
        McpSessionContext s = id == null ? null : OPEN.get(id);
        if (s != null) s.touch();
        return s;
    }

    public static boolean end(String id) { return id != null && OPEN.remove(id) != null; }
    public static void endAll() { OPEN.clear(); }
    public static int count() { tidy(); return OPEN.size(); }

    private static void tidy() { OPEN.values().removeIf((s) -> s.idleMs() > IDLE_MS); }
}
