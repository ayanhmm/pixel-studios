package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's model choice (2026-12-08, owner: "assign priorities that which action should be done by which model, and
 * if that model's token limit is reached then which to use"). Each job has an ordered list of "provider/model"; a call
 * tries them in turn. Ideas taken from FreeLLMAPI (read, not copied): a model rests after a limit, longer each time
 * the same day (2 min → 10 min → 1 h → until tomorrow) when the provider gives no time, and exactly the time it gives
 * when it does (2026-12-09, found testing on FreeLLMAPI: "free again in 2 s" had rested a model 2 min); limits are
 * learned from the providers' headers; a model that can't do the job (no pictures, no tools, too small for the chat) is
 * skipped; a call switches at most max_switches times. When no model answered but one is only briefly limited (≤ 11 min), the call waits
 * that long and tries again, up to three rounds, instead of failing the chat. Unlike FreeLLMAPI every switch is shown in
 * the chat with its reason.
 */
public final class AutopilotRouter {
    private AutopilotRouter() {}

    /** A model the router may use: its provider, the model, and the provider/model key. */
    public record Pick(Map<String, Object> provider, Map<String, Object> model, String pm, boolean paid) {}

    /** What a call did: the answer and the pick that gave it, or why nothing could (need = "paid" when only a paid model is left and the owner must say yes). */
    public record Result(AutopilotLlm.Answer answer, Pick pick, String failure, String need, Pick needPick) {}

    /** Told about each switch and skip, for the chat. */
    public interface Notes {
        void note(String kind, String text);
        /** (review 2026-12-11 #3) every answer billed, kept or rejected by check, as counted in the day's usage. */
        default void used(Pick p, long tokensIn, long tokensOut, double cost) { /* only a chat counts it */ }
        /** (2026-12-16) the chat's memory map (records, last model, model to stay on: AutopilotMemory), or null when there is no chat. */
        default Map<String, Object> memory() { return null; }
        /** (2026-12-19) models ("provider/model") to ask first, whatever the job's own order: a workflow step's choice. */
        default List<String> prefer() { return List.of(); }
    }

    /** Whether a paid model may be used now (the chat's answer to "use a paid model?"). */
    public interface PaidGate { boolean allowed(Pick p); }

    /** The candidates of a job, in order: its own list, else Talking and planning's, else every model there is (on this Mac first, then free, then paid). */
    public static List<Pick> candidates(String job) {
        AutopilotChoices choices = AutopilotChoices.load();
        List<Object> order = choices.modelsFor(job);
        if (order.isEmpty()) order = choices.modelsFor(AutopilotKeys.TALKING);
        List<Pick> all = allPicks(), out = new ArrayList<>();
        if (order.isEmpty()) {
            for (int pass = 0; pass < 3; pass++) for (Pick p : all) {
                int kind = AutopilotData.local(p.provider()) ? 0 : p.paid() ? 2 : 1;
                if (kind == pass) out.add(p);
            }
            return out;
        }
        for (Object o : order) for (Pick p : all) if (p.pm().equals(String.valueOf(o))) out.add(p);
        if (choices.autoRank()) out = ranked(job, out);
        return out;
    }

    /**
     * (2026-12-09, owner: "auto" routing by job, as FreeLLMAPI's auto) with Settings → Jobs → "Order by recent success" on, the job's
     * models are asked best first: the share of the last 20 answers each gave for this job that worked (a model with fewer than
     * 3 answers counts as 0.5, so new ones get a turn); ties keep the owner's order.
     */
    static List<Pick> ranked(String job, List<Pick> in) {
        Map<String, Object> sc = AutopilotData.read("scores.json");
        List<Pick> out = new ArrayList<>(in);
        java.util.function.ToDoubleFunction<Pick> score = p -> { List<Object> l = Util.list(Util.map(sc.get(p.pm())).get(job)); return l.size() < 3 ? 0.5 : l.stream().filter(o -> Boolean.TRUE.equals(o) || "1".equals(String.valueOf(o)) || Double.valueOf(1.0).equals(o)).count() / (double) l.size(); };
        out.sort((a, b) -> Double.compare(score.applyAsDouble(b), score.applyAsDouble(a)));   // stable: ties keep the owner's order
        return out;
    }

