package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotFinalCheck;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotVariantFollowUp;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.chat.AutopilotChat.Wait;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import static pixelstudios.addons.autopilot.chat.AutopilotOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.AutopilotPrompt.*;
import static pixelstudios.addons.autopilot.chat.AutopilotSpending.*;
import static pixelstudios.addons.autopilot.chat.AutopilotPageJobs.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Auto-pilot: one turn of a chat: ask the model, run the tools it calls, keep the conversation small. */
final class AutopilotTurn {
    private AutopilotTurn() {}

    /** One turn: model, tools, model… until it answers, waits for the owner, or stops. */
    static void turn(String id) {
        Map<String, Object> c;
        // (review 2026-12-11 #4, #5) only a chat that is still meant to work: one stopped (or answered) after it was queued,
        // or queued again by a turn that has since finished its work, isn't run
        synchronized (AutopilotData.LOCK) { c = chat(id); if (c == null || !Util.str(c, Keys.STATE).equals("working")) return; save(c); }
        AutopilotContext ctx = new AutopilotChatContext(c);
        for (;;) {
            if (stopping(c)) return;
            AutopilotChoices choices = AutopilotChoices.load();
            Map<String, Object> s = choices.all();
            if (choices.paused()) { paused(c); return; }
            if (!Util.maps(c.get(AutopilotKeys.PENDING)).isEmpty()) {
                if (!runPending(c, ctx, s)) return;
                if (AutopilotWorkflowSteps.handedOver(c) && over(c, lookAll(c))) return;
                continue;
            }
            synchronized (AutopilotData.LOCK) {
                for (Object n : Util.list(c.get(Keys.NOTES))) Util.list(c.get(AutopilotKeys.MESSAGES)).add(Util.obj(Keys.ROLE, "user", Keys.TEXT, "(A note from the studio, not the owner) " + n));
                c.put(Keys.NOTES, new ArrayList<>());
            }
            long most = AutopilotWorkflowSteps.maxSteps(c, choices.maxSteps());   // (2026-12-19) a workflow's step may have its own limit
            if (Util.num(c, AutopilotKeys.TURN_STEPS) >= most) { synchronized (AutopilotData.LOCK) { log(c, "note", "Reached the limit of " + most + " steps for one message."); finish(c, "stopped", "Step limit reached: press Continue to go on"); } return; }
            c.put(AutopilotKeys.TURN_STEPS, (long) Util.num(c, AutopilotKeys.TURN_STEPS) + 1);
            synchronized (AutopilotData.LOCK) { AutopilotWorkflowSteps.fewLeft(c, most); }
            List<Object> stepGroups = AutopilotWorkflowSteps.groups(c);   // (2026-12-19) a workflow's step: only its own tools
            List<Map<String, Object>> tools = stepGroups != null ? AutopilotToolOffering.offeredStep(s, stepGroups) : AutopilotToolOffering.offered(s, Util.list(c.get(AutopilotKeys.TOOL_GROUPS)));
            AutopilotLlm.Answer a;
            try {
                synchronized (AutopilotData.LOCK) { slim(c); }
                // (2026-12-12) the standing instructions are put together once a step (they were twice: the size check and the request)
                String sys = system(c);
                if (compact(c, ctx, tools, sys)) sys = system(c);
                // (2026-12-12) only what the page shows changes: kept in memory, where the page reads it, not written to the file
                synchronized (AutopilotData.LOCK) { c.put(Keys.STATUS, "Thinking…"); }
                a = ctx.llm("talking", AutopilotTurn::badTalk, new AutopilotLlm.Ask(sys, Util.maps(c.get(AutopilotKeys.MESSAGES)), tools, 8192));
            } catch (Wait w) {
                synchronized (AutopilotData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                return;
            } catch (IllegalStateException e) {
                if (stopping(c)) return;   // (2026-12-12) Stop ended the model call: stopped, not failed
                if (AutopilotWorkflowSteps.waitForModels(c)) continue;
                synchronized (AutopilotData.LOCK) { log(c, "error", e.getMessage()); finish(c, "failed", "No model could answer: see the chat"); }
                return;
            }
            if (stopping(c)) return;
            // the check before done reads the videos' warnings (a whole studio state each) before the lock, not under it
            Map<String, String> warnings = a.calls().isEmpty() ? lookAll(c) : Map.of();
            synchronized (AutopilotData.LOCK) {
                // (2026-12-12) unchecked drawings and variants, warnings left; (2026-12-19) the video read again before the closing message:
                // each once per owner message. A closing message that must say "I couldn't review it" gets the line when it leaves it out.
                String left = null, text = a.text();
                if (a.calls().isEmpty()) {
                    left = leftToDo(c, warnings);
                    if (left == null) text = AutopilotWorkingVideo.closing(c, text);
                }
                Map<String, Object> m = Util.obj(Keys.ROLE, "assistant", Keys.TEXT, text, AutopilotKeys.CALLS, a.calls());
                if (a.raw() != null && !a.raw().isEmpty()) { m.put(AutopilotKeys.RAW, a.raw()); m.put(AutopilotKeys.RAW_STYLE, Util.str(c, AutopilotKeys.MODEL_STYLE)); m.put(AutopilotKeys.RAW_MODEL, Util.str(c, AutopilotKeys.MODEL_ID)); }
                Util.list(c.get(AutopilotKeys.MESSAGES)).add(m);
                if (!text.isBlank()) log(c, "assistant", text, "model", Util.str(c, Keys.MODEL));
                if (a.calls().isEmpty()) {
                    if (left != null) { c.put(Keys.NOTES, new ArrayList<Object>(List.of(left))); log(c, "note", left); save(c); continue; }
                    finish(c, "done", "Done"); return;
                }
                c.put(AutopilotKeys.PENDING, new ArrayList<Object>(a.calls()));
                save(c);
            }
        }
    }

    /** The warnings of the videos still to be checked before the chat is done (read before the lock). */
    private static Map<String, String> lookAll(Map<String, Object> c) {
        Map<String, Object> todo;
        synchronized (AutopilotData.LOCK) { todo = Util.map(c.get(AutopilotKeys.VARIANTS_TODO)).isEmpty() && !Util.truthy(c, AutopilotKeys.CHECK_NUDGED) ? new LinkedHashMap<>(Util.map(c.get(AutopilotKeys.CHECK_TODO))) : Map.of(); }
        return todo.isEmpty() ? Map.of() : AutopilotFinalCheck.lookAll(todo);
    }

    /** What the chat still has to do before it is done, or null (each said once per owner message). */
    private static String leftToDo(Map<String, Object> c, Map<String, String> warnings) {
        String left = AutopilotVariantFollowUp.nudge(c);
        if (left == null) left = AutopilotFinalCheck.nudge(c, warnings);
        if (left == null) left = AutopilotWorkflowSteps.nudge(c);   // (2026-12-19) a step that hasn't handed over its output: once
        return left == null ? AutopilotWorkingVideo.nudge(c) : left;
    }

    /**
     * (2026-12-24, found in real runs: each step cost one more model call, 24,000 tokens and up to 100 s, only to say goodbye) a
     * workflow's step that has handed over its output is done, unless the checks before done still find something.
     */
    private static boolean over(Map<String, Object> c, Map<String, String> warnings) {
        synchronized (AutopilotData.LOCK) {
            String left = leftToDo(c, warnings);
            if (left == null) { finish(c, "done", "Done"); return true; }
            c.put(Keys.NOTES, new ArrayList<Object>(List.of(left)));
            log(c, "note", left);
            save(c);
            return false;
        }
    }

    /** What's wrong with a Talking and planning answer, or null: then the next model is tried (2026-12-09). */
    static String badTalk(AutopilotLlm.Answer a) {
        if (a.text().isBlank() && a.calls().isEmpty()) return "it gave an empty answer";
        for (Map<String, Object> k : a.calls()) if (Util.map(k.get(AutopilotKeys.ARGS)).containsKey(AutopilotKeys._UNREADABLE)) return "its tool call " + Util.str(k, Keys.NAME) + " couldn't be read";
        return null;
    }

    /* Runs the waiting tool calls in order; false when one waits for the owner (or the chat stopped). */
    /**
     * (2026-12-12) Pause stops a chat before its next step or tool, as Stopped, so
     * its Continue button shows (it used to wait as "waiting", which has no Continue, so a paused chat could never go on).
     * The tool calls not run yet stay, and run on Continue.
     */
    static void paused(Map<String, Object> c) {
        synchronized (AutopilotData.LOCK) { log(c, "note", "Paused (Settings → Permissions → Pause). Turn Pause off, then press Continue."); finish(c, "stopped", "Paused: turn Pause off, then Continue"); }
    }

    static boolean runPending(Map<String, Object> c, AutopilotContext ctx, Map<String, Object> s) {
        for (;;) {
            if (stopping(c)) return false;
            if (AutopilotChoices.load().paused()) { paused(c); return false; }
            Map<String, Object> call;
            synchronized (AutopilotData.LOCK) {
                List<Map<String, Object>> pending = Util.maps(c.get(AutopilotKeys.PENDING));
                if (pending.isEmpty()) return true;
                call = pending.get(0);
            }
            String name = Util.str(call, Keys.NAME);
            Map<String, Object> args = Util.map(call.get(AutopilotKeys.ARGS));
            AutopilotTools.Tool t = AutopilotToolOffering.tool(name);
            List<Object> stepGroups = AutopilotWorkflowSteps.groups(c);
            boolean outsideStep = t != null && !AutopilotToolOffering.stepMay(stepGroups, t);   // (2026-12-19) a step uses only the tools it was given
            String mode = t == null || outsideStep ? "never" : AutopilotToolOffering.mode(s, t);
            // (2026-12-09, found testing: refused twice, a model passed as_is itself) as_is is the owner's to give: it asks
            if (t != null && Util.truthy(args, AutopilotKeys.AS_IS) && mode.equals("allowed")) mode = "ask";
            String sum = t == null ? name : AutopilotToolOffering.summary(name, args);
            if (t != null && mode.equals("ask") && !Util.list(c.get(Keys.ALLOW)).contains(name) && !Util.truthy(call, AutopilotKeys.APPROVED) && !Util.truthy(call, AutopilotKeys.DENIED)) {
                synchronized (AutopilotData.LOCK) {
                    boolean open = false;
                    for (Map<String, Object> a : openApprovals(c)) if (Util.str(a, AutopilotKeys.CALL).equals(Util.str(call, Keys.ID))) open = true;
                    if (!open) {
                        Map<String, Object> a = Util.obj(Keys.ID, "ap-" + Util.hex(3), Keys.KIND, "tool", AutopilotKeys.TOOL, name, Keys.GROUP, t.group(), AutopilotKeys.CALL, Util.str(call, Keys.ID), Keys.TEXT, sum, AutopilotKeys.ARGS, args, Keys.STATE, "open", Keys.AT, Util.stamp());
                        Util.list(c.get(AutopilotKeys.APPROVALS)).add(a);
                        log(c, "approval", sum, "approval", Util.str(a, Keys.ID), "tool", name);
                    }
                    finish(c, "waiting", "Waiting for you");
                }
                return false;
            }
            AutopilotTools.Out out;
            if (t == null) out = AutopilotTools.Out.err("There is no tool " + name + ".");
            else if (outsideStep) out = AutopilotTools.Out.err("This workflow step can only use the tools it was given (" + stepGroups + ", and finish_step). Do the task with those, or hand over what you have.");
            else if (mode.equals("never")) out = AutopilotTools.Out.err("The owner doesn't allow " + name + ".");
            else if (Util.truthy(call, AutopilotKeys.DENIED)) out = AutopilotTools.Out.err("The owner said no to this." + (Util.str(call, AutopilotKeys.DENY_REASON).isBlank() ? "" : " Their reason: " + Util.str(call, AutopilotKeys.DENY_REASON))
                    + " Don't try another way around it; follow their reason, or ask them if needed.");
            else {
                synchronized (AutopilotData.LOCK) { c.put(Keys.STATUS, sum + "…"); }
                AutopilotTurnUndo.before(c, t.group(), args);   // (2026-12-17) the first change to a video in a turn keeps it as it was
                try { out = AutopilotTools.run(ctx, name, args); }
                catch (Wait w) {
                    synchronized (AutopilotData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                    return false;
                } catch (IllegalStateException e) { out = AutopilotTools.Out.err(e.getMessage()); }
            }
            // a picture's variants are read before the lock (Store.LOCK is never taken inside the chat's lock)
            boolean ok = !out.error();
            Map<String, Object> variants = AutopilotVariantFollowUp.look(name, args, ok);
            synchronized (AutopilotData.LOCK) {
                String edit = Util.truthy(call, Keys.EDITED) ? "(The owner changed your input before it ran. It ran with: " + Util.cut(Json.write(args), 2000) + ")\n" : "";
                String more = AutopilotVariantFollowUp.after(c, name, args, ok, variants);   // (2026-12-12) its side view and other variants follow
                AutopilotFinalCheck.after(c, name, args, ok, out.made());   // (2026-12-12) what to check before it's done
                AutopilotWorkingVideo.after(c, name, args, ok, Util.truthy(call, AutopilotKeys.DENIED), out.text(), out.made());   // (2026-12-19) the video it works on
                List<Map<String, Object>> pending = Util.maps(c.get(AutopilotKeys.PENDING));   // (2026-12-24) empty: Stop answered this call while it ran
                if (!pending.isEmpty()) toolResult(c, call, edit + (out.error() ? "Error: " + out.text() : out.text() + more));
                log(c, "step", sum, "tool", name, "ok", !out.error(), "detail", Util.cut(out.text(), LOG_DETAIL));
                if (out.made() != null) { Map<String, Object> m = new LinkedHashMap<>(out.made()); m.put(AutopilotKeys.TURN, AutopilotTurnUndo.turn(c)); Util.list(c.get(Keys.MADE)).add(m); }
                if (out.pageJob() != null) {
                    Map<String, Object> j = new LinkedHashMap<>(out.pageJob());
                    j.put(Keys.ID, "pj-" + Util.hex(3)); j.put(Keys.STATE, "waiting"); j.put(Keys.AT, Util.stamp()); j.put(AutopilotKeys.TURN, AutopilotTurnUndo.turn(c));
                    Util.list(c.get(AutopilotKeys.PAGE_JOBS)).add(j);
                    log(c, "page_job", jobWhat(Util.str(j, Keys.KIND)) + " “" + Util.str(j, Keys.TITLE) + "” waits for an Auto-pilot page", "job", Util.str(j, Keys.ID));
                    AutopilotPageRunner.wake();
                }
                if (!pending.isEmpty()) pending.remove(0);
                c.put(AutopilotKeys.PENDING, new ArrayList<Object>(pending));
                save(c);
            }
        }
    }

    /** (2026-12-19, owner: "the chat log cuts tool results at 1,500 characters, so reviews are hard to audit later") how much of a
     *  tool's answer the chat's log keeps: a whole review_video or check_built_video answer, as the model got it. */
    static final int LOG_DETAIL = 20_000;

    /* When the chat grows past what its model holds, older messages are summarised by the Summarising job. */
    /**
     * (2026-12-09, found testing on FreeLLMAPI: drawing one character took 974,000 tokens, every step resending each earlier
     * SVG and guide part in full) tool answers older than the last three are cut to 1,200 characters, and long values in
     * older calls' arguments (a whole SVG) to 200; the model is told it can call again for the full text. Messages that carry
     * a provider's own copy (raw) are left alone.
     * (2026-12-12) in batches: only once the older long parts add up to
     * SLIM_AT characters (or four of them wait). Cutting one each step changed the start of every request, so a provider's
     * prompt cache (Anthropic, OpenAI, Gemini keep an unchanged start for minutes, cheaper and faster) never matched past it.
     * A shortened answer keeps the ids it named (img-…, r-…), so the model doesn't guess them or search again.
     */
    static final int SLIM_AT = 24_000;
    static final java.util.regex.Pattern ID = java.util.regex.Pattern.compile("\\b[a-z][a-z0-9]{0,11}-[0-9a-f]{6,16}\\b");

    static void slim(Map<String, Object> c) {
        List<Map<String, Object>> msgs = Util.maps(c.get(AutopilotKeys.MESSAGES));
        List<Map<String, Object>> answers = new ArrayList<>(), calls = new ArrayList<>();
        int toolsSeen = 0, callsSeen = 0;
        long waiting = 0;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            Map<String, Object> m = msgs.get(i);
            if (Util.str(m, Keys.ROLE).equals("tool") && ++toolsSeen > 3 && Util.str(m, Keys.TEXT).length() > 2000 && !Util.truthy(m, AutopilotKeys.SLIM)) { answers.add(m); waiting += Util.str(m, Keys.TEXT).length(); }
            if (Util.str(m, Keys.ROLE).equals("assistant") && !Util.maps(m.get(AutopilotKeys.CALLS)).isEmpty() && ++callsSeen > 3 && !m.containsKey(AutopilotKeys.RAW) && !Util.truthy(m, AutopilotKeys.SLIM)) {
                long big = 0;
                for (Map<String, Object> k : Util.maps(m.get(AutopilotKeys.CALLS))) for (Object v : Util.map(k.get(AutopilotKeys.ARGS)).values()) if (v instanceof String t && t.length() > 1500) big += t.length();
                if (big > 0) { calls.add(m); waiting += big; } else m.put(AutopilotKeys.SLIM, true);
            }
        }
        if (waiting < SLIM_AT && answers.size() + calls.size() < 4) return;   // the start of the request stays as it was
        for (Map<String, Object> m : answers) {
            String t = Util.str(m, Keys.TEXT), rest = t.substring(1200);
            java.util.Set<String> ids = new java.util.LinkedHashSet<>();
            java.util.regex.Matcher mt = ID.matcher(rest);
            while (mt.find() && ids.size() < 40) if (!t.substring(0, 1200).contains(mt.group())) ids.add(mt.group());
            m.put(Keys.TEXT, t.substring(0, 1200) + "\n[…an older answer, shortened to save space: call the tool again if you need it in full"
                    + (ids.isEmpty() ? "" : ". Ids it also named: " + String.join(", ", ids)) + "]");
            m.put(AutopilotKeys.SLIM, true);
        }
        for (Map<String, Object> m : calls) {
            for (Map<String, Object> k : Util.maps(m.get(AutopilotKeys.CALLS))) {
                Map<String, Object> args = Util.map(k.get(AutopilotKeys.ARGS));
                for (Map.Entry<String, Object> e : args.entrySet()) if (e.getValue() instanceof String v && v.length() > 1500) e.setValue(v.substring(0, 200) + "…[shortened]");
            }
            m.put(AutopilotKeys.SLIM, true);
        }
    }

    /** True when it summarised (the standing instructions then carry the new summary). */
    static boolean compact(Map<String, Object> c, AutopilotContext ctx, List<Map<String, Object>> tools, String sys) {
        List<Map<String, Object>> msgs = Util.maps(c.get(AutopilotKeys.MESSAGES));
        long budget = 24_000;
        for (AutopilotRouter.Pick p : AutopilotRouter.candidates("talking")) if (AutopilotRouter.unfit(p, false, false, 0) == null) { if (Util.num(p.model(), AutopilotKeys.CONTEXT) > 0) budget = (long) (Util.num(p.model(), AutopilotKeys.CONTEXT) * 0.6); break; }
        if (estimate(sys, msgs, tools) < budget || msgs.size() < 10) return false;
        int cut = -1;   // keep the last ~8 messages, cutting just before an owner's message so tool calls stay with their results
        for (int i = msgs.size() - 8; i > 0; i--) if (Util.str(msgs.get(i), Keys.ROLE).equals("user")) { cut = i; break; }
        if (cut <= 0) return false;
        StringBuilder old = new StringBuilder();
        for (Map<String, Object> m : msgs.subList(0, cut)) {
            old.append(Util.str(m, Keys.ROLE)).append(": ").append(Util.cut(Util.str(m, Keys.TEXT), 3000));
            for (Map<String, Object> k : Util.maps(m.get(AutopilotKeys.CALLS))) old.append(" [called ").append(Util.str(k, Keys.NAME)).append(" ").append(Util.cut(Json.write(k.get(AutopilotKeys.ARGS)), 300)).append("]");
            old.append("\n");
        }
        String summary;
        try {
            summary = ctx.llm("summarising", new AutopilotLlm.Ask("Summarise this part of a chat between the owner of a video studio and its Auto-pilot. Keep every decision, id (projects, videos, drafts), name, rule the owner gave, and what is still to do. Plain bullet points. "
                    + "Keep the line \"" + AutopilotWorkingVideo.LINE + "…\" as it is.",
                    List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, (Util.str(c, Keys.SUMMARY).isBlank() ? "" : "Summary so far:\n" + Util.str(c, Keys.SUMMARY) + "\n\nThen:\n") + Util.cut(old.toString(), 200_000))), List.of(), 2048)).text();
        } catch (IllegalStateException e) { summary = Util.str(c, Keys.SUMMARY) + "\n(Older messages were left out: they couldn't be summarised.)"; }
        synchronized (AutopilotData.LOCK) {
            c.put(Keys.SUMMARY, AutopilotWorkingVideo.keepIn(c, summary));   // (2026-12-19) "the video we are working on" survives each shortening
            c.put(AutopilotKeys.MESSAGES, new ArrayList<Object>(msgs.subList(cut, msgs.size())));
            log(c, "note", "Summarised the older part of this chat to keep it short.");
            save(c);
        }
        return true;
    }
}
