package pixelstudios.addons.autopilot;

import pixelstudios.util.U;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** What was learnt about each model: limits, rests, what it can't do. */
public final class ApRouterNotes {
    private ApRouterNotes() {}

    static String reason(ApLlm.Fail f) {
        return switch (f.kind) {
            case "limit" -> "its limit was reached" + (f.retryMs > 0 ? " (free again in " + Math.max(1, f.retryMs / 1000) + " s)" : "");
            case "context" -> "the chat is too long for it";
            case "auth" -> "the key was refused";
            case "refused" -> "it declined";
            case "missing" -> "the model wasn't found";
            case "network" -> "couldn't reach it";
            case "provider" -> "its side failed (" + f.status + ")";
            default -> "the request was refused (" + f.status + "): " + U.cut(f.getMessage(), 160);
        };
    }
    static Map<String, Object> limit(String pm) { return U.map(ApData.read("limits.json").get(pm)); }
    static void update(String pm, java.util.function.Consumer<Map<String, Object>> f) {
        synchronized (ApData.LOCK) {
            Map<String, Object> all = ApData.read("limits.json");
            Map<String, Object> m = U.map(all.get(pm));
            f.accept(m);
            all.put(pm, m);
            ApData.write("limits.json", all, false);
        }
    }
    /** Rests a model: escalating with each hit the same day, never less than the provider asked. */
    /** Rests a model for a limit its provider put on all its models (doesn't count as this model's own hit). */
    static void restShared(String pm, long ms) {
        update(pm, m -> { m.put("until", U.now() + ms / 1000.0); m.put("reason", "the provider's shared limit"); m.put("at", U.stamp()); });
    }
    static void rest(String pm, long retryMs, String reason) {
        update(pm, m -> {
            long hits = ApData.today().equals(U.str(m, "day")) ? (long) U.num(m, "hits") + 1 : 1;
            long step = hits <= 1 ? 2 * 60_000L : hits == 2 ? 10 * 60_000L : hits == 3 ? 60 * 60_000L : 24 * 60 * 60_000L;
            // (2026-12-09, found testing on FreeLLMAPI) a limit that says when it's free again ("free again in 2 s") rests
            // exactly that long: the 2 min → 10 min → 1 h → a day steps are only for limits that don't say
            if (!reason.equals("limit reached") || retryMs > 0) step = Math.max(retryMs, 1000L);
            long ms = Math.min(Math.max(step, retryMs), 24 * 60 * 60_000L);
            m.put("day", ApData.today());
            m.put("hits", hits);
            m.put("until", U.now() + ms / 1000.0);
            m.put("reason", reason);
            m.put("at", U.stamp());
        });
    }
    static void clearHits(String pm) {
        Map<String, Object> m = limit(pm);
        if (U.num(m, "until") > 0 && U.num(m, "until") <= U.now()) update(pm, x -> { x.remove("until"); x.remove("reason"); });
    }
    static void learnContext(String pm, long tokens) {
        if (tokens > 1000) update(pm, m -> m.put("context", (long) Math.min(U.num(m, "context") > 0 ? U.num(m, "context") : Long.MAX_VALUE, tokens * 0.8)));
    }
    /** What the providers' headers say about the limits (OpenAI style x-ratelimit-*, Anthropic anthropic-ratelimit-*):
     *  kept for the Usage tab; a model with no requests left rests until its reset. */
    static void learn(String pm, Map<String, String> h) {
        if (h == null || h.isEmpty()) return;
        String lim = h.getOrDefault("x-ratelimit-limit-requests", h.getOrDefault("anthropic-ratelimit-requests-limit", ""));
        String rem = h.getOrDefault("x-ratelimit-remaining-requests", h.getOrDefault("anthropic-ratelimit-requests-remaining", ""));
        String remTok = h.getOrDefault("x-ratelimit-remaining-tokens", h.getOrDefault("anthropic-ratelimit-tokens-remaining", ""));
        if (lim.isBlank() && rem.isBlank() && remTok.isBlank()) return;
        long resetMs = ApLlm.retryMs(h, "");
        update(pm, m -> {
            if (lim.matches("\\d+")) m.put("limit_requests", Long.parseLong(lim));
            if (rem.matches("\\d+")) m.put("remaining_requests", Long.parseLong(rem));
            if (remTok.matches("\\d+")) m.put("remaining_tokens", Long.parseLong(remTok));
            m.put("seen", U.stamp());
            if ("0".equals(rem) && resetMs > 0) { m.put("until", U.now() + resetMs / 1000.0); m.put("reason", "no requests left"); }
        });
    }
    /** For the Usage tab: each model with what's known of its limits and today's use, and when it will run out at this pace. */
    static List<Object> outlook() {
        List<Object> out = new ArrayList<>();
        Map<String, Object> today = ApData.usageToday(), limits = ApData.read("limits.json");
        for (ApRouter.Pick p : ApRouter.allPicks()) {
            Map<String, Object> u = U.map(today.get(p.pm())), l = U.map(limits.get(p.pm()));
            long used = (long) U.num(u, "requests"), rpd = (long) U.num(p.model(), "rpd");
            Map<String, Object> o = new LinkedHashMap<>(U.obj("pm", p.pm(), "label", ApRouter.label(p), "paid", p.paid(), "requests", used,
                    "tokens_in", (long) U.num(u, "tokens_in"), "tokens_out", (long) U.num(u, "tokens_out"), "cost", U.num(u, "cost"), "jobs", U.map(u.get("jobs"))));
            if (rpd > 0) o.put("rpd", rpd);
            if (l.containsKey("remaining_requests")) o.put("remaining_requests", l.get("remaining_requests"));
            if (l.containsKey("limit_requests")) o.put("limit_requests", l.get("limit_requests"));
            if (U.num(l, "until") > U.now()) { o.put("resting_until", ApRouter.clock(U.num(l, "until"))); o.put("resting_why", U.str(l, "reason")); }
            if (rpd > 0 && used > 1 && !U.str(u, "first").isBlank()) {   // at today's pace, when do its requests run out?
                try {
                    double first = java.time.OffsetDateTime.parse(U.str(u, "first")).toEpochSecond(), perSec = used / Math.max(60, U.now() - first);
                    double left = (rpd - used) / perSec;
                    if (rpd > used && left < 24 * 3600) o.put("runs_out_at", ApRouter.clock(U.now() + left));
                } catch (RuntimeException ignored) { /* no pace yet */ }
            }
            out.add(o);
        }
        return out;
    }
}
