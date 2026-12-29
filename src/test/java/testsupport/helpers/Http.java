package testsupport.helpers;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Calls to the studio. Redirects are followed, as a browser would. */
public final class Http {
    private Http() {}

    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();

    /** An answer: the status, the bytes, and the JSON when it said it was JSON. */
    public record Res(int status, byte[] bytes, Map<String, java.util.List<String>> headers) {
        public String text() { return new String(bytes, StandardCharsets.UTF_8); }
        public String header(String name) {
            var l = headers.get(name.toLowerCase());
            return l == null || l.isEmpty() ? "" : l.get(0);
        }
        /** The answer as JSON. */
        public JsonValue json() {
            try {
                return JsonValue.parse(text());
            } catch (IllegalArgumentException e) {
                throw new AssertionError(status + ", not JSON: " + (text().length() > 300 ? text().substring(0, 300) : text()));
            }
        }
        /** The JSON answer's "error" text. */
        public String error() { return json().str("error"); }
        public boolean has(String part) { return text().contains(part); }
        @Override public String toString() { return status + " " + (text().length() > 800 ? text().substring(0, 800) + "…" : text()); }
    }

    public static Res call(String method, String path) { return call(method, path, null, Map.of()); }

    /** A call with a JSON body (null: no body). */
    public static Res call(String method, String path, Object body) { return call(method, path, body, Map.of()); }

    public static Res call(String method, String path, Object body, Map<String, String> headers) {
        Map<String, String> h = new LinkedHashMap<>(headers);
        byte[] data = null;
        if (body != null) {
            data = JsonValue.of(body).toString().getBytes(StandardCharsets.UTF_8);
            h.putIfAbsent("Content-Type", "application/json");
        }
        return send(TestEnvironment.B + path, method, data, h, 120);
    }

    /** A call with these bytes as the body. */
    public static Res raw(String method, String path, byte[] data, Map<String, String> headers) {
        return send(TestEnvironment.B + path, method, data, headers, 120);
    }

    /** Upload a file, naming it as the page does. */
    public static Res upload(String path, Path file) {
        try {
            return raw("POST", path, Files.readAllBytes(file), Map.of("X-Filename", file.getFileName().toString()));
        } catch (IOException e) {
            throw new AssertionError("cannot read " + file + ": " + e);
        }
    }

    /** Any address; fails the test when nothing answers. */
    public static Res send(String url, String method, byte[] data, Map<String, String> headers, int seconds) {
        try {
            return trySend(url, method, data, headers, seconds);
        } catch (IOException e) {
            throw new AssertionError(method + " " + url + " -> no answer: " + e);
        }
    }

    public static Res trySend(String url, String method, byte[] data, Map<String, String> headers, int seconds) throws IOException {
        HttpRequest.Builder r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds))
                .method(method, data == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach((k, v) -> { if (!v.isEmpty()) r.header(k, v); });
        // (2026-12-28) as the studio's page: a script that adds to the Catalog without details is refused. {"Origin": ""} acts as a script
        if (!headers.containsKey("Origin") && url.matches("https?://[^/]+/api/(images|audio|videos)(/.*)?")) r.header("Origin", url.substring(0, url.indexOf("/api/")));
        try {
            HttpResponse<byte[]> a = CLIENT.send(r.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Res(a.statusCode(), a.body(), a.headers().map());
        } catch (InterruptedException e) {
            throw new IOException("interrupted", e);
        }
    }
}
