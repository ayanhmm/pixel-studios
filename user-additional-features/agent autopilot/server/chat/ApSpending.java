package pixelstudios.addons.autopilot.chat;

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
        if (U.truthy(c, "paid_chat")) return true;
        if (U.truthy(c, "paid_once")) { c.put("paid_once", false); return true; }
        return false;
    }

    public static void askPaid(Map<String, Object> c, ApRouter.Pick p, String job, long tokensIn, int maxOut) {
        for (Map<String, Object> a : openApprovals(c)) if (U.str(a, "kind").equals("paid")) return;
        String text = "Use a paid model? No free model can do this now; next is " + ApRouter.label(p) + " (" + ApData.JOB_NAMES.getOrDefault(job, job) + ").";
        String cost = costEstimate(p, tokensIn, maxOut);
        Map<String, Object> a = U.obj("id", "ap-" + U.hex(3), "kind", "paid", "pm", p.pm(), "text", text, "cost", cost, "state", "open", "at", U.stamp());
        U.list(c.get("approvals")).add(a);
        log(c, "approval", text, "approval", U.str(a, "id"));
    }

    /** What one answer from this model may cost (2026-12-09): what's sent, and with the longest reply it may write. */
    static String costEstimate(ApRouter.Pick p, long tokensIn, int maxOut) {
        double in = U.num(p.model(), "price_in"), out = U.num(p.model(), "price_out");
        if (in <= 0 && out <= 0) return "Its price isn't set (Connections → AI agents → its Models), so the cost isn't known.";
        String cur = U.str(ApData.settings(), "currency");
        return "This answer: about " + cur + money(tokensIn * in / 1e6) + " for the ~" + tokensIn + " tokens sent, up to " + cur + money((tokensIn * in + maxOut * out) / 1e6) + " with its longest reply.";
    }
    static String money(double v) { return String.format(java.util.Locale.ROOT, v > 0 && v < 0.01 ? "%.4f" : "%.2f", v); }

    public static void count(Map<String, Object> c, ApRouter.Result r) {
        Map<String, Object> u = U.map(c.get("usage"));
        double cost = (r.answer().tokensIn() * U.num(r.pick().model(), "price_in") + r.answer().tokensOut() * U.num(r.pick().model(), "price_out")) / 1_000_000.0;
        u.put("tokens_in", (long) U.num(u, "tokens_in") + r.answer().tokensIn());
        u.put("tokens_out", (long) U.num(u, "tokens_out") + r.answer().tokensOut());
        u.put("cost", U.num(u, "cost") + cost);
        c.put("usage", u);
        c.put("model", ApRouter.label(r.pick()));
        c.put("model_style", U.str(r.pick().provider(), "style"));
        c.put("model_id", U.str(r.pick().model(), "id"));
    }

    /** A token cap reached: stop (Ayan: per chat and per day, tokens or money; 0 = none). Money caps: moneyCap. */
    public static void capCheck(Map<String, Object> c) {
        Map<String, Object> caps = U.map(ApData.settings().get("caps")), u = U.map(c.get("usage"));
        long chatTok = (long) (U.num(u, "tokens_in") + U.num(u, "tokens_out"));
        if (U.num(caps, "chat_tokens") > 0 && chatTok >= U.num(caps, "chat_tokens")) throw new Wait("This chat reached its cap of " + (long) U.num(caps, "chat_tokens") + " tokens.");
        if (U.num(caps, "day_tokens") > 0 && ApData.tokensToday() >= U.num(caps, "day_tokens")) throw new Wait("Today's cap of " + (long) U.num(caps, "day_tokens") + " tokens is reached.");
    }

    /** A spending cap reached (2026-12-09), or null: then paid models are left out and free ones go on, instead of stopping. */
    public static String moneyCap(Map<String, Object> c) {
        Map<String, Object> caps = U.map(ApData.settings().get("caps")), u = U.map(c.get("usage"));
        String cur = U.str(ApData.settings(), "currency");
        if (U.num(caps, "chat_money") > 0 && U.num(u, "cost") >= U.num(caps, "chat_money")) return "This chat reached its spending cap of " + cur + money(U.num(caps, "chat_money")) + ".";
        if (U.num(caps, "day_money") > 0 && ApData.spentToday() >= U.num(caps, "day_money")) return "Today's spending cap of " + cur + money(U.num(caps, "day_money")) + " is reached.";
        return null;
    }

    public static boolean stopping(Map<String, Object> c) {
        if (!STOP.contains(U.str(c, "id"))) return false;
        synchronized (ApData.LOCK) { log(c, "note", "Stopped."); finish(c, "stopped", "Stopped"); }
        return true;
    }
}
