package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.chat.AutopilotChat.Wait;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** Auto-pilot: paid models and caps: asking first, counting what a chat used, stopping at a limit. */
public final class AutopilotSpending {
    private AutopilotSpending() {}

    /**
     * May the router call this paid model now? The router asks just before each paid call it makes, so "Allow once" is
     * used up here, by that one call, whether it then answers, fails or is rejected (owner's review 2026-12-11: once means
     * one paid call; a second paid model in the same turn asks again).
     */
    static boolean usePaid(Map<String, Object> c) {
        if (Util.truthy(c, AutopilotKeys.PAID_CHAT)) return true;
        synchronized (AutopilotData.LOCK) {
            if (!Util.truthy(c, AutopilotKeys.PAID_ONCE)) return false;
            c.put(AutopilotKeys.PAID_ONCE, false);
            save(c);
            return true;
        }
    }

    static void askPaid(Map<String, Object> c, AutopilotRouter.Pick p, String job, long tokensIn, int maxOut) {
        for (Map<String, Object> a : openApprovals(c)) if (Util.str(a, Keys.KIND).equals("paid")) return;
        String text = "Use a paid model? No free model can do this now; next is " + AutopilotRouter.label(p) + " (" + AutopilotData.JOB_NAMES.getOrDefault(job, job) + ").";
        String cost = costEstimate(p, tokensIn, maxOut);
        Map<String, Object> a = Util.obj(Keys.ID, "ap-" + Util.hex(3), Keys.KIND, "paid", AutopilotKeys.PM, p.pm(), Keys.TEXT, text, AutopilotKeys.COST, cost, Keys.STATE, "open", Keys.AT, Util.stamp());
        Util.list(c.get(AutopilotKeys.APPROVALS)).add(a);
        log(c, "approval", text, "approval", Util.str(a, Keys.ID));
    }

    /** What one answer from this model may cost (2026-12-09): what's sent, and with the longest reply it may write. */
    static String costEstimate(AutopilotRouter.Pick p, long tokensIn, int maxOut) {
        double in = Util.num(p.model(), AutopilotKeys.PRICE_IN), out = Util.num(p.model(), AutopilotKeys.PRICE_OUT);
        if (in <= 0 && out <= 0) return "Its price isn't set (Connections → AI agents → its Models), so the cost isn't known.";
        String cur = AutopilotChoices.load().currency();
        return "This answer: about " + cur + money(tokensIn * in / 1e6) + " for the ~" + tokensIn + " tokens sent, up to " + cur + money((tokensIn * in + maxOut * out) / 1e6) + " with its longest reply.";
    }
    static String money(double v) { return String.format(java.util.Locale.ROOT, v > 0 && v < 0.01 ? "%.4f" : "%.2f", v); }

    /** (review 2026-12-11 #3) one billed answer, as the day's usage counts it (the estimate when a provider reports no
     *  tokens; rejected answers too), so the chat's caps see everything it spent. */
    static void addUsed(Map<String, Object> c, long tokensIn, long tokensOut, double cost) {
        Map<String, Object> u = Util.map(c.get(AutopilotKeys.USAGE));
        u.put(AutopilotKeys.TOKENS_IN, (long) Util.num(u, AutopilotKeys.TOKENS_IN) + tokensIn);
        u.put(AutopilotKeys.TOKENS_OUT, (long) Util.num(u, AutopilotKeys.TOKENS_OUT) + tokensOut);
        u.put(AutopilotKeys.COST, Util.num(u, AutopilotKeys.COST) + cost);
        c.put(AutopilotKeys.USAGE, u);
    }

    /** The answer that was kept: which model gave it (its usage is already counted by addUsed). */
    static void count(Map<String, Object> c, AutopilotRouter.Result r) {
        c.put(Keys.MODEL, AutopilotRouter.label(r.pick()));
        c.put(AutopilotKeys.MODEL_STYLE, Util.str(r.pick().provider(), Keys.STYLE));
        c.put(AutopilotKeys.MODEL_ID, Util.str(r.pick().model(), Keys.ID));
    }

    /** A token cap reached: stop (owner: per chat and per day, tokens or money; 0 = none). Money caps: moneyCap. */
    static void capCheck(Map<String, Object> c) {
        AutopilotChoices choices = AutopilotChoices.load();
        Map<String, Object> u = Util.map(c.get(AutopilotKeys.USAGE));
        long chatTok = (long) (Util.num(u, AutopilotKeys.TOKENS_IN) + Util.num(u, AutopilotKeys.TOKENS_OUT));
        if (choices.cap("chat_tokens") > 0 && chatTok >= choices.cap("chat_tokens")) throw new Wait("This chat reached its cap of " + (long) choices.cap("chat_tokens") + " tokens.");
        if (choices.cap("day_tokens") > 0 && AutopilotData.tokensToday() >= choices.cap("day_tokens")) throw new Wait("Today's cap of " + (long) choices.cap("day_tokens") + " tokens is reached.");
    }

    /** A spending cap reached (2026-12-09), or null: then paid models are left out and free ones go on, instead of stopping. */
    static String moneyCap(Map<String, Object> c) {
        AutopilotChoices choices = AutopilotChoices.load();
        Map<String, Object> u = Util.map(c.get(AutopilotKeys.USAGE));
        String cur = choices.currency();
        if (choices.cap("chat_money") > 0 && Util.num(u, AutopilotKeys.COST) >= choices.cap("chat_money")) return "This chat reached its spending cap of " + cur + money(choices.cap("chat_money")) + ".";
        if (choices.cap("day_money") > 0 && AutopilotData.spentToday() >= choices.cap("day_money")) return "Today's spending cap of " + cur + money(choices.cap("day_money")) + " is reached.";
        return null;
    }

    public static boolean stopping(Map<String, Object> c) {
        if (!STOP.contains(Util.str(c, Keys.ID))) return false;
        synchronized (AutopilotData.LOCK) { log(c, "note", "Stopped."); finish(c, "stopped", "Stopped"); }
        return true;
    }
}
