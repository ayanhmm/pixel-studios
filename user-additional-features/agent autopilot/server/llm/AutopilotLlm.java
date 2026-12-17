package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auto-pilot (2026-12-08, owner): one LLM call in the three API styles the providers speak. The chat keeps its messages
 * in one neutral form ({role: user | assistant | tool, text, calls: [{id, name, args}], call_id, images: [{mime, b64}]}),
 * so a chat can move from one provider to another between turns; each style turns it into its own request here.
 * Standard library only (java.net.http). Keys never leave this class except in the request's own header.
 */
public final class AutopilotLlm {
    private AutopilotLlm() {}

    /** What a call sends: the system text, the messages, the tools offered ({name, description, schema}). */
    public record Ask(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens, String cached) {
        public Ask(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens) { this(system, messages, tools, maxTokens, null); }
        /** The same request with other messages (the standing instructions and tools unchanged). */
        public Ask withMessages(List<Map<String, Object>> m) { return new Ask(system, m, tools, maxTokens, cached); }
        /** The same request leaning on the provider's saved copy of the instructions and tools (Gemini cachedContent): they aren't sent again. */
        public Ask withCached(String handle) { return new Ask(system, messages, tools, maxTokens, handle); }
    }

    /** What came back: text, tool calls, token counts, the provider's own content blocks (Anthropic: thinking blocks
     *  must go back unchanged to the same model), and the rate-limit headers it sent. */
    public record Answer(String text, List<Map<String, Object>> calls, long tokensIn, long tokensOut, List<Object> raw, Map<String, String> headers) {}

    /** A failed call, sorted so the router knows what to do: limit (rest it), context (too long for it), auth (key
     *  refused), refused (the model declined), provider (its side failed), network, bad (our request was wrong). */
    public static final class Fail extends Exception {
        private static final long serialVersionUID = 1L;
        final String kind; public final int status; final long retryMs; final transient Map<String, String> headers;
        Fail(String kind, int status, String message, long retryMs, Map<String, String> headers) {
            super(message); this.kind = kind; this.status = status; this.retryMs = retryMs; this.headers = headers == null ? Map.of() : headers;
        }
    }

