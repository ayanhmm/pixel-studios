package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.ApData;
import pixelstudios.addons.autopilot.ApLlm;
import pixelstudios.addons.autopilot.ApPageRunner;
import pixelstudios.addons.autopilot.ApRouter;
import pixelstudios.addons.autopilot.ApTools;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;

/** Auto-pilot: one turn of a chat: ask the model, run the tools it calls, keep the conversation small. */
public final class ApTurn {
    private ApTurn() {}

    /** One turn: model, tools, model… until it answers, waits for the owner, or stops. */
    public static void turn(String id) {
        Map<String, Object> c;
        synchronized (ApData.LOCK) { c = chat(id); if (c == null) return; c.put("state", "working"); save(c); }
        Ctx ctx = new Ctx(c);
        for (;;) {
            if (stopping(c)) return;
            Map<String, Object> s = ApData.settings();
            if (U.truthy(s, "paused")) { synchronized (ApData.LOCK) { finish(c, "waiting", "Paused: turn Pause off, then Continue"); } return; }
            if (!U.maps(c.get("pending")).isEmpty()) { if (!runPending(c, ctx, s)) return; continue; }
            synchronized (ApData.LOCK) {
                for (Object n : U.list(c.get("notes"))) U.list(c.get("messages")).add(U.obj("role", "user", "text", "(A note from the studio, not the owner) " + n));
                c.put("notes", new ArrayList<>());
            }
            if (U.num(c, "turn_steps") >= U.num(s, "max_steps")) { synchronized (ApData.LOCK) { log(c, "note", "Reached the limit of " + (long) U.num(s, "max_steps") + " steps for one message."); finish(c, "stopped", "Step limit reached: press Continue to go on"); } return; }
            c.put("turn_steps", (long) U.num(c, "turn_steps") + 1);
            List<Map<String, Object>> tools = ApToolOffering.offered(s, U.list(c.get("tool_groups")));
            ApLlm.Answer a;
            try {
                synchronized (ApData.LOCK) { slim(c); }
                compact(c, ctx, tools);
                synchronized (ApData.LOCK) { c.put("status", "Thinking…"); save(c); }
                a = ctx.llm("talking", ApTurn::badTalk, new ApLlm.Ask(system(c), U.maps(c.get("messages")), tools, 8192));
            } catch (Wait w) {
                synchronized (ApData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                return;
            } catch (IllegalStateException e) {
                synchronized (ApData.LOCK) { log(c, "error", e.getMessage()); finish(c, "failed", "No model could answer: see the chat"); }
                return;
            }
            if (stopping(c)) return;
            synchronized (ApData.LOCK) {
                Map<String, Object> m = U.obj("role", "assistant", "text", a.text(), "calls", a.calls());
                if (a.raw() != null && !a.raw().isEmpty()) { m.put("raw", a.raw()); m.put("raw_style", U.str(c, "model_style")); m.put("raw_model", U.str(c, "model_id")); }
                U.list(c.get("messages")).add(m);
                if (!a.text().isBlank()) log(c, "assistant", a.text(), "model", U.str(c, "model"));
                if (a.calls().isEmpty()) { finish(c, "done", "Done"); return; }
                c.put("pending", new ArrayList<Object>(a.calls()));
                save(c);
            }
        }
    }

    /** What's wrong with a Talking and planning answer, or null: then the next model is tried (2026-12-09). */
    static String badTalk(ApLlm.Answer a) {
        if (a.text().isBlank() && a.calls().isEmpty()) return "it gave an empty answer";
        for (Map<String, Object> k : a.calls()) if (U.map(k.get("args")).containsKey("_unreadable")) return "its tool call " + U.str(k, "name") + " couldn't be read";
        return null;
    }

    /** Runs the waiting tool calls in order; false when one waits for the owner (or the chat stopped). */
    static boolean runPending(Map<String, Object> c, Ctx ctx, Map<String, Object> s) {
        for (;;) {
            if (stopping(c)) return false;
            Map<String, Object> call;
            synchronized (ApData.LOCK) {
                List<Map<String, Object>> pending = U.maps(c.get("pending"));
                if (pending.isEmpty()) return true;
                call = pending.get(0);
            }
            String name = U.str(call, "name");
            Map<String, Object> args = U.map(call.get("args"));
            ApTools.Tool t = ApToolOffering.tool(name);
            String mode = t == null ? "never" : ApToolOffering.mode(s, t);
            // (2026-12-09, found testing: refused twice, a model passed as_is itself) as_is is the owner's to give: it asks
            if (t != null && U.truthy(args, "as_is") && mode.equals("allowed")) mode = "ask";
            String sum = t == null ? name : ApToolOffering.summary(name, args);
            if (t != null && mode.equals("ask") && !U.list(c.get("allow")).contains(name) && !U.truthy(call, "approved") && !U.truthy(call, "denied")) {
                synchronized (ApData.LOCK) {
                    boolean open = false;
                    for (Map<String, Object> a : openApprovals(c)) if (U.str(a, "call").equals(U.str(call, "id"))) open = true;
                    if (!open) {
                        Map<String, Object> a = U.obj("id", "ap-" + U.hex(3), "kind", "tool", "tool", name, "group", t.group(), "call", U.str(call, "id"), "text", sum, "args", args, "state", "open", "at", U.stamp());
                        U.list(c.get("approvals")).add(a);
                        log(c, "approval", sum, "approval", U.str(a, "id"), "tool", name);
                    }
                    finish(c, "waiting", "Waiting for you");
                }
                return false;
            }
            ApTools.Out out;
            if (t == null) out = ApTools.Out.err("There is no tool " + name + ".");
            else if (mode.equals("never")) out = ApTools.Out.err("The owner doesn't allow " + name + ".");
            else if (U.truthy(call, "denied")) out = ApTools.Out.err("The owner said no to this." + (U.str(call, "deny_reason").isBlank() ? "" : " Their reason: " + U.str(call, "deny_reason"))
                    + " Don't try another way around it; follow their reason, or ask them if needed.");
            else {
                synchronized (ApData.LOCK) { c.put("status", sum + "…"); save(c); }
                try { out = ApTools.run(ctx, name, args); }
                catch (Wait w) {
                    synchronized (ApData.LOCK) { if (!w.getMessage().startsWith("needs a yes")) log(c, "note", w.getMessage()); finish(c, openApprovals(c).isEmpty() ? "stopped" : "waiting", openApprovals(c).isEmpty() ? w.getMessage() : "Waiting for you"); }
                    return false;
                } catch (IllegalStateException e) { out = ApTools.Out.err(e.getMessage()); }
            }
            synchronized (ApData.LOCK) {
                String edit = U.truthy(call, "edited") ? "(The owner changed your input before it ran. It ran with: " + U.cut(Json.write(args), 2000) + ")\n" : "";
                toolResult(c, call, edit + (out.error() ? "Error: " + out.text() : out.text()));
                log(c, "step", sum, "tool", name, "ok", !out.error(), "detail", U.cut(out.text(), 1500));
                if (out.made() != null) { U.list(c.get("made")).add(new LinkedHashMap<>(out.made())); }
                if (out.pageJob() != null) {
                    Map<String, Object> j = new LinkedHashMap<>(out.pageJob());
                    j.put("id", "pj-" + U.hex(3)); j.put("state", "waiting"); j.put("at", U.stamp());
                    U.list(c.get("page_jobs")).add(j);
                    log(c, "page_job", jobWhat(U.str(j, "kind")) + " “" + U.str(j, "title") + "” waits for an Auto-pilot page", "job", U.str(j, "id"));
                    ApPageRunner.wake();
                }
                List<Map<String, Object>> pending = U.maps(c.get("pending"));
                pending.remove(0);
                c.put("pending", new ArrayList<Object>(pending));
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
     */
    static void slim(Map<String, Object> c) {
        List<Map<String, Object>> msgs = U.maps(c.get("messages"));
        int toolsSeen = 0, callsSeen = 0;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            Map<String, Object> m = msgs.get(i);
            if (U.str(m, "role").equals("tool") && ++toolsSeen > 3 && U.str(m, "text").length() > 2000 && !U.truthy(m, "slim")) {
                m.put("text", U.str(m, "text").substring(0, 1200) + "\n[…an older answer, shortened to save space: call the tool again if you need it in full]");
                m.put("slim", true);
            }
            if (U.str(m, "role").equals("assistant") && !U.maps(m.get("calls")).isEmpty() && ++callsSeen > 3 && !m.containsKey("raw") && !U.truthy(m, "slim")) {
                for (Map<String, Object> k : U.maps(m.get("calls"))) {
                    Map<String, Object> args = U.map(k.get("args"));
                    for (Map.Entry<String, Object> e : args.entrySet()) if (e.getValue() instanceof String v && v.length() > 1500) e.setValue(v.substring(0, 200) + "…[shortened]");
                }
                m.put("slim", true);
            }
        }
    }

    static void compact(Map<String, Object> c, Ctx ctx, List<Map<String, Object>> tools) {
        List<Map<String, Object>> msgs = U.maps(c.get("messages"));
        long budget = 24_000;
        for (ApRouter.Pick p : ApRouter.candidates("talking")) if (ApRouter.unfit(p, false, false, 0) == null) { if (U.num(p.model(), "context") > 0) budget = (long) (U.num(p.model(), "context") * 0.6); break; }
        if (estimate(system(c), msgs, tools) < budget || msgs.size() < 10) return;
        int cut = -1;   // keep the last ~8 messages, cutting just before an owner's message so tool calls stay with their results
        for (int i = msgs.size() - 8; i > 0; i--) if (U.str(msgs.get(i), "role").equals("user")) { cut = i; break; }
        if (cut <= 0) return;
        StringBuilder old = new StringBuilder();
        for (Map<String, Object> m : msgs.subList(0, cut)) {
            old.append(U.str(m, "role")).append(": ").append(U.cut(U.str(m, "text"), 3000));
            for (Map<String, Object> k : U.maps(m.get("calls"))) old.append(" [called ").append(U.str(k, "name")).append(" ").append(U.cut(Json.write(k.get("args")), 300)).append("]");
            old.append("\n");
        }
        String summary;
        try {
            summary = ctx.llm("summarising", new ApLlm.Ask("Summarise this part of a chat between the owner of a video studio and its Auto-pilot. Keep every decision, id (projects, videos, drafts), name, rule the owner gave, and what is still to do. Plain bullet points.",
                    List.of(U.obj("role", "user", "text", (U.str(c, "summary").isBlank() ? "" : "Summary so far:\n" + U.str(c, "summary") + "\n\nThen:\n") + U.cut(old.toString(), 200_000))), List.of(), 2048)).text();
        } catch (IllegalStateException e) { summary = U.str(c, "summary") + "\n(Older messages were left out: they couldn't be summarised.)"; }
        synchronized (ApData.LOCK) {
            c.put("summary", summary);
            c.put("messages", new ArrayList<Object>(msgs.subList(cut, msgs.size())));
            log(c, "note", "Summarised the older part of this chat to keep it short.");
            save(c);
        }
    }
}
