package pixelstudios;

import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's model choice (2026-12-08, Ayan: "assign priorities that which action should be done by which model, and
 * if that model's token limit is reached then which to use"). Each job has an ordered list of "provider/model"; a call
 * tries them in turn. Ideas taken from FreeLLMAPI (read, not copied): a model rests after a limit, longer each time
 * the same day (2 min → 10 min → 1 h → until tomorrow) when the provider gives no time, and exactly the time it gives
 * when it does (2026-12-09, found testing on FreeLLMAPI: "free again in 2 s" had rested a model 2 min); limits are
 * learned from the providers' headers; a model that can't do the job (no pictures, no tools, too small for the chat) is
 * skipped; a call switches at most max_switches times. When no model answered but one is only briefly limited (≤ 11 min), the call waits
 * that long and tries again, up to three rounds, instead of failing the chat. Unlike FreeLLMAPI every switch is shown in
 * the chat with its reason.
 */
final class ApRouter {
    private ApRouter() {}

    /** A model the router may use: its provider, the model, and the provider/model key. */
    record Pick(Map<String, Object> provider, Map<String, Object> model, String pm, boolean paid) {}

    /** What a call did: the answer and the pick that gave it, or why nothing could (need = "paid" when only a paid model is left and the owner must say yes). */
    record Result(ApLlm.Answer answer, Pick pick, String failure, String need, Pick needPick) {}

    /** Told about each switch and skip, for the chat. */
    interface Notes { void note(String kind, String text); }

    /** Whether a paid model may be used now (the chat's answer to "use a paid model?"). */
    interface PaidGate { boolean allowed(Pick p); }

    /** The candidates of a job, in order: its own list, else Talking and planning's, else every model there is (on this Mac first, then free, then paid). */
    static List<Pick> candidates(String job) {
        Map<String, Object> s = ApData.settings();
        List<Object> order = U.list(U.map(s.get("jobs")).get(job));
        if (order.isEmpty()) order = U.list(U.map(s.get("jobs")).get("talking"));
        List<Pick> all = allPicks(), out = new ArrayList<>();
        if (order.isEmpty()) {
            for (int pass = 0; pass < 3; pass++) for (Pick p : all) {
                int kind = ApData.local(p.provider()) ? 0 : p.paid() ? 2 : 1;
                if (kind == pass) out.add(p);
            }
            return out;
        }
        for (Object o : order) for (Pick p : all) if (p.pm().equals(String.valueOf(o))) out.add(p);
        if (U.truthy(s, "auto_rank")) out = ranked(job, out);
        return out;
    }

    /**
     * (2026-12-09, Ayan: "auto" routing by job, as FreeLLMAPI's auto) with Settings → Jobs → "Order by recent success" on, the job's
     * models are asked best first: the share of the last 20 answers each gave for this job that worked (a model with fewer than
     * 3 answers counts as 0.5, so new ones get a turn); ties keep the owner's order.
     */
    static List<Pick> ranked(String job, List<Pick> in) {
        Map<String, Object> sc = ApData.read("scores.json");
        List<Pick> out = new ArrayList<>(in);
        java.util.function.ToDoubleFunction<Pick> score = p -> { List<Object> l = U.list(U.map(sc.get(p.pm())).get(job)); return l.size() < 3 ? 0.5 : l.stream().filter(o -> Boolean.TRUE.equals(o) || "1".equals(String.valueOf(o)) || Double.valueOf(1.0).equals(o)).count() / (double) l.size(); };
        out.sort((a, b) -> Double.compare(score.applyAsDouble(b), score.applyAsDouble(a)));   // stable: ties keep the owner's order
        return out;
    }

    /** One answer's outcome for a model on a job (the last 20 kept): 1 worked, 0 didn't (its fault: a failed or wrong answer, not a limit). */
    static void score(String pm, String job, boolean worked) {
        synchronized (ApData.LOCK) {
            Map<String, Object> all = ApData.read("scores.json"), m = U.map(all.get(pm));
            List<Object> l = new ArrayList<>(U.list(m.get(job)));
            l.add(worked ? 1 : 0);
            while (l.size() > 20) l.remove(0);
            m.put(job, l); all.put(pm, m);
            ApData.write("scores.json", all, false);
        }
    }