    static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(20)).build();


    static Answer call(String style, String baseUrl, String key, String model, Ask ask, int timeoutSeconds) throws Fail {
        try {
            return switch (style) {
                case "anthropic" -> AutopilotLlmShapes.anthropic(baseUrl, key, model, ask, timeoutSeconds);
                case "gemini" -> AutopilotLlmShapes.gemini(baseUrl, key, model, ask, timeoutSeconds);
                default -> AutopilotLlmShapes.openai(baseUrl, key, model, ask, timeoutSeconds);
            };
        } catch (Fail f) { throw clean(f, key); }
    }

    /** A provider's error text never carries the key (some echo it back): the key itself, Bearer values and token=… are blanked. */
    static Fail clean(Fail f, String key) {
        String m = f.getMessage() == null ? "" : f.getMessage();
        if (key != null && key.length() >= 4) m = m.replace(key, "•••");
        m = Net.redact(m).replaceAll("\\b(sk|gsk|AIza|csk)[-_A-Za-z0-9]{12,}", "•••");
        Fail out = new Fail(f.kind, f.status, m, f.retryMs, f.headers);
        out.setStackTrace(f.getStackTrace());
        return out;
    }

    // ------------------------------------------------------------ OpenAI style (most providers, local models, FreeLLMAPI)

    // ------------------------------------------------------------ Anthropic (Messages API)

    // ------------------------------------------------------------ Gemini (generateContent)

    /** The models a provider lists (ids), for Connections → AI agents → Models → Fetch the list. */
    public static List<String> models(String style, String base, String key) throws Fail {
        try { return modelsOf(style, base, key); } catch (Fail f) { throw clean(f, key); }
    }

    private static List<String> modelsOf(String style, String base, String key) throws Fail {
        Map<String, String> h = new LinkedHashMap<>();
        String url;
        switch (style) {
            case "anthropic" -> { h.put("x-api-key", key); h.put("anthropic-version", AutopilotLlmShapes.ANTHROPIC_VERSION); url = trim(base) + "/models?limit=1000"; }
            case "gemini" -> { h.put("x-goog-api-key", key); url = trim(base) + "/models?pageSize=1000"; }
            default -> { if (!key.isBlank()) h.put(Keys.AUTHORIZATION, "Bearer " + key); url = trim(base) + "/models"; }
        }
        Res r = send("GET", url, h, null, 30);
        Map<String, Object> d = r.json();
        List<String> out = new ArrayList<>();
        for (Map<String, Object> m : Util.maps(d.get(style.equals("gemini") ? "models" : "data"))) {
            String id = style.equals("gemini") ? Util.str(m, Keys.NAME).replaceFirst("^models/", "") : Util.str(m, Keys.ID);
            if (style.equals("gemini") && !Util.list(m.get(AutopilotKeys.SUPPORTED_GENERATION_METHODS)).contains("generateContent")) continue;
            if (!id.isBlank()) out.add(id);
        }
        if (out.isEmpty()) for (Map<String, Object> m : Util.maps(d.get(Keys.MODELS))) if (!Util.str(m, Keys.ID).isBlank()) out.add(Util.str(m, Keys.ID));   // (some local servers)
        return out;
    }

    // ------------------------------------------------------------ HTTP
    record Res(int status, Map<String, String> headers, String text) {
        Map<String, Object> json() throws Fail {
            try { return Util.map(Json.parse(text)); }
            catch (RuntimeException e) { throw new Fail("provider", status, "The answer wasn't JSON: " + Util.cut(text, 200), 0, headers); }
        }
    }

    static String trim(String base) { return base.replaceAll("/+$", ""); }

    static Res post(String url, Map<String, String> h, Map<String, Object> body, int timeout) throws Fail {
        return send("POST", url, h, Json.write(body), timeout);
    }

    private static Res send(String method, String url, Map<String, String> h, String body, int timeout) throws Fail {
        HttpResponse<String> r;
        Map<String, String> headers = new LinkedHashMap<>();
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeout))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            if (body != null) b.header("Content-Type", "application/json");
            h.forEach(b::header);
            // (2026-12-12) asked without blocking, so Stop cancels a call that would run for minutes
            java.util.concurrent.CompletableFuture<HttpResponse<String>> f = CLIENT.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            while (true) {
                if (StopSignal.stopped()) { f.cancel(true); throw new Fail("stopped", 0, "Stopped", 0, null); }
                try { r = f.get(250, java.util.concurrent.TimeUnit.MILLISECONDS); break; }
                catch (java.util.concurrent.TimeoutException wait) { /* still waiting: look at Stop again */ }
                catch (java.util.concurrent.ExecutionException e) {
                    Throwable c = e.getCause() == null ? e : e.getCause();
                    if (c instanceof java.net.http.HttpTimeoutException) throw new IOException("timed out after " + timeout + " s");
                    throw c instanceof IOException io ? io : new IOException(c.getMessage() == null ? c.getClass().getSimpleName() : c.getMessage());
                }
            }
            r.headers().map().forEach((k, v) -> { if (!v.isEmpty()) headers.put(k.toLowerCase(Locale.ROOT), v.get(0)); });
        } catch (IOException | IllegalArgumentException e) {
            throw new Fail("network", 0, "Couldn't reach it: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()), 0, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Fail("network", 0, "Stopped", 0, null);
        }
        int s = r.statusCode();
        String text = r.body() == null ? "" : r.body();
        if (s >= 200 && s < 300) return new Res(s, headers, text);
        throw classify(s, text, headers);
    }

    /** An error answer, sorted (status first, then the words, since providers say "context" and "quota" differently). */
    static Fail classify(int s, String text, Map<String, String> headers) {
        String low = text.toLowerCase(Locale.ROOT), msg = errorMessage(text);
        long retry = retryMs(headers, text);
        boolean ctx = low.contains("context length") || low.contains("context_length") || low.contains("maximum context") || low.contains("too many tokens")
                || low.contains("prompt is too long") || low.contains("request too large") || low.contains("input is too long") || low.contains("reduce the length");
        if (s == 413 || (s == 400 && ctx)) return new Fail("context", s, msg, 0, headers);
        if (s == 429 || s == 402 || low.contains("quota") || low.contains("rate limit") || low.contains("resource_exhausted")) return new Fail("limit", s, msg, retry, headers);
        if (s == 401 || s == 403) return new Fail("auth", s, msg, 0, headers);
        if (s == 404) return new Fail("missing", s, msg, 0, headers);
        if (s >= 500) return new Fail("provider", s, msg, retry, headers);
        return new Fail("bad", s, msg, 0, headers);
    }

    private static String errorMessage(String text) {
        try {
            Map<String, Object> d = Util.map(Json.parse(text));
            Object e = d.get(Keys.ERROR);
            if (e instanceof Map<?, ?>) { String m = Util.str(Util.map(e), Keys.MESSAGE); if (!m.isBlank()) return Util.cut(m, 400); }
            if (e instanceof String s) return Util.cut(s, 400);
            if (!Util.str(d, Keys.MESSAGE).isBlank()) return Util.cut(Util.str(d, Keys.MESSAGE), 400);
        } catch (RuntimeException ignored) { /* not JSON */ }
        return Util.cut(text.strip(), 400);
    }

    /** How long the provider says to wait: Retry-After (seconds or a date), a reset header, or "retryDelay": "35s" in the body. */
    static long retryMs(Map<String, String> h, String text) {
        String ra = h.getOrDefault("retry-after", "");
        if (ra.matches("\\d+(\\.\\d+)?")) return (long) (Double.parseDouble(ra) * 1000);
        long reset = Math.max(durationMs(h.getOrDefault("x-ratelimit-reset-requests", "")), durationMs(h.getOrDefault("x-ratelimit-reset-tokens", "")));
        if (reset > 0) return reset;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"retryDelay\"\\s*:\\s*\"(\\d+(?:\\.\\d+)?)s\"").matcher(text == null ? "" : text);
        if (m.find()) return (long) (Double.parseDouble(m.group(1)) * 1000);
        String ar = h.getOrDefault("anthropic-ratelimit-requests-reset", "");
        if (!ar.isBlank()) try { return Math.max(0, java.time.OffsetDateTime.parse(ar).toInstant().toEpochMilli() - System.currentTimeMillis()); } catch (RuntimeException ignored) { /* not a date */ }
        return 0;
    }

    /** "1m30.5s", "45s", "250ms", "2h" → milliseconds (0 when it isn't one). */
    static long durationMs(String s) {
        if (s == null || s.isBlank()) return 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)(ms|h|m|s)").matcher(s);
        double ms = 0; boolean any = false;
        while (m.find()) {
            any = true;
            double v = Double.parseDouble(m.group(1));
            ms += switch (m.group(2)) { case "ms" -> v; case "s" -> v * 1000; case "m" -> v * 60_000; default -> v * 3_600_000; };
        }
        if (!any && s.matches("\\d+(\\.\\d+)?")) return (long) (Double.parseDouble(s) * 1000);
        return (long) ms;
    }

    /** A tool call's arguments as the model wrote them (a JSON string in the OpenAI style); unreadable → {_unreadable: text}. */
    static Map<String, Object> args(Object v) {
        if (v instanceof Map<?, ?>) return Util.map(v);
        String s = v == null ? "" : v.toString();
        if (s.isBlank()) return new LinkedHashMap<>();
        try { return Util.map(Json.parse(s)); } catch (RuntimeException e) { return Util.obj(AutopilotKeys._UNREADABLE, Util.cut(s, 2000)); }
    }
}
