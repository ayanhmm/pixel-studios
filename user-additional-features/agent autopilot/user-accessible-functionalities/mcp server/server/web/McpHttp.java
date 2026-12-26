package pixelstudios.addons.autopilot.mcp.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import pixelstudios.addons.autopilot.mcp.dao.McpData;
import pixelstudios.addons.autopilot.mcp.service.McpProtocol;
import pixelstudios.addons.autopilot.mcp.service.McpSessions;
import pixelstudios.util.Json;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The MCP server's own listener (2026-12-24, the owner: "listening only on my own machine"): MCP's Streamable HTTP
 * transport at http://127.0.0.1:&lt;port&gt;/mcp, on the loopback address only, while the owner has it on. Each POST is one
 * JSON-RPC message (or a batch) answered with JSON; GET (a stream of the server's own messages) isn't offered; DELETE
 * ends a session. A request naming another host, or coming from a web page of another site, is refused, so a page in
 * the browser can't reach the studio through it.
 */
public final class McpHttp {
    private McpHttp() {}

    static final int MOST_BYTES = 4 * 1024 * 1024;
    static final String SESSION = "Mcp-Session-Id", VERSION = "MCP-Protocol-Version";

    private static HttpServer server;
    private static ExecutorService workers;
    private static int at;
    private static String problem = "";

    /** Starts, stops or moves the listener to match the settings (at start, and when the owner changes them). */
    public static synchronized void apply() {
        Map<String, Object> s = McpData.settings();
        boolean on = McpData.on(s);
        int port = McpData.port(s);
        if (server != null && (!on || port != at)) stop();
        if (!on) { problem = ""; return; }
        if (server != null) return;
        try {
            HttpServer h = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 16);
            ExecutorService w = Executors.newFixedThreadPool(8, (r) -> { Thread t = new Thread(r, "mcp-server"); t.setDaemon(true); return t; });
            h.createContext("/", McpHttp::handle);
            h.setExecutor(w);
            h.start();
            server = h; workers = w; at = port; problem = "";
            Log.info("MCP server: listening at http://127.0.0.1:" + port + "/mcp");
        } catch (IOException | RuntimeException e) {
            problem = "Port " + port + " can't be used (" + e.getMessage() + "): pick another port.";
            Log.warn("MCP server: " + problem);
        }
    }

    public static synchronized void stop() {
        if (server == null) return;
        server.stop(0);
        workers.shutdownNow();
        server = null; workers = null;
        McpSessions.endAll();
        Log.info("MCP server: stopped");
    }

    /** {running, port, problem}. */
    public static synchronized Map<String, Object> status() {
        return Util.obj("running", server != null, "port", (long) (server != null ? at : McpData.port(McpData.settings())), "problem", problem);
    }

    static synchronized int port() { return at; }

    static void handle(HttpExchange ex) {
        try (ex) {
            String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            if (!ex.getRequestURI().getPath().equals("/mcp")) { send(ex, 404, Util.obj("error", "The MCP server is at /mcp."), null); return; }
            if (!localHost(ex.getRequestHeaders().getFirst("Host")) || !okOrigin(ex.getRequestHeaders().getFirst("Origin"))) {
                send(ex, 403, Util.obj("error", "Only an assistant on this computer may connect, at http://127.0.0.1:" + port() + "/mcp."), null);
                return;
            }
            String asked = ex.getRequestHeaders().getFirst(VERSION);
            if (asked != null && !McpProtocol.VERSIONS.contains(asked)) { send(ex, 400, Util.obj("error", "Unsupported MCP-Protocol-Version " + asked + "."), null); return; }
            String session = ex.getRequestHeaders().getFirst(SESSION);
            switch (method) {
                case "POST" -> post(ex, session);
                case "DELETE" -> { boolean ended = McpSessions.end(session); ex.sendResponseHeaders(ended ? 204 : 404, -1); }
                default -> { ex.getResponseHeaders().set("Allow", "POST, DELETE"); ex.sendResponseHeaders(405, -1); }
            }
        } catch (IOException | RuntimeException e) {
            Log.warn("MCP server: a request failed", e);
        }
    }

    private static void post(HttpExchange ex, String session) throws IOException {
        String type = String.valueOf(ex.getRequestHeaders().getFirst("Content-Type")).toLowerCase(Locale.ROOT);
        if (!type.startsWith("application/json")) { send(ex, 415, Util.obj("error", "Send JSON (Content-Type: application/json)."), null); return; }
        byte[] raw;
        try (InputStream in = ex.getRequestBody()) { raw = in.readNBytes(MOST_BYTES + 1); }
        if (raw.length > MOST_BYTES) { send(ex, 413, Util.obj("error", "That message is too big (4 MB at most)."), null); return; }
        Object msg;
        try { msg = Json.parse(new String(raw, StandardCharsets.UTF_8)); } catch (RuntimeException e) { msg = null; }
        McpProtocol.Reply r = McpProtocol.handle(msg, session);
        send(ex, r.status(), r.body(), r.session());
    }

    private static void send(HttpExchange ex, int status, Object body, String session) throws IOException {
        if (session != null) ex.getResponseHeaders().set(SESSION, session);
        if (body == null) { ex.sendResponseHeaders(status, -1); return; }
        byte[] b = Json.write(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, b.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    }

    /** The Host header names this computer (127.0.0.1, localhost or ::1, on our port or none): DNS rebinding is refused. */
    static boolean localHost(String host) {
        if (host == null) return false;
        String h = host.strip().toLowerCase(Locale.ROOT), p = ":" + port();
        for (String name : List.of("127.0.0.1", "localhost", "[::1]")) if (h.equals(name) || h.equals(name + p)) return true;
        return false;
    }

    /** No Origin (an assistant's own request), or one of this computer's addresses on our port; a web page elsewhere is refused. */
    static boolean okOrigin(String origin) {
        if (origin == null || origin.isBlank()) return true;
        String o = origin.strip().toLowerCase(Locale.ROOT), p = ":" + port();
        for (String name : List.of("http://127.0.0.1", "http://localhost", "http://[::1]")) if (o.equals(name + p)) return true;
        return false;
    }
}
