package pixelstudios.addons.autopilot.mcp.bridge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * For assistants that start a local MCP server as a program and talk to it over stdin and stdout (Claude Desktop):
 * stdio-bridge.sh runs this, and it passes each line (one JSON-RPC message) to the studio's MCP server at
 * http://127.0.0.1:&lt;port&gt;/mcp and writes back what it answers, one line each. It holds no tools itself; the studio
 * must be running with the MCP server on. When the studio restarted (the session ended), it opens a new session with
 * the assistant's own initialize and sends the message again.
 *
 * <p>Usage: {@code stdio-bridge.sh [--port 8766]}. Only Java's own library: it runs on its own, outside the studio.
 */
public final class McpStdioBridge {
    private McpStdioBridge() {}

    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\"|-?\\d+(?:\\.\\d+)?|null)");
    private static final Pattern METHOD = Pattern.compile("\"method\"\\s*:\\s*\"initialize\"");

    public static void main(String[] args) throws IOException {
        int port = 8766;
        for (int i = 0; i + 1 < args.length; i++) if (args[i].equals("--port")) port = Integer.parseInt(args[i + 1]);
        URI uri = URI.create("http://127.0.0.1:" + port + "/mcp");
        HttpClient http = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).connectTimeout(Duration.ofSeconds(5)).build();
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String session = null, hello = null, line;
        while ((line = in.readLine()) != null) {
            if (line.isBlank()) continue;
            boolean init = METHOD.matcher(line).find();
            if (init) { hello = line; session = null; }
            try {
                HttpResponse<String> r = post(http, uri, line, session);
                if (r.statusCode() == 404 && !init && hello != null) {   // the studio restarted: a new session, then the message again
                    HttpResponse<String> again = post(http, uri, hello, null);
                    session = again.headers().firstValue("Mcp-Session-Id").orElse(null);
                    post(http, uri, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", session);
                    r = post(http, uri, line, session);
                }
                if (init) session = r.headers().firstValue("Mcp-Session-Id").orElse(session);
                String body = r.body() == null ? "" : r.body().strip();
                if (!body.isEmpty()) out.println(body.replace("\n", " "));
            } catch (ConnectException e) {
                answer(out, line, "Pixel Studios isn't running, or its MCP server is off: start the studio and turn it on in Site Settings → Auto-pilot → MCP server (port " + port + ").");
            } catch (IOException e) {
                answer(out, line, "The studio's MCP server didn't answer: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static HttpResponse<String> post(HttpClient http, URI uri, String body, String session) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(10)).header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream").POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (session != null) b.header("Mcp-Session-Id", session);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** An error answer to a request (a notification gets none). */
    private static void answer(PrintStream out, String line, String message) {
        Matcher m = ID.matcher(line);
        if (!m.find()) { System.err.println(message); return; }
        out.println("{\"jsonrpc\":\"2.0\",\"id\":" + m.group(1) + ",\"error\":{\"code\":-32000,\"message\":\"" + message.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}}");
    }

}