    /** Remembers for a week that a model can't do something (tools, vision), so it isn't asked again. */
    static void learnCant(String pm, String what) {
        update(pm, m -> { Map<String, Object> c = U.map(m.get("cant")); c.put(what, U.obj("until", U.now() + 7 * 24 * 3600.0, "at", U.stamp())); m.put("cant", c); });
    }

    static List<Pick> allPicks() {
        List<Pick> out = new ArrayList<>();
        for (Map<String, Object> p : ApData.providers()) {
            if (U.truthy(p, "disabled")) continue;
            for (Map<String, Object> m : U.maps(p.get("models"))) {
                if (U.truthy(m, "disabled")) continue;
                out.add(new Pick(p, m, U.str(p, "id") + "/" + U.str(m, "id"), ApData.paid(p, m)));
            }
        }
        return out;
    }

    static String label(Pick p) { return U.str(p.provider(), "name") + " · " + (U.str(p.model(), "label").isBlank() ? U.str(p.model(), "id") : U.str(p.model(), "label")); }

    /** Why this model can't take this call now, or null. */
    static String unfit(Pick p, boolean needTools, boolean needPictures, long tokens) {
        if (!ApData.local(p.provider()) && !ApData.hasKey(U.str(p.provider(), "id"))) return "no key";
        if (needPictures && !U.truthy(p.model(), "vision")) return "can't see pictures";
        if (needTools && p.model().containsKey("tools") && !U.truthy(p.model(), "tools")) return "can't use tools";
        // (2026-12-09, Ayan: know what each model can do before asking it) what an earlier refusal taught: kept for a week
        Map<String, Object> cant = U.map(limit(p.pm()).get("cant"));
        if (needTools && U.num(U.map(cant.get("tools")), "until") > U.now()) return "can't use tools (learned)";
        if (needPictures && U.num(U.map(cant.get("vision")), "until") > U.now()) return "can't see pictures (learned)";
        long ctx = (long) U.num(p.model(), "context");
        Map<String, Object> lim = limit(p.pm());
        if (U.num(lim, "context") > 0) ctx = ctx > 0 ? Math.min(ctx, (long) U.num(lim, "context")) : (long) U.num(lim, "context");
        if (ctx > 0 && tokens > ctx * 0.9) return "the chat is too long for it (" + ctx + " tokens)";
        double until = U.num(lim, "until");
        if (until > U.now()) return "resting until " + clock(until) + (U.str(lim, "reason").isBlank() ? "" : " (" + U.str(lim, "reason") + ")");
        long rpd = (long) Math.max(U.num(p.model(), "rpd"), 0);
        if (rpd > 0 && U.num(U.map(ApData.usageToday().get(p.pm())), "requests") >= rpd) return "its " + rpd + " requests today are used";
        return null;
    }

