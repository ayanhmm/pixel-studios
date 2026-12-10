package pixelstudios;

import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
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
 * Auto-pilot (2026-12-08, Ayan): one LLM call in the three API styles the providers speak. The chat keeps its messages
 * in one neutral form ({role: user | assistant | tool, text, calls: [{id, name, args}], call_id, images: [{mime, b64}]}),
 * so a chat can move from one provider to another between turns; each style turns it into its own request here.
 * Standard library only (java.net.http). Keys never leave this class except in the request's own header.
 */
final class ApLlm {
    private ApLlm() {}

    /** What a call sends: the system text, the messages, the tools offered ({name, description, schema}). */
    record Ask(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens) {}

    /** What came back: text, tool calls, token counts, the provider's own content blocks (Anthropic: thinking blocks
     *  must go back unchanged to the same model), and the rate-limit headers it sent. */
    record Answer(String text, List<Map<String, Object>> calls, long tokensIn, long tokensOut, List<Object> raw, Map<String, String> headers) {}

    /** A failed call, sorted so the router knows what to do: limit (rest it), context (too long for it), auth (key
     *  refused), refused (the model declined), provider (its side failed), network, bad (our request was wrong). */
    static final class Fail extends Exception {
        private static final long serialVersionUID = 1L;
        final String kind; final int status; final long retryMs; final transient Map<String, String> headers;
        Fail(String kind, int status, String message, long retryMs, Map<String, String> headers) {
            super(message); this.kind = kind; this.status = status; this.retryMs = retryMs; this.headers = headers == null ? Map.of() : headers;
        }
    }