    /** One answer's outcome for a model on a job (the last 20 kept): 1 worked, 0 didn't (its fault: a failed or wrong answer, not a limit). */
    static void score(String pm, String job, boolean worked) {
        synchronized (AutopilotData.LOCK) {
            Map<String, Object> all = AutopilotData.read("scores.json"), m = Util.map(all.get(pm));
            List<Object> l = new ArrayList<>(Util.list(m.get(job)));
            l.add(worked ? 1 : 0);
            while (l.size() > 20) l.remove(0);
            m.put(job, l); all.put(pm, m);
            AutopilotData.write("scores.json", all, false);
        }
    }

    /** Remembers for a week that a model can't do something (tools, vision), so it isn't asked again. */
    static void learnCant(String pm, String what) {
        AutopilotRouterNotes.update(pm, m -> { Map<String, Object> c = Util.map(m.get(AutopilotKeys.CANT)); c.put(what, Util.obj(AutopilotKeys.UNTIL, Util.now() + 7 * 24 * 3600.0, Keys.AT, Util.stamp())); m.put(AutopilotKeys.CANT, c); });
    }

    public static List<Pick> allPicks() {
        List<Pick> out = new ArrayList<>();
        for (Map<String, Object> p : AutopilotData.providers()) {
            if (Util.truthy(p, AutopilotKeys.DISABLED)) continue;
            for (Map<String, Object> m : Util.maps(p.get(Keys.MODELS))) {
                if (Util.truthy(m, AutopilotKeys.DISABLED)) continue;
                out.add(new Pick(p, m, Util.str(p, Keys.ID) + "/" + Util.str(m, Keys.ID), AutopilotData.paid(p, m)));
            }
        }
        return out;
    }

    private static String nameOf(String pm, List<Pick> list) {
        for (Pick p : list) if (p.pm().equals(pm)) return label(p);
        return pm;
    }

    public static String label(Pick p) { return Util.str(p.provider(), Keys.NAME) + " · " + (Util.str(p.model(), Keys.LABEL).isBlank() ? Util.str(p.model(), Keys.ID) : Util.str(p.model(), Keys.LABEL)); }

    /** Why this model can't take this call now, or null. */
    public static String unfit(Pick p, boolean needTools, boolean needPictures, long tokens) {
        if (!AutopilotData.local(p.provider()) && !AutopilotData.hasKey(Util.str(p.provider(), Keys.ID))) return "no key";
        if (needPictures && !Util.truthy(p.model(), AutopilotKeys.VISION)) return "can't see pictures";
        if (needTools && p.model().containsKey(AutopilotKeys.TOOLS) && !Util.truthy(p.model(), AutopilotKeys.TOOLS)) return "can't use tools";
        // (2026-12-09, owner: know what each model can do before asking it) what an earlier refusal taught: kept for a week
        Map<String, Object> cant = Util.map(AutopilotRouterNotes.limit(p.pm()).get(AutopilotKeys.CANT));
        if (needTools && Util.num(Util.map(cant.get(AutopilotKeys.TOOLS)), AutopilotKeys.UNTIL) > Util.now()) return "can't use tools (learned)";
        if (needPictures && Util.num(Util.map(cant.get(AutopilotKeys.VISION)), AutopilotKeys.UNTIL) > Util.now()) return "can't see pictures (learned)";
        long ctx = (long) Util.num(p.model(), AutopilotKeys.CONTEXT);
        Map<String, Object> lim = AutopilotRouterNotes.limit(p.pm());
        if (Util.num(lim, AutopilotKeys.CONTEXT) > 0) ctx = ctx > 0 ? Math.min(ctx, (long) Util.num(lim, AutopilotKeys.CONTEXT)) : (long) Util.num(lim, AutopilotKeys.CONTEXT);
        if (ctx > 0 && tokens > ctx * 0.9) return "the chat is too long for it (" + ctx + " tokens)";
        double until = Util.num(lim, AutopilotKeys.UNTIL);
        if (until > Util.now()) return "resting until " + clock(until) + (Util.str(lim, AutopilotKeys.REASON).isBlank() ? "" : " (" + Util.str(lim, AutopilotKeys.REASON) + ")");
        long rpd = (long) Math.max(Util.num(p.model(), AutopilotKeys.RPD), 0);
        if (rpd > 0 && Util.num(Util.map(AutopilotData.usageToday().get(p.pm())), AutopilotKeys.REQUESTS) >= rpd) return "its " + rpd + " requests today are used";
        return null;
    }

