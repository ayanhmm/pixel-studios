package addontests.autopilot;

import testsupport.helpers.Env;
import testsupport.helpers.J;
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
    private static final Map<Integer, List<J>> QUEUES = new ConcurrentHashMap<>(), LOGS = new ConcurrentHashMap<>();
    private static final Set<Integer> UP = new HashSet<>();

    // (2026-12-16) Gemini's saved copies (cachedContents): handles made, those killed ("expired on Google's side"), an error to give
    // when one is asked for (a plan that doesn't offer it), and how long a copy lives
    private static final Map<Integer, Set<String>> DEAD = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> CACHE_ERROR = new ConcurrentHashMap<>(), CACHE_TTL = new ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger CACHES = new java.util.concurrent.atomic.AtomicInteger();

    private final int port;

    private FakeLlm(int port) { this.port = port; }

    private static List<J> queue(int port) { return QUEUES.computeIfAbsent(port, p -> new ArrayList<>()); }
    private static List<J> kept(int port) { return LOGS.computeIfAbsent(port, p -> new ArrayList<>()); }

    /** Start the two stand-in models (once a run). */
    static synchronized void start() {
        for (int port : new int[] {Env.AP_LOCAL, Env.AP_REMOTE})
            if (!UP.contains(port)) {
                new FakeLlm(port).serve(port);
                UP.add(port);
            }
    }

    /** What the one on this port answers next; what it was asked before is forgotten. */
    static void script(int port, J... replies) {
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
    static synchronized List<J> log(int port) { return List.copyOf(kept(port)); }

    private static synchronized J take(int port, J request) {
        kept(port).add(request);
        List<J> q = queue(port);
        return q.isEmpty() ? J.obj("text", "OK") : q.remove(0);
    }

    private static Map<String, String> headers(J reply) {
        Map<String, String> out = new LinkedHashMap<>();
        J h = reply.opt("headers");
        if (h.truthy())
            for (String k : h.keys()) out.put(k, h.str(k));
        return out;
    }

    /** POST /cachedContents: a saved copy, named and with the time it lasts (the answer's expireTime), as Google's. */
    private void cachedContents(Req r, String path) {
        J body = r.json();
        synchronized (FakeLlm.class) { kept(port).add(J.obj("path", path, "headers", J.obj(), "body", body)); }
        int err = CACHE_ERROR.getOrDefault(port, 0);
        if (err > 0) { r.send(J.obj("error", J.obj("message", "Cached content is not available on this plan")), err, Map.of()); return; }
        int ttl = CACHE_TTL.getOrDefault(port, 0) > 0 ? CACHE_TTL.get(port) : Integer.parseInt(body.str("ttl").replace("s", ""));
        r.send(J.obj("name", "cachedContents/fake-" + CACHES.incrementAndGet(), "model", body.str("model"),
                "expireTime", java.time.Instant.now().plusSeconds(ttl).toString()), 200, Map.of());
    }

    private static J args(J call) { return call.has("args") ? call.get("args") : J.obj(); }

    private static int size(int port) {
        synchronized (FakeLlm.class) {
            return kept(port).size();
        }
    }

    @Override public void handle(Req r) {
        String path = r.full();
        if (r.method().equals("GET")) {
            if (path.endsWith("/models"))
                r.send(J.obj("data", J.arr(J.obj("id", "fake-small"), J.obj("id", "fake-big")),
                        "models", J.arr(J.obj("name", "models/fake-gem", "supportedGenerationMethods", J.arr("generateContent")))));
            else r.send(J.obj("error", "no"), 404);
            return;
        }
        if (r.method().equals("POST") && path.endsWith("/cachedContents")) { cachedContents(r, path); return; }
        J sent = J.obj();
        for (String name : List.of("authorization", "x-api-key", "x-goog-api-key", "content-type"))
            if (r.header(name) != null) sent.put(name, r.header(name));
        J request = J.obj("path", path, "headers", sent, "body", r.json());
        if (path.contains(":generateContent") && r.json().has("cachedContent") && DEAD.getOrDefault(port, Set.of()).contains(r.json().str("cachedContent"))) {
            synchronized (FakeLlm.class) { kept(port).add(request); }   // (asked for a saved copy Google has dropped: nothing queued is used up)
            r.send(J.obj("error", J.obj("message", "CachedContent not found (or permission denied)")), 403, Map.of());
            return;
        }
        J reply = take(port, request);
        if (reply.has("delay")) {   // a slow model (ms): Stop has to end the chat without waiting for it
            try { Thread.sleep(reply.get("delay").intValue()); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (reply.truthy("status")) {
            J body = reply.has("body") ? reply.get("body") : J.obj("error", J.obj("message", "scripted error"));
            r.send(body, reply.get("status").intValue(), headers(reply));
            return;
        }
        J calls = reply.has("calls") ? reply.get("calls") : J.arr();
        int n = size(port);
        String text = reply.has("text") ? reply.str("text") : "";
        if (path.endsWith("/chat/completions")) openai(r, reply, calls, n, text);
        else if (path.endsWith("/messages")) anthropic(r, reply, calls, n, text);
        else if (path.contains(":generateContent")) gemini(r, reply, calls, text);
        else r.send(J.obj("error", "no route"), 404);
    }

    private static void openai(Req r, J reply, J calls, int n, String text) {
        J msg = J.obj("role", "assistant", "content", text);
        if (calls.truthy()) {
            J out = J.arr();
            int i = 0;
            for (J c : calls)
                out.add(J.obj("id", "call_" + n + "_" + i++, "type", "function", "function", J.obj("name", c.str("name"), "arguments", args(c).toString())));
            msg.put("tool_calls", out);
        }
        r.send(J.obj("choices", J.arr(J.obj("message", msg)), "usage", J.obj("prompt_tokens", 100, "completion_tokens", 10)), 200, headers(reply));
    }

    private static void anthropic(Req r, J reply, J calls, int n, String text) {
        J content = J.arr(J.obj("type", "thinking", "thinking", "", "signature", "sig"));
        if (!text.isEmpty()) content.add(J.obj("type", "text", "text", text));
        int i = 0;
        for (J c : calls) content.add(J.obj("type", "tool_use", "id", "toolu_" + n + "_" + i++, "name", c.str("name"), "input", args(c)));
        r.send(J.obj("content", content, "stop_reason", calls.truthy() ? "tool_use" : "end_turn", "usage", J.obj("input_tokens", 90, "output_tokens", 9)), 200, headers(reply));
    }

    private static void gemini(Req r, J reply, J calls, String text) {
        boolean cached = r.json().has("cachedContent");
        J parts = J.arr();
        if (!text.isEmpty()) parts.add(J.obj("text", text));
        for (J c : calls) parts.add(J.obj("functionCall", J.obj("name", c.str("name"), "args", args(c))));
        r.send(J.obj("candidates", J.arr(J.obj("content", J.obj("role", "model", "parts", parts))),
                "usageMetadata", cached ? J.obj("promptTokenCount", 80, "candidatesTokenCount", 8, "cachedContentTokenCount", 50) : J.obj("promptTokenCount", 80, "candidatesTokenCount", 8)), 200, headers(reply));
    }
}
