package addontests.autopilot;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.standins.StandIn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stand-in AI provider answering in the OpenAI, Anthropic and Gemini shapes. Each server's queue holds the next
 * answers: {text?, calls?: [{name, args}], status?, headers?, delay? (ms)}; with nothing queued it says OK. Every request is kept.
 */
public final class FakeLlm extends StandIn {
    private static final Map<Integer, List<JsonValue>> QUEUES = new ConcurrentHashMap<>(), LOGS = new ConcurrentHashMap<>();
    private static final Set<Integer> UP = new HashSet<>();

    // (2026-12-16) Gemini's saved copies (cachedContents): handles made, those killed ("expired on Google's side"), an error to give
    // when one is asked for (a plan that doesn't offer it), and how long a copy lives
    private static final Map<Integer, Set<String>> DEAD = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> CACHE_ERROR = new ConcurrentHashMap<>(), CACHE_TTL = new ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger CACHES = new java.util.concurrent.atomic.AtomicInteger();

    private final int port;

    private FakeLlm(int port) { this.port = port; }

    private static List<JsonValue> queue(int port) { return QUEUES.computeIfAbsent(port, p -> new ArrayList<>()); }
    private static List<JsonValue> kept(int port) { return LOGS.computeIfAbsent(port, p -> new ArrayList<>()); }

    /** Start the two stand-in models (once a run). */
    static synchronized void start() {
        for (int port : new int[] {TestEnvironment.AP_LOCAL, TestEnvironment.AP_REMOTE})
            if (!UP.contains(port)) {
                new FakeLlm(port).serve(port);
                UP.add(port);
            }
    }

    /** What the one on this port answers next; what it was asked before is forgotten. */
    static void script(int port, JsonValue... replies) {
        synchronized (FakeLlm.class) {
            queue(port).clear();
            queue(port).addAll(List.of(replies));
            kept(port).clear();
        }
    }

    /** The saved copies made so far on this port stop existing: asking for one gives "CachedContent not found". */
    static void killCaches(int port, List<String> handles) { DEAD.computeIfAbsent(port, p -> ConcurrentHashMap.newKeySet()).addAll(handles); }

    /** Making a saved copy on this port answers this status (0: works again); the ttl (seconds) it says a copy lives (0: as asked). */
    static void cacheBehaviour(int port, int errorStatus, int ttlSeconds) { CACHE_ERROR.put(port, errorStatus); CACHE_TTL.put(port, ttlSeconds); }

    /** Every request the one on this port got: {path, headers, body}. */
    static synchronized List<JsonValue> log(int port) { return List.copyOf(kept(port)); }

    private static synchronized JsonValue take(int port, JsonValue request) {
        if (request.toString().contains("Summarise this part of a chat between the owner")) return JsonValue.obj("text", "Earlier: tests.");   // (2026-12-26) a long chat being shortened, whenever that falls: no scripted reply is used up
        kept(port).add(request);
        List<JsonValue> q = queue(port);
        return q.isEmpty() ? JsonValue.obj("text", "OK") : q.remove(0);
    }

    private static Map<String, String> headers(JsonValue reply) {
        Map<String, String> out = new LinkedHashMap<>();
        JsonValue h = reply.opt("headers");
        if (h.truthy())
            for (String k : h.keys()) out.put(k, h.str(k));
        return out;
    }

    /** POST /cachedContents: a saved copy, named and with the time it lasts (the answer's expireTime), as Google's. */
    private void cachedContents(Request r, String path) {
        JsonValue body = r.json();
        synchronized (FakeLlm.class) { kept(port).add(JsonValue.obj("path", path, "headers", JsonValue.obj(), "body", body)); }
        int err = CACHE_ERROR.getOrDefault(port, 0);
        if (err > 0) { r.send(JsonValue.obj("error", JsonValue.obj("message", "Cached content is not available on this plan")), err, Map.of()); return; }
        int ttl = CACHE_TTL.getOrDefault(port, 0) > 0 ? CACHE_TTL.get(port) : Integer.parseInt(body.str("ttl").replace("s", ""));
        r.send(JsonValue.obj("name", "cachedContents/fake-" + CACHES.incrementAndGet(), "model", body.str("model"),
                "expireTime", java.time.Instant.now().plusSeconds(ttl).toString()), 200, Map.of());
    }

    private static JsonValue args(JsonValue call) { return call.has("args") ? call.get("args") : JsonValue.obj(); }

    private static int size(int port) {
        synchronized (FakeLlm.class) {
            return kept(port).size();
        }
    }