    static String clock(double epochSeconds) {
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli((long) (epochSeconds * 1000)).atZone(java.time.ZoneId.systemDefault());
        long days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), t.toLocalDate());   // (found testing: "until 07:46" read as already past)
        return (days == 1 ? "tomorrow " : days > 1 ? t.toLocalDate() + " " : "") + t.toLocalTime().withNano(0);
    }

    /** One call for a job, switching as needed. tokens: an estimate of the request's size. */
    static Result call(String job, ApLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches) {
        return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, null);
    }

    /** check (2026-12-09): says what's wrong with an answer (empty, unreadable tool call, no JSON…) or null; a bad
     *  answer moves on to the next model like a limit does, without resting the one that gave it. */
    static Result call(String job, ApLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches, java.util.function.Function<ApLlm.Answer, String> check) {
        return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, check, 1);
    }

    /** (2026-12-09, found testing on FreeLLMAPI) when no model answered but one will be free within eleven minutes ("free again
     *  in 120 s"), even if others failed for other reasons, waiting that long and trying again beats failing the chat:
     *  up to 3 more rounds, eleven minutes at most each. */
    static final long SHORT_WAIT_MS = 660_000L;   // FreeLLMAPI's own shared limit says "free again in 120 … 600 s" for every model at once

    private static Result call(String job, ApLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches, java.util.function.Function<ApLlm.Answer, String> check, int round) {
        List<Pick> list = candidates(job);
        long shortest = Long.MAX_VALUE;
        if (list.isEmpty()) return new Result(null, null, "No AI model is set up yet. Add a provider and its key in Connections → AI agents.", null, null);
        boolean needTools = !ask.tools().isEmpty(), needPictures = ask.messages().stream().anyMatch(m -> !U.maps(m.get("images")).isEmpty());
        List<String> why = new ArrayList<>();
        Pick tried = null;
        int attempts = 0;
        Map<String, Long> limitBy = new java.util.HashMap<>();   // provider id → the last "free again in" it gave in this call
        for (Pick p : list) {
            String bad = unfit(p, needTools, needPictures, tokens);
            if (bad != null) {
                long left = (long) ((U.num(limit(p.pm()), "until") - U.now()) * 1000);
                if (bad.startsWith("resting") && left > 0 && left <= SHORT_WAIT_MS) shortest = Math.min(shortest, left);
                why.add(label(p) + ": " + bad); continue;
            }
            if (p.paid()) {
                if (paidMode.equals("never")) { why.add(label(p) + ": paid models are switched off"); continue; }
                if (!paidMode.equals("allowed") && !gate.allowed(p)) return new Result(null, null, null, "paid", p);
            }
            if (attempts >= maxSwitches) { why.add("stopped after " + maxSwitches + " tries"); break; }
            if (tried != null) notes.note("switch", "Switched from " + label(tried) + " to " + label(p) + ": " + why.get(why.size() - 1).replaceFirst("^[^:]*: ", ""));
            attempts++;
            tried = p;
            long started = System.currentTimeMillis();
            try {
                ApLlm.Answer a = callWithKeys(p.provider(), U.str(p.model(), "id"), ask, 300);
                learn(p.pm(), a.headers());
                double cost = (a.tokensIn() * U.num(p.model(), "price_in") + a.tokensOut() * U.num(p.model(), "price_out")) / 1_000_000.0;
                ApData.addUsage(p.pm(), job, a.tokensIn() > 0 ? a.tokensIn() : tokens, a.tokensOut(), cost);
                clearHits(p.pm());
                String wrong = check == null ? null : check.apply(a);
                if (wrong != null) { score(p.pm(), job, false); why.add(label(p) + ": " + wrong); continue; }
                score(p.pm(), job, true);
                notes.note("served", label(p) + " · " + (System.currentTimeMillis() - started) + " ms");
                return new Result(a, p, null, null, null);
            } catch (ApLlm.Fail f) {
                learn(p.pm(), f.headers);
                why.add(label(p) + ": " + reason(f));
                if (!f.kind.equals("limit") && !f.kind.equals("auth")) score(p.pm(), job, false);
                if (f.kind.equals("limit") && f.retryMs > 0 && f.retryMs <= SHORT_WAIT_MS) shortest = Math.min(shortest, f.retryMs);
                switch (f.kind) {
                    case "limit" -> {
                        rest(p.pm(), f.retryMs, "limit reached");
                        // (2026-12-09, found testing on FreeLLMAPI) two models of one provider saying the same wait = a limit on the
                        // whole provider: rest its other models too instead of asking each (every ask made its shared limit longer)
                        String prov = U.str(p.provider(), "id");
                        Long before = limitBy.put(prov, f.retryMs);
                        // only short waits (a rate window): a daily quota ends at the same time for every model but is each model's own
                        // (found testing Google AI Studio: two models out for the day rested all its models, and FreeLLMAPI's Claude, until 13:30)
                        if (before != null && f.retryMs > 0 && f.retryMs <= SHORT_WAIT_MS && Math.abs(before - f.retryMs) <= 5000)
                            for (Pick o : list) if (U.str(o.provider(), "id").equals(prov) && U.num(limit(o.pm()), "until") < U.now()) restShared(o.pm(), f.retryMs);
                    }
                    case "auth" -> rest(p.pm(), 5 * 60_000L, "key refused");
                    case "provider", "network" -> rest(p.pm(), Math.max(f.retryMs, 90_000L), f.kind.equals("network") ? "couldn't reach it" : "its side failed");
                    case "context" -> learnContext(p.pm(), tokens);
                    case "missing" -> rest(p.pm(), 60 * 60_000L, "model not found");
                    default -> {   // refused, bad: try the next one
                        // (2026-12-09, found testing on FreeLLMAPI: "needs tool calling, but none of your models support tools" was asked again every turn)
                        String msg = String.valueOf(f.getMessage()).toLowerCase(java.util.Locale.ROOT);
                        if (needTools && msg.contains("tool") && (msg.contains("support") || msg.contains("not available") || msg.contains("unsupported"))) { rest(p.pm(), 6 * 60 * 60_000L, "can't use tools"); learnCant(p.pm(), "tools"); }
                        if (needPictures && (msg.contains("image") || msg.contains("vision") || msg.contains("multimodal")) && (msg.contains("support") || msg.contains("not available") || msg.contains("unsupported") || msg.contains("does not"))) learnCant(p.pm(), "vision");
                    }
                }
            }
        }
        if (shortest <= SHORT_WAIT_MS && round < 4) {
            long ms = Math.max(1000L, shortest + 2000);   // (found testing: + 0.5 s woke it while the rest still showed)
            notes.note("switch", "Every model is busy for a moment: waiting " + Math.round(ms / 1000.0) + " s and trying again.");
            try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return new Result(null, null, "Stopped.", null, null); }
            return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, check, round + 1);
        }
        return new Result(null, null, "No model could answer. " + String.join("; ", why), null, null);
    }

    /** Asks with the provider's keys in turn: one that hits its limit or is refused rests, and the next is used at once. */
    static ApLlm.Answer callWithKeys(Map<String, Object> pv, String model, ApLlm.Ask ask, int timeout) throws ApLlm.Fail {
        String prov = U.str(pv, "id"), style = U.str(pv, "style"), url = U.str(pv, "url");
        List<Integer> order = ApData.keyOrder(prov);
        if (order.size() <= 1) return ApLlm.call(style, url, ApData.key(prov), model, ask, timeout);
        List<String> keys = ApData.keyList(prov);
        ApLlm.Fail last = null;
        for (int n = 0; n < order.size(); n++) {
            int i = order.get(n);
            try { return ApLlm.call(style, url, keys.get(i), model, ask, timeout); }
            catch (ApLlm.Fail f) {
                last = f;
                if (!(f.kind.equals("limit") || f.kind.equals("auth")) || n == order.size() - 1) throw f;
                ApData.restKey(prov, i, f.kind.equals("auth") ? 5 * 60_000L : Math.max(f.retryMs, 60_000L));
            }
        }
        throw last;
    }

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

    // ------------------------------------------------------------ limits.json: rests and learned limits
    static Map<String, Object> limit(String pm) { return U.map(ApData.read("limits.json").get(pm)); }

    private static void update(String pm, java.util.function.Consumer<Map<String, Object>> f) {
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

    private static void clearHits(String pm) {
        Map<String, Object> m = limit(pm);
        if (U.num(m, "until") > 0 && U.num(m, "until") <= U.now()) update(pm, x -> { x.remove("until"); x.remove("reason"); });
    }

    private static void learnContext(String pm, long tokens) {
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
        for (Pick p : allPicks()) {
            Map<String, Object> u = U.map(today.get(p.pm())), l = U.map(limits.get(p.pm()));
            long used = (long) U.num(u, "requests"), rpd = (long) U.num(p.model(), "rpd");
            Map<String, Object> o = new LinkedHashMap<>(U.obj("pm", p.pm(), "label", label(p), "paid", p.paid(), "requests", used,
                    "tokens_in", (long) U.num(u, "tokens_in"), "tokens_out", (long) U.num(u, "tokens_out"), "cost", U.num(u, "cost"), "jobs", U.map(u.get("jobs"))));
            if (rpd > 0) o.put("rpd", rpd);
            if (l.containsKey("remaining_requests")) o.put("remaining_requests", l.get("remaining_requests"));
            if (l.containsKey("limit_requests")) o.put("limit_requests", l.get("limit_requests"));
            if (U.num(l, "until") > U.now()) { o.put("resting_until", clock(U.num(l, "until"))); o.put("resting_why", U.str(l, "reason")); }
            if (rpd > 0 && used > 1 && !U.str(u, "first").isBlank()) {   // at today's pace, when do its requests run out?
                try {
                    double first = java.time.OffsetDateTime.parse(U.str(u, "first")).toEpochSecond(), perSec = used / Math.max(60, U.now() - first);
                    double left = (rpd - used) / perSec;
                    if (rpd > used && left < 24 * 3600) o.put("runs_out_at", clock(U.now() + left));
                } catch (RuntimeException ignored) { /* no pace yet */ }
            }
            out.add(o);
        }
        return out;
    }
}
