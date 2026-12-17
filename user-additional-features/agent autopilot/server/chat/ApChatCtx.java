package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.ApChoices;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.addons.autopilot.llm.ApRouter;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.addons.autopilot.chat.ApChat.Wait;
import static pixelstudios.addons.autopilot.chat.ApChat.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.List;
import java.io.IOException;
import java.util.Map;

/** The running chat, as its tools see it: model calls counted against its caps, pictures shown in it, documents written. */
final class ApChatCtx extends ApCtx {
    ApChatCtx(Map<String, Object> c) { super(c); }

    @Override public ApLlm.Answer llm(String job, java.util.function.Function<ApLlm.Answer, String> check, ApLlm.Ask ask) {
        capCheck(c);
        ApChoices choices = ApChoices.load();
        String capped = moneyCap(c);   // a spending cap reached: free models and ones on this Mac go on (2026-12-09)
        if (capped != null && !capped.equals(U.str(c, AutopilotKeys.CAP_NOTED))) synchronized (ApData.LOCK) { log(c, "note", capped + " Only free models and ones on this Mac from now on."); c.put(AutopilotKeys.CAP_NOTED, capped); save(c); }
        long tokens = estimate(ask.system(), ask.messages(), ask.tools());
        ApRouter.Notes notes = new ApRouter.Notes() {
            @Override public void note(String kind, String text) { synchronized (ApData.LOCK) { if (kind.equals("served")) c.put(Keys.MODEL, text.replaceFirst(" · \\d+ ms$", "")); else log(c, kind, text, "job", job); save(c); } }
            // (review 2026-12-11 #3) every billed answer counts against this chat's caps, the rejected ones too
            @Override public Map<String, Object> memory() {
                synchronized (ApData.LOCK) { if (!(c.get(AutopilotKeys.MEMORY) instanceof Map<?, ?>)) c.put(AutopilotKeys.MEMORY, new java.util.LinkedHashMap<String, Object>()); return U.map(c.get(AutopilotKeys.MEMORY)); }
            }
            @Override public void used(ApRouter.Pick p, long tokensIn, long tokensOut, double cost) { synchronized (ApData.LOCK) { addUsed(c, tokensIn, tokensOut, cost); } }
        };
        ApRouter.Result r = ApRouter.call(job, ask, tokens, notes, p -> usePaid(c), capped != null ? "never" : choices.paid(), choices.maxSwitches(), check);
        if ("paid".equals(r.need())) {
            synchronized (ApData.LOCK) { askPaid(c, r.needPick(), job, tokens, ask.maxTokens()); }
            throw new Wait("needs a yes for a paid model");
        }
        if (r.answer() == null && capped != null) throw new Wait(capped + " No free model could answer either.");
        if (r.answer() == null) throw new IllegalStateException(r.failure());
        synchronized (ApData.LOCK) { count(c, r); }
        return r.answer();
    }

    @Override public void picture(String url, String caption) { synchronized (ApData.LOCK) { log(c, "picture", caption, "url", url); save(c); } }

    @Override public ApTools.Out writeDocument(Map<String, Object> a) throws IOException { return ApWriteDocument.write(this, a); }

    @Override public ApTools.Out undoTurn(boolean previous) throws IOException {
        long now = ApTurnUndo.turn(c), turn = previous ? now - 1 : now;
        if (turn <= 0 || !ApTurnUndo.undoable(c).contains(turn))
            return ApTools.Out.err((previous ? "The message before this one" : "This message") + " has nothing left to undo.");
        List<Object> report = ApTurnUndo.undo(c, turn);
        return ApTools.Out.ok("Undone: " + String.join("; ", report.stream().map(String::valueOf).toList())
                + ". Read the videos again before changing them: they are as they were before " + (previous ? "the owner's previous message" : "this message") + ".");
    }
}