    static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(20)).build();

    /** Anthropic's API version header (2026-10-21: no temperature, adaptive thinking by default). */
    static final String ANTHROPIC_VERSION = "2026-10-21";

    static Answer call(String style, String baseUrl, String key, String model, Ask ask, int timeoutSeconds) throws Fail {
        try {
            return switch (style) {
                case "anthropic" -> anthropic(baseUrl, key, model, ask, timeoutSeconds);
                case "gemini" -> gemini(baseUrl, key, model, ask, timeoutSeconds);
                default -> openai(baseUrl, key, model, ask, timeoutSeconds);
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
    private static Answer openai(String base, String key, String model, Ask ask, int timeout) throws Fail {
        List<Object> msgs = new ArrayList<>();
        if (!ask.system().isBlank()) msgs.add(U.obj("role", "system", "content", ask.system()));
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            if (role.equals("tool")) { msgs.add(U.obj("role", "tool", "tool_call_id", U.str(m, "call_id"), "content", U.str(m, "text"))); continue; }
            if (role.equals("assistant")) {
                Map<String, Object> a = U.obj("role", "assistant", "content", U.str(m, "text").isEmpty() ? null : U.str(m, "text"));
                List<Object> calls = new ArrayList<>();
                for (Map<String, Object> c : U.maps(m.get("calls")))
                    calls.add(U.obj("id", U.str(c, "id"), "type", "function", "function", U.obj("name", U.str(c, "name"), "arguments", Json.write(U.map(c.get("args"))))));
                if (!calls.isEmpty()) a.put("tool_calls", calls);
                if (a.get("content") == null && calls.isEmpty()) a.put("content", "");
                msgs.add(a);
                continue;
            }
            List<Map<String, Object>> imgs = U.maps(m.get("images"));
            if (imgs.isEmpty()) { msgs.add(U.obj("role", "user", "content", U.str(m, "text"))); continue; }
            List<Object> parts = new ArrayList<>(List.of(U.obj("type", "text", "text", U.str(m, "text"))));
            for (Map<String, Object> i : imgs) parts.add(U.obj("type", "image_url", "image_url", U.obj("url", "data:" + U.str(i, "mime") + ";base64," + U.str(i, "b64"))));
            msgs.add(U.obj("role", "user", "content", parts));
        }
        Map<String, Object> body = U.obj("model", model, "messages", msgs, "max_tokens", (long) ask.maxTokens());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj("type", "function", "function", U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "parameters", t.get("schema"))));
            body.put("tools", tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        if (!key.isBlank()) h.put("Authorization", "Bearer " + key);
        Res r = post(trim(base) + "/chat/completions", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> msg = U.map(U.map(U.list(d.get("choices")).isEmpty() ? null : U.list(d.get("choices")).get(0)).get("message"));
        if (msg.isEmpty()) throw new Fail("provider", r.status(), "The answer had no message: " + U.cut(r.text(), 300), 0, r.headers());
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> c : U.maps(msg.get("tool_calls"))) {
            Map<String, Object> f = U.map(c.get("function"));
            calls.add(U.obj("id", U.str(c, "id").isEmpty() ? U.newId("call") : U.str(c, "id"), "name", U.str(f, "name"), "args", args(f.get("arguments"))));
        }
        Map<String, Object> usage = U.map(d.get("usage"));
        return new Answer(U.str(msg, "content"), calls, (long) U.num(usage, "prompt_tokens"), (long) U.num(usage, "completion_tokens"), null, r.headers());
    }

    // ------------------------------------------------------------ Anthropic (Messages API)
    private static Answer anthropic(String base, String key, String model, Ask ask, int timeout) throws Fail {
        List<Map<String, Object>> msgs = new ArrayList<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            Map<String, Object> block;
            List<Object> content = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                content.add(U.obj("type", "tool_result", "tool_use_id", U.str(m, "call_id"), "content", U.str(m, "text")));
            } else if (role.equals("assistant")) {
                List<Object> raw = U.list(m.get("raw"));
                if (!raw.isEmpty() && U.str(m, "raw_style").equals("anthropic") && U.str(m, "raw_model").equals(model)) content.addAll(raw);   // its own blocks, thinking included, unchanged
                else {
                    if (!U.str(m, "text").isEmpty()) content.add(U.obj("type", "text", "text", U.str(m, "text")));
                    for (Map<String, Object> c : U.maps(m.get("calls"))) content.add(U.obj("type", "tool_use", "id", U.str(c, "id"), "name", U.str(c, "name"), "input", U.map(c.get("args"))));
                }
                if (content.isEmpty()) content.add(U.obj("type", "text", "text", "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get("images"))) content.add(U.obj("type", "image", "source", U.obj("type", "base64", "media_type", U.str(i, "mime"), "data", U.str(i, "b64"))));
                content.add(U.obj("type", "text", "text", U.str(m, "text").isEmpty() ? "…" : U.str(m, "text")));
            }
            Map<String, Object> last = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            if (last != null && U.str(last, "role").equals(role)) { U.list(last.get("content")).addAll(content); continue; }   // tool results of one turn go back in one message
            block = U.obj("role", role, "content", content);
            msgs.add(block);
        }
        Map<String, Object> body = U.obj("model", model, "max_tokens", (long) ask.maxTokens(), "messages", msgs, "cache_control", U.obj("type", "ephemeral"));
        if (!ask.system().isBlank()) body.put("system", ask.system());
        if (!ask.tools().isEmpty()) {
            List<Object> tools = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) tools.add(U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "input_schema", t.get("schema")));
            body.put("tools", tools);
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-api-key", key);
        h.put("anthropic-version", ANTHROPIC_VERSION);
        Res r = post(trim(base) + "/messages", h, body, timeout);
        Map<String, Object> d = r.json();
        if (U.str(d, "stop_reason").equals("refusal")) throw new Fail("refused", r.status(), "The model declined this request.", 0, r.headers());
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> b : U.maps(d.get("content"))) {
            if (U.str(b, "type").equals("text")) { if (text.length() > 0) text.append("\n"); text.append(U.str(b, "text")); }
            if (U.str(b, "type").equals("tool_use")) calls.add(U.obj("id", U.str(b, "id"), "name", U.str(b, "name"), "args", U.map(b.get("input"))));
        }
        Map<String, Object> usage = U.map(d.get("usage"));
        long in = (long) (U.num(usage, "input_tokens") + U.num(usage, "cache_read_input_tokens") + U.num(usage, "cache_creation_input_tokens"));
        return new Answer(text.toString(), calls, in, (long) U.num(usage, "output_tokens"), U.list(d.get("content")), r.headers());
    }

    // ------------------------------------------------------------ Gemini (generateContent)
    private static Answer gemini(String base, String key, String model, Ask ask, int timeout) throws Fail {
        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, String> callNames = new LinkedHashMap<>();
        for (Map<String, Object> m : ask.messages()) {
            String role = U.str(m, "role");
            List<Object> parts = new ArrayList<>();
            if (role.equals("tool")) {
                role = "user";
                parts.add(U.obj("functionResponse", U.obj("name", callNames.getOrDefault(U.str(m, "call_id"), U.str(m, "name")), "response", U.obj("result", U.str(m, "text")))));
            } else if (role.equals("assistant")) {
                role = "model";
                List<Object> raw = U.list(m.get("raw"));
                if (!raw.isEmpty() && U.str(m, "raw_style").equals("gemini") && U.str(m, "raw_model").equals(model)) parts.addAll(raw);   // its own parts (thought signatures kept)
                else {
                    if (!U.str(m, "text").isEmpty()) parts.add(U.obj("text", U.str(m, "text")));
                    // (2026-12-09, found testing: a chat that moved to a Gemini model mid-way was refused, "Function call is missing a
                    // thought_signature") calls another model made carry the placeholder signature Google documents for them
                    boolean first = true;
                    for (Map<String, Object> c : U.maps(m.get("calls"))) {
                        Map<String, Object> part = U.obj("functionCall", U.obj("name", U.str(c, "name"), "args", U.map(c.get("args"))));
                        if (first) part.put("thoughtSignature", "skip_thought_signature_validator");
                        first = false;
                        parts.add(part);
                    }
                }
                for (Map<String, Object> c : U.maps(m.get("calls"))) callNames.put(U.str(c, "id"), U.str(c, "name"));
                if (parts.isEmpty()) parts.add(U.obj("text", "…"));
            } else {
                for (Map<String, Object> i : U.maps(m.get("images"))) parts.add(U.obj("inlineData", U.obj("mimeType", U.str(i, "mime"), "data", U.str(i, "b64"))));
                parts.add(U.obj("text", U.str(m, "text").isEmpty() ? "…" : U.str(m, "text")));
            }
            Map<String, Object> last = contents.isEmpty() ? null : contents.get(contents.size() - 1);
            if (last != null && U.str(last, "role").equals(role)) { U.list(last.get("parts")).addAll(parts); continue; }
            contents.add(U.obj("role", role, "parts", parts));
        }
        Map<String, Object> body = U.obj("contents", contents, "generationConfig", U.obj("maxOutputTokens", (long) ask.maxTokens()));
        if (!ask.system().isBlank()) body.put("systemInstruction", U.obj("parts", List.of(U.obj("text", ask.system()))));
        if (!ask.tools().isEmpty()) {
            List<Object> fns = new ArrayList<>();
            for (Map<String, Object> t : ask.tools()) fns.add(U.obj("name", U.str(t, "name"), "description", U.str(t, "description"), "parameters", t.get("schema")));
            body.put("tools", List.of(U.obj("functionDeclarations", fns)));
        }
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        Res r = post(trim(base) + "/models/" + model + ":generateContent", h, body, timeout);
        Map<String, Object> d = r.json();
        Map<String, Object> cand = U.map(U.list(d.get("candidates")).isEmpty() ? null : U.list(d.get("candidates")).get(0));
        if (cand.isEmpty()) throw new Fail(U.str(U.map(d.get("promptFeedback")), "blockReason").isEmpty() ? "provider" : "refused", r.status(), "No answer: " + U.cut(r.text(), 300), 0, r.headers());
        List<Object> parts = U.list(U.map(cand.get("content")).get("parts"));
        StringBuilder text = new StringBuilder();
        List<Map<String, Object>> calls = new ArrayList<>();
        for (Map<String, Object> p : U.maps(parts)) {
            if (p.get("text") instanceof String s && !U.truthy(p, "thought")) { if (text.length() > 0) text.append("\n"); text.append(s); }
            Map<String, Object> fc = U.map(p.get("functionCall"));
            if (!fc.isEmpty()) calls.add(U.obj("id", U.newId("call"), "name", U.str(fc, "name"), "args", U.map(fc.get("args"))));
        }
        Map<String, Object> usage = U.map(d.get("usageMetadata"));
        return new Answer(text.toString(), calls, (long) U.num(usage, "promptTokenCount"), (long) (U.num(usage, "candidatesTokenCount") + U.num(usage, "thoughtsTokenCount")), parts, r.headers());
    }

    /** The models a provider lists (ids), for Connections → AI agents → Models → Fetch the list. */
    static List<String> models(String style, String base, String key) throws Fail {
        try { return modelsOf(style, base, key); } catch (Fail f) { throw clean(f, key); }
    }

    private static List<String> modelsOf(String style, String base, String key) throws Fail {
        Map<String, String> h = new LinkedHashMap<>();
        String url;
        switch (style) {
            case "anthropic" -> { h.put("x-api-key", key); h.put("anthropic-version", ANTHROPIC_VERSION); url = trim(base) + "/models?limit=1000"; }
            case "gemini" -> { h.put("x-goog-api-key", key); url = trim(base) + "/models?pageSize=1000"; }
            default -> { if (!key.isBlank()) h.put("Authorization", "Bearer " + key); url = trim(base) + "/models"; }
        }
        Res r = send("GET", url, h, null, 30);
        Map<String, Object> d = r.json();
        List<String> out = new ArrayList<>();
        for (Map<String, Object> m : U.maps(d.get(style.equals("gemini") ? "models" : "data"))) {
            String id = style.equals("gemini") ? U.str(m, "name").replaceFirst("^models/", "") : U.str(m, "id");
            if (style.equals("gemini") && !U.list(m.get("supportedGenerationMethods")).contains("generateContent")) continue;
            if (!id.isBlank()) out.add(id);
        }
        if (out.isEmpty()) for (Map<String, Object> m : U.maps(d.get("models"))) if (!U.str(m, "id").isBlank()) out.add(U.str(m, "id"));   // (some local servers)
        return out;
    }

    // ------------------------------------------------------------ HTTP
    record Res(int status, Map<String, String> headers, String text) {
        Map<String, Object> json() throws Fail {
            try { return U.map(Json.parse(text)); }
            catch (RuntimeException e) { throw new Fail("provider", status, "The answer wasn't JSON: " + U.cut(text, 200), 0, headers); }
        }
    }

    private static String trim(String base) { return base.replaceAll("/+$", ""); }

    private static Res post(String url, Map<String, String> h, Map<String, Object> body, int timeout) throws Fail {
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
            r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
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
            Map<String, Object> d = U.map(Json.parse(text));
            Object e = d.get("error");
            if (e instanceof Map<?, ?>) { String m = U.str(U.map(e), "message"); if (!m.isBlank()) return U.cut(m, 400); }
            if (e instanceof String s) return U.cut(s, 400);
            if (!U.str(d, "message").isBlank()) return U.cut(U.str(d, "message"), 400);
        } catch (RuntimeException ignored) { /* not JSON */ }
        return U.cut(text.strip(), 400);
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
        if (v instanceof Map<?, ?>) return U.map(v);
        String s = v == null ? "" : v.toString();
        if (s.isBlank()) return new LinkedHashMap<>();
        try { return U.map(Json.parse(s)); } catch (RuntimeException e) { return U.obj("_unreadable", U.cut(s, 2000)); }
    }
}
