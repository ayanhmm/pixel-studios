package pixelstudios;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/** Talking to Instagram and Google: one request at a time, no redirects followed, errors as PubError. */
final class Net {
    private Net() {}

    /** A publishing problem with a message meant for the user. */
    static final class PubError extends Exception {
        private static final long serialVersionUID = 1L;
        /** True when the sign-in itself is the problem (expired, revoked, password changed): the user must reconnect. */
        final boolean auth;

        PubError(String m) { this(m, false); }

        PubError(String m, boolean auth) {
            super(redact(m));   // (2026-12-02 #31) a message never carries a token, whatever echoed it
            this.auth = auth;
        }
    }

    /** (code review 2026-12-02 #35) A download written to a file, stopped once it passes limit bytes (tooBig says why). */
    static void copyCapped(java.io.InputStream in, java.nio.file.Path to, long limit, String tooBig) throws IOException {
        try (in; var out = java.nio.file.Files.newOutputStream(to)) {
            byte[] buf = new byte[65536];
            long n = 0;
            for (int k; (k = in.read(buf)) > 0; ) {
                n += k;
                if (n > limit) throw new IOException(tooBig);
                out.write(buf, 0, k);
            }
        }
    }

    /** (code review 2026-12-02 #35) The answer when bringing something in from a site fails: the site out of reach (502),
     *  a wrong request (400), the save itself (502), or the studio stopping (500). */
    static Api.Resp saveFailed(Exception e, String site) {
        if (e instanceof PubError) return Api.Resp.err(502, "Couldn't reach " + site + ": " + e.getMessage());
        if (e instanceof IllegalArgumentException) return Api.Resp.err(400, e.getMessage());
        if (e instanceof InterruptedException) { Thread.currentThread().interrupt(); return Api.Resp.err(500, "Interrupted"); }
        return Api.Resp.err(502, "Couldn't save it: " + e.getMessage());
    }

    /** A message with every token, secret and code cut out (an address or an answer that echoes one). */
    static String redact(String m) {
        if (m == null) return null;
        return m.replaceAll("(?i)((?:access_token|refresh_token|client_secret|id_token|code|token)=)[^&\\s\"']+", "$1…")
                .replaceAll("(?i)(Bearer|OAuth)\\s+[A-Za-z0-9._~+/=-]{8,}", "$1 …");
    }

    record Res(int status, Map<String, String> headers, byte[] body) {
        String header(String name) { return headers.getOrDefault(name.toLowerCase(java.util.Locale.ROOT), ""); }
    }

    static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)   // YouTube answers 308 while an upload is unfinished
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    static Res request(String method, String url, Map<String, String> headers, HttpRequest.BodyPublisher body, int timeoutSeconds)
            throws PubError {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeoutSeconds))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : body);
            if (headers != null) headers.forEach(b::header);
            HttpResponse<byte[]> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            Map<String, String> h = new LinkedHashMap<>();
            r.headers().map().forEach((k, v) -> { if (!v.isEmpty()) h.put(k.toLowerCase(java.util.Locale.ROOT), v.get(0)); });
            return new Res(r.statusCode(), h, r.body());
        } catch (IOException | IllegalArgumentException e) {
            throw new PubError("Network error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PubError("Interrupted");
        }
    }

    static HttpRequest.BodyPublisher bytes(byte[] b) { return HttpRequest.BodyPublishers.ofByteArray(b); }

    static String form(Map<String, String> params) {
        StringJoiner j = new StringJoiner("&");
        params.forEach((k, v) -> j.add(enc(k) + "=" + enc(v)));
        return j.toString();
    }

    static String enc(String s) { return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8); }

    /** The JSON answer, or a PubError saying what went wrong (with Meta's own error code when it gives one). */
    static Map<String, Object> jsonOrError(Res r, String who) throws PubError {
        String text = new String(r.body(), StandardCharsets.UTF_8);
        Map<String, Object> obj = new LinkedHashMap<>();
        try {
            Object v = Json.parse(text.isBlank() ? "{}" : text);
            if (v instanceof Map) obj = U.map(v);
        } catch (IllegalArgumentException ignored) { /* not JSON */ }
        if (r.status() >= 200 && r.status() < 300) return obj;
        Object err = obj.get("error");
        String msg;
        // The sign-in is the problem: HTTP 401, Meta's code 190 (bad/expired token) or 102 (session), Google's invalid_grant.
        boolean auth = r.status() == 401 || "invalid_grant".equals(String.valueOf(err))
                || (err instanceof Map<?, ?> em && (List.of("190", "102").contains(String.valueOf(em.get("code")))));
        if (err instanceof Map<?, ?>) {
            Map<String, Object> e = U.map(err);
            msg = U.truthy(e, "message") ? U.str(e, "message") : Json.write(e);
            Object code = e.get("code");
            if (code != null && !(code instanceof Number n && n.longValue() == r.status())) msg = "(code " + code + ") " + msg;   // e.g. 190 = bad token
        } else if (U.truthy(obj, "error_description")) {
            msg = U.str(obj, "error_description");
        } else if (err != null) {
            msg = err.toString();
        } else {
            msg = text.length() > 300 ? text.substring(0, 300) : text;
        }
        throw new PubError(who + " " + r.status() + ": " + msg, auth);
    }
}
