package testsupport.helpers.standins;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;

/** A small web server that stands in for a real site, so no test ever goes outside. */
public abstract class StandIn {
    /** One request, and the ways to answer it. */
    public static final class Request {
        private final HttpExchange x;
        private final byte[] body;

        Request(HttpExchange x, byte[] body) {
            this.x = x;
            this.body = body;
        }

        public String method() { return x.getRequestMethod(); }
        /** The path with its query, as it was sent. */
        public String full() {
            String q = x.getRequestURI().getRawQuery();
            return x.getRequestURI().getRawPath() + (q == null ? "" : "?" + q);
        }
        /** The path without the query. */
        public String path() { return x.getRequestURI().getRawPath(); }
        public Map<String, String> query() { return Text.query(x.getRequestURI().getRawQuery()); }
        public String header(String name) { return x.getRequestHeaders().getFirst(name); }
        public byte[] body() { return body; }
        public String bodyText() { return new String(body, StandardCharsets.UTF_8); }
        /** A form body (a=1&b=2) as a map. */
        public Map<String, String> form() { return Text.query(bodyText()); }
        public JsonValue json() { return body.length == 0 ? JsonValue.obj() : JsonValue.parse(bodyText()); }

        public void send(Object json) { send(json, 200); }
        public void send(Object json, int code) { send(json, code, Map.of()); }
        /** A JSON answer (null: an empty one). */
        public void send(Object json, int code, Map<String, String> headers) {
            byte[] b = json == null ? new byte[0] : JsonValue.of(json).toString().getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().set("Content-Type", "application/json");
            headers.forEach((k, v) -> x.getResponseHeaders().set(k, v));
            write(code, b);
        }

        public void error(String message, int code) { send(JsonValue.obj("error", JsonValue.obj("message", message)), code); }

        /** A file. type may be null. */
        public void bytes(byte[] data, String type) { bytes(200, data, type); }
        public void bytes(int code, byte[] data, String type) {
            if (type != null) x.getResponseHeaders().set("Content-Type", type);
            write(code, data);
        }

        /** What a HEAD asks: how big a file is, without the file. */
        public void size(long bytes) {
            x.getResponseHeaders().set("Content-Length", String.valueOf(bytes));
            write(200, new byte[0]);
        }

        public void redirect(String to) {
            x.getResponseHeaders().set("Location", to);
            write(302, new byte[0]);
        }

        /** Close the connection with no answer at all. */
        public void drop() { x.close(); }

        private void write(int code, byte[] b) {
            try {
                x.sendResponseHeaders(code, b.length == 0 ? -1 : b.length);
                if (b.length > 0) try (OutputStream o = x.getResponseBody()) { o.write(b); }
                x.close();
            } catch (IOException gone) {
                x.close();   // the caller hung up
            }
        }
    }

    /** Answer one request (GET, POST, PUT…). */
    public abstract void handle(Request r) throws Exception;

    /** Listen on this port until the run ends (or the returned server is stopped). */
    public HttpServer serve(int port) {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            s.setExecutor(Executors.newCachedThreadPool(t -> {
                Thread th = new Thread(t, "stand-in-" + port);
                th.setDaemon(true);
                return th;
            }));
            s.createContext("/", x -> {
                try {
                    handle(new Request(x, x.getRequestBody().readAllBytes()));
                } catch (Throwable e) {
                    System.out.println("    (stand-in on " + port + " failed on " + x.getRequestURI() + ": " + e + ")");
                    x.close();
                }
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new AssertionError("a stand-in could not listen on port " + port + ": " + e);
        }
    }
}
