package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.chat.AutopilotChat.Wait;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import static pixelstudios.addons.autopilot.chat.AutopilotPrompt.*;
import static pixelstudios.addons.autopilot.chat.AutopilotSpending.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.io.IOException;
import java.util.Map;

/** The running chat, as its tools see it: model calls counted against its caps, pictures shown in it, documents written. */
final class AutopilotChatContext extends AutopilotContext {
    AutopilotChatContext(Map<String, Object> c) { super(c); }

    @Override public AutopilotLlm.Answer llm(String job, java.util.function.Function<AutopilotLlm.Answer, String> check, AutopilotLlm.Ask ask) {
        capCheck(c);
        AutopilotChoices choices = AutopilotChoices.load();
        String capped = moneyCap(c);   // a spending cap reached: free models and ones on this Mac go on (2026-12-09)
        if (capped != null && !capped.equals(Util.str(c, AutopilotKeys.CAP_NOTED))) synchronized (AutopilotData.LOCK) { log(c, "note", capped + " Only free models and ones on this Mac from now on."); c.put(AutopilotKeys.CAP_NOTED, capped); save(c); }
        long tokens = estimate(ask.system(), ask.messages(), ask.tools());
        AutopilotRouter.Notes notes = new AutopilotRouter.Notes() {
            @Override public void note(String kind, String text) { synchronized (AutopilotData.LOCK) { if (kind.equals("served")) c.put(Keys.MODEL, text.replaceFirst(" · \\d+ ms$", "")); else log(c, kind, text, "job", job); save(c); } }
            // (review 2026-12-11 #3) every billed answer counts against this chat's caps, the rejected ones too
            @Override public Map<String, Object> memory() {
                synchronized (AutopilotData.LOCK) { if (!(c.get(AutopilotKeys.MEMORY) instanceof Map<?, ?>)) c.put(AutopilotKeys.MEMORY, new java.util.LinkedHashMap<String, Object>()); return Util.map(c.get(AutopilotKeys.MEMORY)); }
            }
            @Override public void used(AutopilotRouter.Pick p, long tokensIn, long tokensOut, double cost) { synchronized (AutopilotData.LOCK) { addUsed(c, tokensIn, tokensOut, cost); } }
            // (2026-12-19) a workflow's step asks its own models first
            @Override public List<String> prefer() { synchronized (AutopilotData.LOCK) { return Util.list(c.get(AutopilotKeys.WF_MODELS)).stream().map(String::valueOf).toList(); } }
        };
        AutopilotRouter.Result r = AutopilotRouter.call(job, ask, tokens, notes, p -> usePaid(c), capped != null ? "never" : choices.paid(), choices.maxSwitches(), check);
        if ("paid".equals(r.need())) {
            synchronized (AutopilotData.LOCK) { askPaid(c, r.needPick(), job, tokens, ask.maxTokens()); }
            throw new Wait("needs a yes for a paid model");
        }
        if (r.answer() == null && capped != null) throw new Wait(capped + " No free model could answer either.");
        if (r.answer() == null) throw new IllegalStateException(r.failure());
        synchronized (AutopilotData.LOCK) { count(c, r); }
        return r.answer();
    }

    @Override public AutopilotTools.Out finishStep(Map<String, Object> a) { return AutopilotWorkflowSteps.finish(c, a); }

    @Override public AutopilotTools.Out nextLine(Map<String, Object> a) { return AutopilotFreshReader.next(c, a); }

    @Override public void picture(String url, String caption) { synchronized (AutopilotData.LOCK) { log(c, "picture", caption, "url", url); save(c); } }

    @Override public AutopilotTools.Out writeDocument(Map<String, Object> a) throws IOException { return AutopilotWriteDocument.write(this, a); }

    @Override public AutopilotTools.Out undoTurn(boolean previous) throws IOException {
        long now = AutopilotTurnUndo.turn(c), turn = previous ? now - 1 : now;
        if (turn <= 0 || !AutopilotTurnUndo.undoable(c).contains(turn))
            return AutopilotTools.Out.err((previous ? "The message before this one" : "This message") + " has nothing left to undo.");
        List<Object> report = AutopilotTurnUndo.undo(c, turn);
        return AutopilotTools.Out.ok("Undone: " + String.join("; ", report.stream().map(String::valueOf).toList())
                + ". Read the videos again before changing them: they are as they were before " + (previous ? "the owner's previous message" : "this message") + ".");
    }
}
