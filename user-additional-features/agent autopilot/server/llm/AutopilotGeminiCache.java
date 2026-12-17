package pixelstudios.addons.autopilot.llm;

import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Gemini's explicit context cache (2026-12-16, owner): the fixed block of a chat (standing instructions and tool
 * definitions) saved once with Google ({@code POST /cachedContents}: model, systemInstruction, tools, ttl), then named in each
 * generateContent as {@code cachedContent}. A copy is made for one model and works only with it. The REST shapes are those
 * of ai.google.dev/gemini-api/docs/caching; free of charge on gemini-3-flash-preview and gemini-3.6-flash (pricing page, 2026-12-15).
 */
final class AutopilotGeminiCache {
    private AutopilotGeminiCache() {}

    /** The saved copy's name (cachedContents/…) and when Google drops it (epoch seconds). */
    record Made(String name, double expires) {}

    static Made create(String base, String key, String model, AutopilotLlm.Ask ask, long ttlSeconds) throws AutopilotLlm.Fail {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", "models/" + model);
        AutopilotLlmShapes.geminiFixed(body, ask);
        body.put("ttl", ttlSeconds + "s");
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        AutopilotLlm.Res r = AutopilotLlm.post(AutopilotLlm.trim(base) + "/cachedContents", h, body, 120);
        Map<String, Object> d = r.json();
        String name = Util.str(d, "name");
        if (name.isBlank()) throw new AutopilotLlm.Fail("bad", r.status(), "The saved copy had no name: " + Util.cut(r.text(), 200), 0, r.headers());
        double expires = Util.now() + ttlSeconds;
        try { if (!Util.str(d, "expireTime").isBlank()) expires = java.time.Instant.parse(Util.str(d, "expireTime")).toEpochMilli() / 1000.0; } catch (RuntimeException ignored) { /* the ttl we asked for */ }
        return new Made(name, expires);
    }

    /** Whether a failed call says its saved copy is gone, expired or not usable (Google answers 403 or 404 "CachedContent not found"). */
    static boolean gone(AutopilotLlm.Fail f) {
        String m = String.valueOf(f.getMessage()).toLowerCase(java.util.Locale.ROOT);
        return m.contains("cachedcontent") || m.contains("cached content") || m.contains("cached_content") || (m.contains("cache") && (f.status == 404 || f.status == 403 || f.status == 400));
    }
}
