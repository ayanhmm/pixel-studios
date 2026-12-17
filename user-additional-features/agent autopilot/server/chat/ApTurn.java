package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.ApChoices;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.addons.autopilot.llm.ApRouter;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApFinalCheck;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.addons.autopilot.tools.ApVariantFollowUp;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.addons.autopilot.chat.ApChat.Wait;
import static pixelstudios.addons.autopilot.chat.ApChat.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Auto-pilot: one turn of a chat: ask the model, run the tools it calls, keep the conversation small. */
final class ApTurn {
    private ApTurn() {}

    /** One turn: model, tools, model… until it answers, waits for the owner, or stops. */
    static void turn(String id) {
        Map<String, Object> c;
        // (review 2026-12-11 #4, #5) only a chat that is still meant to work: one stopped (or answered) after it was queued,
        // or queued again by a turn that has since finished its work, isn't run
        synchronized (ApData.LOCK) { c = chat(id); if (c == null || !U.str(c, Keys.STATE).equals("working")) return; save(c); }
        ApCtx ctx = new ApChatCtx(c);
        for (;;) {
            if (stopping(c)) return;
            ApChoices choices = ApChoices.load();
            Map<String, Object> s = choices.all();
            if (choices.paused()) { paused(c); return; }
            if (!U.maps(c.get(AutopilotKeys.PENDING)).isEmpty()) { if (!runPending(c, ctx, s)) return; continue; }
            synchronized (ApData.LOCK) {
                for (Object n : U.list(c.get(Keys.NOTES))) U.list(c.get(AutopilotKeys.MESSAGES)).add(U.obj(Keys.ROLE, "user", Keys.TEXT, "(A note from the studio, not the owner) " + n));
                c.put(Keys.NOTES, new ArrayList<>());
            }
            if (U.num(c, AutopilotKeys.TURN_STEPS) >= choices.maxSteps()) { synchronized (ApData.LOCK) { log(c, "note", "Reached the limit of " + choices.maxSteps() + " steps for one message."); finish(c, "stopped", "Step limit reached: press Continue to go on"); } return; }
            c.put(AutopilotKeys.TURN_STEPS, (long) U.num(c, AutopilotKeys.TURN_STEPS) + 1);
            List<Map<String, Object>> tools = ApToolOffering.offered(s, U.list(c.get(AutopilotKeys.TOOL_GROUPS)));
            ApLlm.Answer a;
            try {
                synchronized (ApData.LOCK) { slim(c); }
                // (2026-12-12) the standing instructions are put together once a step (they were twice: the size check and the request)
                String sys = system(c);
                if (compact(c, ctx, tools, sys)) sys = system(c);
                // (2026-12-12) only what the page shows changes: kept in memory, where the page reads it, not written to the file
                synchronized (ApData.LOCK) { c.put(Keys.STATUS, "Thinking…"); }
                a = ctx.llm("talking", ApTurn::badTalk, new ApLlm.Ask(sys, U.maps(c.get(AutopilotKeys.MESSAGES)), tools, 8192));
            } catch (Wait w) {
                synchronized (ApData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                return;
            } catch (IllegalStateException e) {
                if (stopping(c)) return;   // (2026-12-12) Stop ended the model call: stopped, not failed
                synchronized (ApData.LOCK) { log(c, "error", e.getMessage()); finish(c, "failed", "No model could answer: see the chat"); }
                return;
            }
            if (stopping(c)) return;
            // the check before done reads the videos' warnings (a whole studio state each) before the lock, not under it
            Map<String, String> warnings = Map.of();
            if (a.calls().isEmpty()) {
                Map<String, Object> todo;
                synchronized (ApData.LOCK) { todo = U.map(c.get(AutopilotKeys.VARIANTS_TODO)).isEmpty() && !U.truthy(c, AutopilotKeys.CHECK_NUDGED) ? new LinkedHashMap<>(U.map(c.get(AutopilotKeys.CHECK_TODO))) : Map.of(); }
                if (!todo.isEmpty()) warnings = ApFinalCheck.lookAll(todo);
            }
            synchronized (ApData.LOCK) {
                Map<String, Object> m = U.obj(Keys.ROLE, "assistant", Keys.TEXT, a.text(), AutopilotKeys.CALLS, a.calls());
                if (a.raw() != null && !a.raw().isEmpty()) { m.put(AutopilotKeys.RAW, a.raw()); m.put(AutopilotKeys.RAW_STYLE, U.str(c, AutopilotKeys.MODEL_STYLE)); m.put(AutopilotKeys.RAW_MODEL, U.str(c, AutopilotKeys.MODEL_ID)); }
                U.list(c.get(AutopilotKeys.MESSAGES)).add(m);
                if (!a.text().isBlank()) log(c, "assistant", a.text(), "model", U.str(c, Keys.MODEL));
                if (a.calls().isEmpty()) {
                    String left = ApVariantFollowUp.nudge(c);   // (2026-12-12) once per message
                    if (left == null) left = ApFinalCheck.nudge(c, warnings);   // (2026-12-12) unchecked drawings, warnings left
                    if (left != null) { c.put(Keys.NOTES, new ArrayList<Object>(List.of(left))); log(c, "note", left); save(c); continue; }
                    finish(c, "done", "Done"); return;
                }
                c.put(AutopilotKeys.PENDING, new ArrayList<Object>(a.calls()));
                save(c);
            }
        }
    }

    /** What's wrong with a Talking and planning answer, or null: then the next model is tried (2026-12-09). */
    static String badTalk(ApLlm.Answer a) {
        if (a.text().isBlank() && a.calls().isEmpty()) return "it gave an empty answer";
        for (Map<String, Object> k : a.calls()) if (U.map(k.get(AutopilotKeys.ARGS)).containsKey(AutopilotKeys._UNREADABLE)) return "its tool call " + U.str(k, Keys.NAME) + " couldn't be read";
        return null;
    }

    /** Runs the waiting tool calls in order; false when one waits for the owner (or the chat stopped). */
    /**
     * (2026-12-12) Pause stops a chat before its next step or tool, as Stopped, so
     * its Continue button shows (it used to wait as "waiting", which has no Continue, so a paused chat could never go on).
     * The tool calls not run yet stay, and run on Continue.
     */
    static void paused(Map<String, Object> c) {
        synchronized (ApData.LOCK) { log(c, "note", "Paused (Settings → Permissions → Pause). Turn Pause off, then press Continue."); finish(c, "stopped", "Paused: turn Pause off, then Continue"); }
    }

    static boolean runPending(Map<String, Object> c, ApCtx ctx, Map<String, Object> s) {
        for (;;) {
            if (stopping(c)) return false;
            if (ApChoices.load().paused()) { paused(c); return false; }
            Map<String, Object> call;
            synchronized (ApData.LOCK) {
                List<Map<String, Object>> pending = U.maps(c.get(AutopilotKeys.PENDING));
                if (pending.isEmpty()) return true;
                call = pending.get(0);
            }
            String name = U.str(call, Keys.NAME);
            Map<String, Object> args = U.map(call.get(AutopilotKeys.ARGS));
            ApTools.Tool t = ApToolOffering.tool(name);
            String mode = t == null ? "never" : ApToolOffering.mode(s, t);
            // (2026-12-09, found testing: refused twice, a model passed as_is itself) as_is is the owner's to give: it asks
            if (t != null && U.truthy(args, AutopilotKeys.AS_IS) && mode.equals("allowed")) mode = "ask";
            String sum = t == null ? name : ApToolOffering.summary(name, args);
            if (t != null && mode.equals("ask") && !U.list(c.get(Keys.ALLOW)).contains(name) && !U.truthy(call, AutopilotKeys.APPROVED) && !U.truthy(call, AutopilotKeys.DENIED)) {
                synchronized (ApData.LOCK) {
                    boolean open = false;
                    for (Map<String, Object> a : openApprovals(c)) if (U.str(a, AutopilotKeys.CALL).equals(U.str(call, Keys.ID))) open = true;
                    if (!open) {
                        Map<String, Object> a = U.obj(Keys.ID, "ap-" + U.hex(3), Keys.KIND, "tool", AutopilotKeys.TOOL, name, Keys.GROUP, t.group(), AutopilotKeys.CALL, U.str(call, Keys.ID), Keys.TEXT, sum, AutopilotKeys.ARGS, args, Keys.STATE, "open", Keys.AT, U.stamp());
                        U.list(c.get(AutopilotKeys.APPROVALS)).add(a);
                        log(c, "approval", sum, "approval", U.str(a, Keys.ID), "tool", name);
                    }
                    finish(c, "waiting", "Waiting for you");
                }
                return false;
            }
            ApTools.Out out;
            if (t == null) out = ApTools.Out.err("There is no tool " + name + ".");
            else if (mode.equals("never")) out = ApTools.Out.err("The owner doesn't allow " + name + ".");
            else if (U.truthy(call, AutopilotKeys.DENIED)) out = ApTools.Out.err("The owner said no to this." + (U.str(call, AutopilotKeys.DENY_REASON).isBlank() ? "" : " Their reason: " + U.str(call, AutopilotKeys.DENY_REASON))
                    + " Don't try another way around it; follow their reason, or ask them if needed.");
            else {
                synchronized (ApData.LOCK) { c.put(Keys.STATUS, sum + "…"); }
                ApTurnUndo.before(c, t.group(), args);   // (2026-12-17) the first change to a video in a turn keeps it as it was
                try { out = ApTools.run(ctx, name, args); }
                catch (Wait w) {
                    synchronized (ApData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                    return false;
                } catch (IllegalStateException e) { out = ApTools.Out.err(e.getMessage()); }
            }
            // a picture's variants are read before the lock (Store.LOCK is never taken inside the chat's lock)
            boolean ok = !out.error();
            Map<String, Object> variants = ApVariantFollowUp.look(name, args, ok);
            synchronized (ApData.LOCK) {
                String edit = U.truthy(call, Keys.EDITED) ? "(The owner changed your input before it ran. It ran with: " + U.cut(Json.write(args), 2000) + ")\n" : "";
                String more = ApVariantFollowUp.after(c, name, args, ok, variants);   // (2026-12-12) its side view and other variants follow
                ApFinalCheck.after(c, name, args, ok, out.made());   // (2026-12-12) what to check before it's done
                toolResult(c, call, edit + (out.error() ? "Error: " + out.text() : out.text() + more));
                log(c, "step", sum, "tool", name, "ok", !out.error(), "detail", U.cut(out.text(), 1500));
                if (out.made() != null) { Map<String, Object> m = new LinkedHashMap<>(out.made()); m.put(AutopilotKeys.TURN, ApTurnUndo.turn(c)); U.list(c.get(Keys.MADE)).add(m); }
                if (out.pageJob() != null) {
                    Map<String, Object> j = new LinkedHashMap<>(out.pageJob());
                    j.put(Keys.ID, "pj-" + U.hex(3)); j.put(Keys.STATE, "waiting"); j.put(Keys.AT, U.stamp()); j.put(AutopilotKeys.TURN, ApTurnUndo.turn(c));
                    U.list(c.get(AutopilotKeys.PAGE_JOBS)).add(j);
                    log(c, "page_job", jobWhat(U.str(j, Keys.KIND)) + " “" + U.str(j, Keys.TITLE) + "” waits for an Auto-pilot page", "job", U.str(j, Keys.ID));
                    ApPageRunner.wake();
                }
                List<Map<String, Object>> pending = U.maps(c.get(AutopilotKeys.PENDING));
                pending.remove(0);
                c.put(AutopilotKeys.PENDING, new ArrayList<Object>(pending));
                save(c);
            }
        }
    }

    /** When the chat grows past what its model holds, older messages are summarised by the Summarising job. */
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
    static final java.util.regex.Pattern ID = java.util.regex.Pattern.compile("\\b[a-z][a-z0-9]{0,11}-[0-9a-f]{6}\\b");

    static void slim(Map<String, Object> c) {
        List<Map<String, Object>> msgs = U.maps(c.get(AutopilotKeys.MESSAGES));
        List<Map<String, Object>> answers = new ArrayList<>(), calls = new ArrayList<>();
        int toolsSeen = 0, callsSeen = 0;
        long waiting = 0;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            Map<String, Object> m = msgs.get(i);
            if (U.str(m, Keys.ROLE).equals("tool") && ++toolsSeen > 3 && U.str(m, Keys.TEXT).length() > 2000 && !U.truthy(m, AutopilotKeys.SLIM)) { answers.add(m); waiting += U.str(m, Keys.TEXT).length(); }
            if (U.str(m, Keys.ROLE).equals("assistant") && !U.maps(m.get(AutopilotKeys.CALLS)).isEmpty() && ++callsSeen > 3 && !m.containsKey(AutopilotKeys.RAW) && !U.truthy(m, AutopilotKeys.SLIM)) {
                long big = 0;
                for (Map<String, Object> k : U.maps(m.get(AutopilotKeys.CALLS))) for (Object v : U.map(k.get(AutopilotKeys.ARGS)).values()) if (v instanceof String t && t.length() > 1500) big += t.length();
                if (big > 0) { calls.add(m); waiting += big; } else m.put(AutopilotKeys.SLIM, true);
            }
        }
        if (waiting < SLIM_AT && answers.size() + calls.size() < 4) return;   // the start of the request stays as it was
        for (Map<String, Object> m : answers) {
            String t = U.str(m, Keys.TEXT), rest = t.substring(1200);
            java.util.Set<String> ids = new java.util.LinkedHashSet<>();
            java.util.regex.Matcher mt = ID.matcher(rest);
            while (mt.find() && ids.size() < 40) if (!t.substring(0, 1200).contains(mt.group())) ids.add(mt.group());
            m.put(Keys.TEXT, t.substring(0, 1200) + "\n[…an older answer, shortened to save space: call the tool again if you need it in full"
                    + (ids.isEmpty() ? "" : ". Ids it also named: " + String.join(", ", ids)) + "]");
            m.put(AutopilotKeys.SLIM, true);
        }
        for (Map<String, Object> m : calls) {
            for (Map<String, Object> k : U.maps(m.get(AutopilotKeys.CALLS))) {
                Map<String, Object> args = U.map(k.get(AutopilotKeys.ARGS));
                for (Map.Entry<String, Object> e : args.entrySet()) if (e.getValue() instanceof String v && v.length() > 1500) e.setValue(v.substring(0, 200) + "…[shortened]");
            }
            m.put(AutopilotKeys.SLIM, true);
        }
    }

    /** True when it summarised (the standing instructions then carry the new summary). */
    static boolean compact(Map<String, Object> c, ApCtx ctx, List<Map<String, Object>> tools, String sys) {
        List<Map<String, Object>> msgs = U.maps(c.get(AutopilotKeys.MESSAGES));
        long budget = 24_000;
        for (ApRouter.Pick p : ApRouter.candidates("talking")) if (ApRouter.unfit(p, false, false, 0) == null) { if (U.num(p.model(), AutopilotKeys.CONTEXT) > 0) budget = (long) (U.num(p.model(), AutopilotKeys.CONTEXT) * 0.6); break; }
        if (estimate(sys, msgs, tools) < budget || msgs.size() < 10) return false;
        int cut = -1;   // keep the last ~8 messages, cutting just before an owner's message so tool calls stay with their results
        for (int i = msgs.size() - 8; i > 0; i--) if (U.str(msgs.get(i), Keys.ROLE).equals("user")) { cut = i; break; }
        if (cut <= 0) return false;
        StringBuilder old = new StringBuilder();
        for (Map<String, Object> m : msgs.subList(0, cut)) {
            old.append(U.str(m, Keys.ROLE)).append(": ").append(U.cut(U.str(m, Keys.TEXT), 3000));
            for (Map<String, Object> k : U.maps(m.get(AutopilotKeys.CALLS))) old.append(" [called ").append(U.str(k, Keys.NAME)).append(" ").append(U.cut(Json.write(k.get(AutopilotKeys.ARGS)), 300)).append("]");
            old.append("\n");
        }
        String summary;
        try {
            summary = ctx.llm("summarising", new ApLlm.Ask("Summarise this part of a chat between the owner of a video studio and its Auto-pilot. Keep every decision, id (projects, videos, drafts), name, rule the owner gave, and what is still to do. Plain bullet points.",
                    List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, (U.str(c, Keys.SUMMARY).isBlank() ? "" : "Summary so far:\n" + U.str(c, Keys.SUMMARY) + "\n\nThen:\n") + U.cut(old.toString(), 200_000))), List.of(), 2048)).text();
        } catch (IllegalStateException e) { summary = U.str(c, Keys.SUMMARY) + "\n(Older messages were left out: they couldn't be summarised.)"; }
        synchronized (ApData.LOCK) {
            c.put(Keys.SUMMARY, summary);
            c.put(AutopilotKeys.MESSAGES, new ArrayList<Object>(msgs.subList(cut, msgs.size())));
            log(c, "note", "Summarised the older part of this chat to keep it short.");
            save(c);
        }
        return true;
    }
}
