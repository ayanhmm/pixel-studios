package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.ApChoices;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.autopilot.ApData;
import pixelstudios.addons.autopilot.ApRouter;
import pixelstudios.util.U;
import java.util.Map;
import pixelstudios.addons.autopilot.ApTools.*;
import pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.ApTools.*;
import static pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApResources.*;
import static pixelstudios.addons.autopilot.tools.ApDocFixes.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;

/** Auto-pilot: paid models and caps: asking first, counting what a chat used, stopping at a limit. */
public final class ApSpending {
    private ApSpending() {}

    public static boolean paidOk(Map<String, Object> c) {
        if (U.truthy(c, AutopilotKeys.PAID_CHAT)) return true;
        if (U.truthy(c, AutopilotKeys.PAID_ONCE)) { c.put(AutopilotKeys.PAID_ONCE, false); return true; }
        return false;
    }

    public static void askPaid(Map<String, Object> c, ApRouter.Pick p, String job, long tokensIn, int maxOut) {
        for (Map<String, Object> a : openApprovals(c)) if (U.str(a, Keys.KIND).equals("paid")) return;
        String text = "Use a paid model? No free model can do this now; next is " + ApRouter.label(p) + " (" + ApData.JOB_NAMES.getOrDefault(job, job) + ").";
        String cost = costEstimate(p, tokensIn, maxOut);
        Map<String, Object> a = U.obj(Keys.ID, "ap-" + U.hex(3), Keys.KIND, "paid", AutopilotKeys.PM, p.pm(), Keys.TEXT, text, AutopilotKeys.COST, cost, Keys.STATE, "open", Keys.AT, U.stamp());
        U.list(c.get(AutopilotKeys.APPROVALS)).add(a);
        log(c, "approval", text, "approval", U.str(a, Keys.ID));
    }

    /** What one answer from this model may cost (2026-12-09): what's sent, and with the longest reply it may write. */
    static String costEstimate(ApRouter.Pick p, long tokensIn, int maxOut) {
        double in = U.num(p.model(), AutopilotKeys.PRICE_IN), out = U.num(p.model(), AutopilotKeys.PRICE_OUT);
        if (in <= 0 && out <= 0) return "Its price isn't set (Connections → AI agents → its Models), so the cost isn't known.";
        String cur = ApChoices.load().currency();
        return "This answer: about " + cur + money(tokensIn * in / 1e6) + " for the ~" + tokensIn + " tokens sent, up to " + cur + money((tokensIn * in + maxOut * out) / 1e6) + " with its longest reply.";
    }
    static String money(double v) { return String.format(java.util.Locale.ROOT, v > 0 && v < 0.01 ? "%.4f" : "%.2f", v); }

    public static void count(Map<String, Object> c, ApRouter.Result r) {
        Map<String, Object> u = U.map(c.get(AutopilotKeys.USAGE));
        double cost = (r.answer().tokensIn() * U.num(r.pick().model(), AutopilotKeys.PRICE_IN) + r.answer().tokensOut() * U.num(r.pick().model(), AutopilotKeys.PRICE_OUT)) / 1_000_000.0;
        u.put(AutopilotKeys.TOKENS_IN, (long) U.num(u, AutopilotKeys.TOKENS_IN) + r.answer().tokensIn());
        u.put(AutopilotKeys.TOKENS_OUT, (long) U.num(u, AutopilotKeys.TOKENS_OUT) + r.answer().tokensOut());
        u.put(AutopilotKeys.COST, U.num(u, AutopilotKeys.COST) + cost);
        c.put(AutopilotKeys.USAGE, u);
        c.put(Keys.MODEL, ApRouter.label(r.pick()));
        c.put(AutopilotKeys.MODEL_STYLE, U.str(r.pick().provider(), Keys.STYLE));
        c.put(AutopilotKeys.MODEL_ID, U.str(r.pick().model(), Keys.ID));
    }

    /** A token cap reached: stop (Ayan: per chat and per day, tokens or money; 0 = none). Money caps: moneyCap. */
    public static void capCheck(Map<String, Object> c) {
        ApChoices choices = ApChoices.load();
        Map<String, Object> u = U.map(c.get(AutopilotKeys.USAGE));
        long chatTok = (long) (U.num(u, AutopilotKeys.TOKENS_IN) + U.num(u, AutopilotKeys.TOKENS_OUT));
        if (choices.cap("chat_tokens") > 0 && chatTok >= choices.cap("chat_tokens")) throw new Wait("This chat reached its cap of " + (long) choices.cap("chat_tokens") + " tokens.");
        if (choices.cap("day_tokens") > 0 && ApData.tokensToday() >= choices.cap("day_tokens")) throw new Wait("Today's cap of " + (long) choices.cap("day_tokens") + " tokens is reached.");
    }

    /** A spending cap reached (2026-12-09), or null: then paid models are left out and free ones go on, instead of stopping. */
    public static String moneyCap(Map<String, Object> c) {
        ApChoices choices = ApChoices.load();
        Map<String, Object> u = U.map(c.get(AutopilotKeys.USAGE));
        String cur = choices.currency();
        if (choices.cap("chat_money") > 0 && U.num(u, AutopilotKeys.COST) >= choices.cap("chat_money")) return "This chat reached its spending cap of " + cur + money(choices.cap("chat_money")) + ".";
        if (choices.cap("day_money") > 0 && ApData.spentToday() >= choices.cap("day_money")) return "Today's spending cap of " + cur + money(choices.cap("day_money")) + " is reached.";
        return null;
    }

    public static boolean stopping(Map<String, Object> c) {
        if (!STOP.contains(U.str(c, Keys.ID))) return false;
        synchronized (ApData.LOCK) { log(c, "note", "Stopped."); finish(c, "stopped", "Stopped"); }
        return true;
    }
}
