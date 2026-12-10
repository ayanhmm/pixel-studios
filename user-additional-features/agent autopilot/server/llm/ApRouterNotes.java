package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** What was learnt about each model: limits, rests, what it can't do. */
public final class ApRouterNotes {
    private ApRouterNotes() {}

    public static String reason(ApLlm.Fail f) {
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
        update(pm, m -> { m.put(AutopilotKeys.UNTIL, U.now() + ms / 1000.0); m.put(AutopilotKeys.REASON, "the provider's shared limit"); m.put(Keys.AT, U.stamp()); });
    }
    static void rest(String pm, long retryMs, String reason) {
        update(pm, m -> {
            long hits = ApData.today().equals(U.str(m, AutopilotKeys.DAY)) ? (long) U.num(m, AutopilotKeys.HITS) + 1 : 1;
            long step = hits <= 1 ? 2 * 60_000L : hits == 2 ? 10 * 60_000L : hits == 3 ? 60 * 60_000L : 24 * 60 * 60_000L;
            // (2026-12-09, found testing on FreeLLMAPI) a limit that says when it's free again ("free again in 2 s") rests
            // exactly that long: the 2 min → 10 min → 1 h → a day steps are only for limits that don't say
            if (!reason.equals("limit reached") || retryMs > 0) step = Math.max(retryMs, 1000L);
            long ms = Math.min(Math.max(step, retryMs), 24 * 60 * 60_000L);
            m.put(AutopilotKeys.DAY, ApData.today());
            m.put(AutopilotKeys.HITS, hits);
            m.put(AutopilotKeys.UNTIL, U.now() + ms / 1000.0);
            m.put(AutopilotKeys.REASON, reason);
            m.put(Keys.AT, U.stamp());
        });
    }
    static void clearHits(String pm) {
        Map<String, Object> m = limit(pm);
        if (U.num(m, AutopilotKeys.UNTIL) > 0 && U.num(m, AutopilotKeys.UNTIL) <= U.now()) update(pm, x -> { x.remove(AutopilotKeys.UNTIL); x.remove(AutopilotKeys.REASON); });
    }
    static void learnContext(String pm, long tokens) {
        if (tokens > 1000) update(pm, m -> m.put(AutopilotKeys.CONTEXT, (long) Math.min(U.num(m, AutopilotKeys.CONTEXT) > 0 ? U.num(m, AutopilotKeys.CONTEXT) : Long.MAX_VALUE, tokens * 0.8)));
    }
    /** What the providers' headers say about the limits (OpenAI style x-ratelimit-*, Anthropic anthropic-ratelimit-*):
     *  kept for the Usage tab; a model with no requests left rests until its reset. */
    public static void learn(String pm, Map<String, String> h) {
        if (h == null || h.isEmpty()) return;
        String lim = h.getOrDefault("x-ratelimit-limit-requests", h.getOrDefault("anthropic-ratelimit-requests-limit", ""));
        String rem = h.getOrDefault("x-ratelimit-remaining-requests", h.getOrDefault("anthropic-ratelimit-requests-remaining", ""));
        String remTok = h.getOrDefault("x-ratelimit-remaining-tokens", h.getOrDefault("anthropic-ratelimit-tokens-remaining", ""));
        if (lim.isBlank() && rem.isBlank() && remTok.isBlank()) return;
        long resetMs = ApLlm.retryMs(h, "");
        update(pm, m -> {
            if (lim.matches("\\d+")) m.put(AutopilotKeys.LIMIT_REQUESTS, Long.parseLong(lim));
            if (rem.matches("\\d+")) m.put(AutopilotKeys.REMAINING_REQUESTS, Long.parseLong(rem));
            if (remTok.matches("\\d+")) m.put(AutopilotKeys.REMAINING_TOKENS, Long.parseLong(remTok));
            m.put(AutopilotKeys.SEEN, U.stamp());
            if ("0".equals(rem) && resetMs > 0) { m.put(AutopilotKeys.UNTIL, U.now() + resetMs / 1000.0); m.put(AutopilotKeys.REASON, "no requests left"); }
        });
    }
    /** For the Usage tab: each model with what's known of its limits and today's use, and when it will run out at this pace. */
    public static List<Object> outlook() {
        List<Object> out = new ArrayList<>();
        Map<String, Object> today = ApData.usageToday(), limits = ApData.read("limits.json");
        for (ApRouter.Pick p : ApRouter.allPicks()) {
            Map<String, Object> u = U.map(today.get(p.pm())), l = U.map(limits.get(p.pm()));
            long used = (long) U.num(u, AutopilotKeys.REQUESTS), rpd = (long) U.num(p.model(), AutopilotKeys.RPD);
            Map<String, Object> o = new LinkedHashMap<>(U.obj(AutopilotKeys.PM, p.pm(), Keys.LABEL, ApRouter.label(p), AutopilotKeys.PAID, p.paid(), AutopilotKeys.REQUESTS, used,
                    AutopilotKeys.TOKENS_IN, (long) U.num(u, AutopilotKeys.TOKENS_IN), AutopilotKeys.TOKENS_OUT, (long) U.num(u, AutopilotKeys.TOKENS_OUT), AutopilotKeys.COST, U.num(u, AutopilotKeys.COST), Keys.JOBS, U.map(u.get(Keys.JOBS))));
            if (rpd > 0) o.put(AutopilotKeys.RPD, rpd);
            if (l.containsKey(AutopilotKeys.REMAINING_REQUESTS)) o.put(AutopilotKeys.REMAINING_REQUESTS, l.get(AutopilotKeys.REMAINING_REQUESTS));
            if (l.containsKey(AutopilotKeys.LIMIT_REQUESTS)) o.put(AutopilotKeys.LIMIT_REQUESTS, l.get(AutopilotKeys.LIMIT_REQUESTS));
            if (U.num(l, AutopilotKeys.UNTIL) > U.now()) { o.put(AutopilotKeys.RESTING_UNTIL, ApRouter.clock(U.num(l, AutopilotKeys.UNTIL))); o.put(AutopilotKeys.RESTING_WHY, U.str(l, AutopilotKeys.REASON)); }
            if (rpd > 0 && used > 1 && !U.str(u, Keys.FIRST).isBlank()) {   // at today's pace, when do its requests run out?
                try {
                    double first = java.time.OffsetDateTime.parse(U.str(u, Keys.FIRST)).toEpochSecond(), perSec = used / Math.max(60, U.now() - first);
                    double left = (rpd - used) / perSec;
                    if (rpd > used && left < 24 * 3600) o.put(AutopilotKeys.RUNS_OUT_AT, ApRouter.clock(U.now() + left));
                } catch (RuntimeException ignored) { /* no pace yet */ }
            }
            out.add(o);
        }
        return out;
    }
}