    @Override public void handle(Request r) {
        String path = r.full();
        if (r.method().equals("GET")) {
            if (path.endsWith("/models"))
                r.send(JsonValue.obj("data", JsonValue.arr(JsonValue.obj("id", "fake-small"), JsonValue.obj("id", "fake-big")),
                        "models", JsonValue.arr(JsonValue.obj("name", "models/fake-gem", "supportedGenerationMethods", JsonValue.arr("generateContent")))));
            else r.send(JsonValue.obj("error", "no"), 404);
            return;
        }
        if (r.method().equals("POST") && path.endsWith("/cachedContents")) { cachedContents(r, path); return; }
        JsonValue sent = JsonValue.obj();
        for (String name : List.of("authorization", "x-api-key", "x-goog-api-key", "content-type"))
            if (r.header(name) != null) sent.put(name, r.header(name));
        JsonValue request = JsonValue.obj("path", path, "headers", sent, "body", r.json());
        if (path.contains(":generateContent") && r.json().has("cachedContent") && DEAD.getOrDefault(port, Set.of()).contains(r.json().str("cachedContent"))) {
            synchronized (FakeLlm.class) { kept(port).add(request); }   // (asked for a saved copy Google has dropped: nothing queued is used up)
            r.send(JsonValue.obj("error", JsonValue.obj("message", "CachedContent not found (or permission denied)")), 403, Map.of());
            return;
        }
        JsonValue reply = take(port, request);
        if (reply.has("delay")) {   // a slow model (ms): Stop has to end the chat without waiting for it
            try { Thread.sleep(reply.get("delay").intValue()); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (reply.truthy("status")) {
            JsonValue body = reply.has("body") ? reply.get("body") : JsonValue.obj("error", JsonValue.obj("message", "scripted error"));
            r.send(body, reply.get("status").intValue(), headers(reply));
            return;
        }
        JsonValue calls = reply.has("calls") ? reply.get("calls") : JsonValue.arr();
        int n = size(port);
        String text = reply.has("text") ? reply.str("text") : "";
        if (path.endsWith("/chat/completions")) openai(r, reply, calls, n, text);
        else if (path.endsWith("/messages")) anthropic(r, reply, calls, n, text);
        else if (path.contains(":generateContent")) gemini(r, reply, calls, text);
        else r.send(JsonValue.obj("error", "no route"), 404);
    }

    private static void openai(Request r, JsonValue reply, JsonValue calls, int n, String text) {
        JsonValue msg = JsonValue.obj("role", "assistant", "content", text);
        if (calls.truthy()) {
            JsonValue out = JsonValue.arr();
            int i = 0;
            for (JsonValue c : calls)
                out.add(JsonValue.obj("id", "call_" + n + "_" + i++, "type", "function", "function", JsonValue.obj("name", c.str("name"), "arguments", args(c).toString())));
            msg.put("tool_calls", out);
        }
        r.send(JsonValue.obj("choices", JsonValue.arr(JsonValue.obj("message", msg)), "usage", JsonValue.obj("prompt_tokens", 100, "completion_tokens", 10)), 200, headers(reply));
    }

    private static void anthropic(Request r, JsonValue reply, JsonValue calls, int n, String text) {
        JsonValue content = JsonValue.arr(JsonValue.obj("type", "thinking", "thinking", "", "signature", "sig"));
        if (!text.isEmpty()) content.add(JsonValue.obj("type", "text", "text", text));
        int i = 0;
        for (JsonValue c : calls) content.add(JsonValue.obj("type", "tool_use", "id", "toolu_" + n + "_" + i++, "name", c.str("name"), "input", args(c)));
        r.send(JsonValue.obj("content", content, "stop_reason", calls.truthy() ? "tool_use" : "end_turn", "usage", JsonValue.obj("input_tokens", 90, "output_tokens", 9)), 200, headers(reply));
    }

    private static void gemini(Request r, JsonValue reply, JsonValue calls, String text) {
        boolean cached = r.json().has("cachedContent");
        JsonValue parts = JsonValue.arr();
        if (!text.isEmpty()) parts.add(JsonValue.obj("text", text));
        for (JsonValue c : calls) parts.add(JsonValue.obj("functionCall", JsonValue.obj("name", c.str("name"), "args", args(c))));
        r.send(JsonValue.obj("candidates", JsonValue.arr(JsonValue.obj("content", JsonValue.obj("role", "model", "parts", parts))),
                "usageMetadata", cached ? JsonValue.obj("promptTokenCount", 80, "candidatesTokenCount", 8, "cachedContentTokenCount", 50) : JsonValue.obj("promptTokenCount", 80, "candidatesTokenCount", 8)), 200, headers(reply));
    }
}