    /** In how many ms the first of a job's free models that rest is free again, or -1 when none rests. */
    public static long freeAgainMs(String job) {
        double first = 0, now = Util.now();
        for (Pick p : candidates(job)) {
            if (p.paid() || (!AutopilotData.local(p.provider()) && !AutopilotData.hasKey(Util.str(p.provider(), Keys.ID)))) continue;
            double until = Util.num(AutopilotRouterNotes.limit(p.pm()), AutopilotKeys.UNTIL);
            if (until > now && (first == 0 || until < first)) first = until;
        }
        return first == 0 ? -1 : (long) ((first - now) * 1000);
    }

    public static String clock(double epochSeconds) {
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli((long) (epochSeconds * 1000)).atZone(java.time.ZoneId.systemDefault());
        long days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), t.toLocalDate());   // (found testing: "until 07:46" read as already past)
        return (days == 1 ? "tomorrow " : days > 1 ? t.toLocalDate() + " " : "") + t.toLocalTime().withNano(0);
    }

    /** One call for a job, switching as needed. tokens: an estimate of the request's size. */
    static Result call(String job, AutopilotLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches) {
        return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, null);
    }

    /** check (2026-12-09): says what's wrong with an answer (empty, unreadable tool call, no JSON…) or null; a bad
     *  answer moves on to the next model like a limit does, without resting the one that gave it. */
    public static Result call(String job, AutopilotLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches, java.util.function.Function<AutopilotLlm.Answer, String> check) {
        return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, check, 1);
    }

    /** (2026-12-09, found testing on FreeLLMAPI) when no model answered but one will be free within eleven minutes ("free again
     *  in 120 s"), even if others failed for other reasons, waiting that long and trying again beats failing the chat:
     *  up to 3 more rounds, eleven minutes at most each. */
    static final long SHORT_WAIT_MS = 660_000L;   // FreeLLMAPI's own shared limit says "free again in 120 … 600 s" for every model at once

    /**
     * (2026-12-24, found in the owner's workflow run: one "502" from a provider while the other models rested ended a two-hour
     * run) a model whose provider failed on its own side rests
     * failed_provider_rest_seconds (memory.json); when no other model answers, the call waits for it
     * and asks again, at most this many times. A provider that can't be reached at all isn't waited for: it isn't running.
     */
    static final int SIDE_FAILED_ROUNDS = 2;

    /** (2026-12-24, found in a real run: one look at a card took over eight minutes while its two models failed) a small job, such as a look or a summary, waits once, two minutes at most: its caller goes on without it. */
    static final long SMALL_WAIT_MS = 120_000L;
    /** (2026-12-24, found in a real run: nine looks one after the other each waited 90 s for nothing) a job's small asks don't wait again for ten minutes after one waited in vain. */
    private static final long IN_VAIN_MS = 600_000L;
    private static final Map<String, Long> waitedInVain = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean mayWait(String job, AutopilotLlm.Ask ask) { return !small(ask) || System.currentTimeMillis() - waitedInVain.getOrDefault(job, 0L) > IN_VAIN_MS; }
    private static boolean small(AutopilotLlm.Ask ask) { return ask.tools().isEmpty() && ask.maxTokens() <= 4096; }

    private static Result call(String job, AutopilotLlm.Ask ask, long tokens, Notes notes, PaidGate gate, String paidMode, int maxSwitches, java.util.function.Function<AutopilotLlm.Answer, String> check, int round) {
        List<Pick> list = candidates(job);
        Map<String, Object> mem = notes.memory();
        String preferred = list.isEmpty() ? "" : list.get(0).pm();
        AutopilotMemory.Values cfg = AutopilotMemory.config();
        // (2026-12-16) after a fallback the chat stays on the model that answered until the cooldown is over (every flip is a cold start)
        String stay = mem == null ? "" : AutopilotMemory.sticky(mem, job);
        for (int i = 1; i < list.size() && !stay.isEmpty(); i++) if (list.get(i).pm().equals(stay)) { list = new ArrayList<>(list); list.add(0, list.remove(i)); break; }
        List<String> first = notes.prefer();   // (2026-12-19) a workflow step's own models go first (one set up but not in the job's list too)
        if (!first.isEmpty()) {
            List<Pick> front = new ArrayList<>(), all = allPicks();
            for (String pm : first) for (Pick p : all) if (p.pm().equals(pm)) front.add(p);
            if (!front.isEmpty()) { for (Pick p : list) if (front.stream().noneMatch(f -> f.pm().equals(p.pm()))) front.add(p); list = front; preferred = list.get(0).pm(); }
        }
        long shortest = Long.MAX_VALUE;
        if (list.isEmpty()) return new Result(null, null, "No AI model is set up yet. Add a provider and its key in Connections → AI agents.", null, null);
        boolean needTools = !ask.tools().isEmpty(), needPictures = ask.messages().stream().anyMatch(m -> !Util.maps(m.get(Keys.IMAGES)).isEmpty());
        List<String> why = new ArrayList<>();
        Pick tried = null;
        String triedWhy = "";   // (2026-12-20) why the model last asked didn't serve: a switch note names its reason, not a skipped model's
        int attempts = 0;
        Map<String, Long> limitBy = new java.util.HashMap<>();   // provider id → the last "free again in" it gave in this call
        for (Pick p : list) {
            if (StopSignal.stopped()) return new Result(null, null, "Stopped.", null, null);
            String bad = unfit(p, needTools, needPictures, tokens);
            if (bad != null) {
                long left = (long) ((Util.num(AutopilotRouterNotes.limit(p.pm()), AutopilotKeys.UNTIL) - Util.now()) * 1000);
                if (bad.startsWith("resting") && left > 0 && left <= SHORT_WAIT_MS) shortest = Math.min(shortest, left);
                why.add(label(p) + ": " + bad); continue;
            }
            if (p.paid() && paidMode.equals("never")) { why.add(label(p) + ": paid models are switched off"); continue; }
            if (attempts >= maxSwitches) { why.add("stopped after " + maxSwitches + " tries"); break; }
            // asked last, just before the call: the gate may use up a one-time yes (AutopilotSpending.usePaid)
            if (p.paid() && !paidMode.equals("allowed") && !gate.allowed(p)) return new Result(null, null, null, "paid", p);
            // (2026-12-16) memory: a model with a live saved copy gets only the new part; one without gets the full prompt, shortened
            // to the summary and the last steps when the chat has just moved to it
            String lastPm = mem == null ? "" : AutopilotMemory.last(mem, job);
            boolean moved = tried != null || (!lastPm.isEmpty() && !lastPm.equals(p.pm()));
            boolean hasCopy = AutopilotRemembered.record(p, job, ask, mem) != null;
            AutopilotLlm.Ask send = moved && !hasCopy ? ask.withMessages(AutopilotMemory.compact(ask.messages(), cfg.keepMessages())) : ask;
            String sent = !moved ? "" : hasCopy ? "; its saved copy of this chat is still live, only the new part is sent"
                    : "; full prompt resent (about " + String.format("%,d", Math.round(AutopilotMemory.estimate(send) / 100.0) * 100) + " tokens)";
            if (tried != null) notes.note("switch", "Switched from " + label(tried) + " to " + label(p) + ": " + triedWhy + sent);
            else if (moved) notes.note("switch", "Switched from " + nameOf(lastPm, list) + " to " + label(p) + ": the model for this step changed" + sent);
            attempts++;
            tried = p;
            long started = System.currentTimeMillis();
            try {
                AutopilotLlm.Answer a = AutopilotRemembered.call(p, job, send, mem, cfg.timeout(send.maxTokens()));
                AutopilotRouterNotes.learn(p.pm(), a.headers());
                double cost = (a.tokensIn() * Util.num(p.model(), AutopilotKeys.PRICE_IN) + a.tokensOut() * Util.num(p.model(), AutopilotKeys.PRICE_OUT)) / 1_000_000.0;
                long in = a.tokensIn() > 0 ? a.tokensIn() : tokens;   // a provider that reports no usage: the estimate
                AutopilotData.addUsage(p.pm(), job, in, a.tokensOut(), cost);
                notes.used(p, in, a.tokensOut(), cost);
                AutopilotRouterNotes.clearHits(p.pm());
                String wrong = check == null ? null : check.apply(a);
                if (wrong != null) { score(p.pm(), job, false); why.add(label(p) + ": " + wrong); triedWhy = wrong; continue; }
                score(p.pm(), job, true);
                if (small(ask)) waitedInVain.remove(job);
                if (mem != null) {
                    AutopilotMemory.setLast(mem, job, p.pm());
                    if (p.pm().equals(preferred)) AutopilotMemory.release(mem, job); else AutopilotMemory.stay(mem, job, p.pm(), cfg.cooldownSeconds());
                }
                notes.note("served", label(p) + " · " + (System.currentTimeMillis() - started) + " ms");
                // (2026-12-15) the part of this request the provider answered from its cache (Gemini reports it): a line of its own,
                // since the "served" note is shown as the chat's model name
                String cachedIn = a.headers() == null ? null : a.headers().get(AutopilotKeys.CACHED_INPUT_HEADER);
                if (cachedIn != null) notes.note("note", cachedIn + " of " + in + " input tokens came from " + label(p) + "'s cache (not paid for again).");
                return new Result(a, p, null, null, null);
            } catch (AutopilotLlm.Fail f) {
                if (f.kind.equals("stopped")) {   // (2026-12-12) the owner pressed Stop: no next model
                    // (review 2026-12-15 #11) a call cut short may still be billed: its prompt counts (the estimate; no answer
                    // came), so a spending cap doesn't undercount
                    if (p.paid()) { double cost = tokens * Util.num(p.model(), AutopilotKeys.PRICE_IN) / 1_000_000.0; AutopilotData.addUsage(p.pm(), job, tokens, 0, cost); notes.used(p, tokens, 0, cost); }
                    return new Result(null, null, "Stopped.", null, null);
                }
                AutopilotRouterNotes.learn(p.pm(), f.headers);
                triedWhy = AutopilotRouterNotes.reason(f);
                why.add(label(p) + ": " + triedWhy);
                if (!f.kind.equals("limit") && !f.kind.equals("auth")) score(p.pm(), job, false);
                if (f.kind.equals("limit") && f.retryMs > 0 && f.retryMs <= SHORT_WAIT_MS) shortest = Math.min(shortest, f.retryMs);
                if (f.kind.equals("provider") && round <= SIDE_FAILED_ROUNDS) shortest = Math.min(shortest, Math.max(f.retryMs, cfg.failedRestSeconds() * 1000));
                switch (f.kind) {
                    case "limit" -> {
                        AutopilotRouterNotes.rest(p.pm(), f.retryMs, "limit reached");
                        // (2026-12-09, found testing on FreeLLMAPI) two models of one provider saying the same wait = a limit on the
                        // whole provider: rest its other models too instead of asking each (every ask made its shared limit longer)
                        String prov = Util.str(p.provider(), Keys.ID);
                        Long before = limitBy.put(prov, f.retryMs);
                        // only short waits (a rate window): a daily quota ends at the same time for every model but is each model's own
                        // (found testing Google AI Studio: two models out for the day rested all its models, and FreeLLMAPI's Claude, until 13:30)
                        if (before != null && f.retryMs > 0 && f.retryMs <= SHORT_WAIT_MS && Math.abs(before - f.retryMs) <= 5000)
                            for (Pick o : list) if (Util.str(o.provider(), Keys.ID).equals(prov) && Util.num(AutopilotRouterNotes.limit(o.pm()), AutopilotKeys.UNTIL) < Util.now()) AutopilotRouterNotes.restShared(o.pm(), f.retryMs);
                    }
                    case "auth" -> AutopilotRouterNotes.rest(p.pm(), 5 * 60_000L, "key refused");
                    case "provider", "network" -> AutopilotRouterNotes.rest(p.pm(), Math.max(f.retryMs, cfg.failedRestSeconds() * 1000), f.kind.equals("network") ? "couldn't reach it" : "its side failed");
                    case "context" -> AutopilotRouterNotes.learnContext(p.pm(), tokens);
                    case "missing" -> AutopilotRouterNotes.rest(p.pm(), 60 * 60_000L, "model not found");
                    default -> {   // refused, bad: try the next one
                        // (2026-12-09, found testing on FreeLLMAPI: "needs tool calling, but none of your models support tools" was asked again every turn)
                        String msg = String.valueOf(f.getMessage()).toLowerCase(java.util.Locale.ROOT);
                        if (needTools && msg.contains("tool") && (msg.contains("support") || msg.contains("not available") || msg.contains("unsupported"))) { AutopilotRouterNotes.rest(p.pm(), 6 * 60 * 60_000L, "can't use tools"); learnCant(p.pm(), "tools"); }
                        if (needPictures && (msg.contains("image") || msg.contains("vision") || msg.contains("multimodal")) && (msg.contains("support") || msg.contains("not available") || msg.contains("unsupported") || msg.contains("does not"))) learnCant(p.pm(), "vision");
                        // (2026-12-20, found in a workflow run: "Multiturn chat is not enabled for this model" was asked again every turn) a
                        // model that says this kind of chat isn't enabled for it rests for a while instead of being asked each turn
                        else if (msg.contains("not enabled") || msg.contains("is not supported for this model")) AutopilotRouterNotes.rest(p.pm(), 6 * 60 * 60_000L, "won't take this kind of chat");
                    }
                }
            }
        }
        if (small(ask) && round > 1) waitedInVain.put(job, System.currentTimeMillis());
        if (shortest <= (small(ask) ? SMALL_WAIT_MS : SHORT_WAIT_MS) && round < (small(ask) ? 2 : 4) && mayWait(job, ask)) {
            long ms = Math.max(1000L, shortest + 2000);   // (found testing: + 0.5 s woke it while the rest still showed)
            notes.note("switch", "Every model is busy for a moment: waiting " + Math.round(ms / 1000.0) + " s and trying again.");
            if (!StopSignal.sleep(ms)) return new Result(null, null, "Stopped.", null, null);   // (2026-12-12) Stop ends the wait at once
            return call(job, ask, tokens, notes, gate, paidMode, maxSwitches, check, round + 1);
        }
        return new Result(null, null, "No model could answer. " + String.join("; ", why), null, null);
    }

    /** Asks with the provider's keys in turn: one that hits its limit or is refused rests, and the next is used at once. */
    public static AutopilotLlm.Answer callWithKeys(Map<String, Object> pv, String model, AutopilotLlm.Ask ask, int timeout) throws AutopilotLlm.Fail {
        String prov = Util.str(pv, Keys.ID), style = Util.str(pv, Keys.STYLE), url = Util.str(pv, Keys.URL);
        List<Integer> order = AutopilotData.keyOrder(prov);
        if (order.size() <= 1) return AutopilotLlm.call(style, url, AutopilotData.key(prov), model, ask, timeout);
        List<String> keys = AutopilotData.keyList(prov);
        AutopilotLlm.Fail last = null;
        for (int n = 0; n < order.size(); n++) {
            int i = order.get(n);
            try { return AutopilotLlm.call(style, url, keys.get(i), model, ask, timeout); }
            catch (AutopilotLlm.Fail f) {
                last = f;
                if (!(f.kind.equals("limit") || f.kind.equals("auth")) || n == order.size() - 1) throw f;
                AutopilotData.restKey(prov, i, f.kind.equals("auth") ? 5 * 60_000L : Math.max(f.retryMs, 60_000L));
            }
        }
        throw last;
    }
}
