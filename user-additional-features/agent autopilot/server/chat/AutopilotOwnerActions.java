package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Auto-pilot: what the owner does to a chat: start, send, stop, continue, answer an approval. */
public final class AutopilotOwnerActions {
    private AutopilotOwnerActions() {}

    // ------------------------------------------------------------ owner's actions
    public static Map<String, Object> create(String text) { return create(text, Util.cut(text.strip().replaceAll("\\s+", " "), 60), Map.of()); }

    /** (2026-12-19) A chat with its own title and more fields (a workflow's step: its run, node, tools and brief). */
    static Map<String, Object> create(String text, String title, Map<String, Object> more) {
        synchronized (AutopilotData.LOCK) {
            String id;
            do id = "ch-" + Util.hex(3); while (Files.exists(ChatDao.file(id)));
            Map<String, Object> c = Util.obj(Keys.ID, id, Keys.TITLE, title, Keys.CREATED, Util.stamp(), Keys.STATE, "idle", Keys.STATUS, "",
                    AutopilotKeys.MESSAGES, new ArrayList<>(), Keys.LOG, new ArrayList<>(), AutopilotKeys.LOG_N, 0L, AutopilotKeys.APPROVALS, new ArrayList<>(), AutopilotKeys.PENDING, new ArrayList<>(), Keys.ALLOW, new ArrayList<>(),
                    AutopilotKeys.DRAFTS, new LinkedHashMap<>(), AutopilotKeys.SNAPSHOTS, new LinkedHashMap<>(), Keys.MADE, new ArrayList<>(), AutopilotKeys.USAGE, Util.obj(AutopilotKeys.TOKENS_IN, 0L, AutopilotKeys.TOKENS_OUT, 0L, AutopilotKeys.COST, 0.0),
                    AutopilotKeys.PAGE_JOBS, new ArrayList<>(), Keys.NOTES, new ArrayList<>());
            c.putAll(more);
            CHATS.put(id, c);
            return send(c, text);
        }
    }

    /** The owner's message (refused while it's working or a question waits). */
    public static Map<String, Object> send(Map<String, Object> c, String text) {
        if (text.isBlank()) throw new IllegalArgumentException("Write a message first.");
        if (text.length() > 20_000) throw new IllegalArgumentException("That message is too long (over 20,000 characters).");
        if (Util.str(c, Keys.STATE).equals("working") || queued(Util.str(c, Keys.ID))) throw new IllegalStateException("It's still working: wait, or press Stop first.");
        if (!openApprovals(c).isEmpty()) throw new IllegalStateException("Answer the question in the chat first (or press Stop).");
        Util.list(c.get(AutopilotKeys.MESSAGES)).add(Util.obj(Keys.ROLE, "user", Keys.TEXT, text));
        log(c, "user", text, AutopilotKeys.TURN, AutopilotTurnUndo.next(c));   // (2026-12-17) each message is a turn that can be undone whole
        c.put(AutopilotKeys.TURN_STEPS, 0L);
        c.remove(AutopilotKeys.CHECK_NUDGED);   // (2026-12-12) the check before it says done: once per message
        c.remove(AutopilotKeys.CLOSE_NUDGED);   // (2026-12-19) and the reminder to read the video again before the closing message
        c.remove(AutopilotKeys.CHECK_TODO);     // (review 2026-12-15 #10) a stopped or failed turn's lists don't carry over
        c.remove(AutopilotKeys.VARIANTS_TODO);
        c.remove(AutopilotKeys.STOPPING);       // (review 2026-12-15 #4)
        c.put(Keys.STATE, "working");
        c.put(Keys.STATUS, "Thinking…");
        save(c);
        queue(Util.str(c, Keys.ID));
        if (!Util.str(c, AutopilotKeys.WF_RUN).isBlank()) AutopilotWorkflowRunner.stepContinued(c);   // (2026-12-19) a step the owner talks to works again
        return c;
    }

    public static void stop(Map<String, Object> c) {
        // (review 2026-12-11 #5) only a running turn reads STOP and clears it: marking an idle or waiting chat made its next
        // message stop at once
        // (review 2026-12-15 #4) a turn that already finished (done or waiting) but whose worker hasn't let go yet is not
        // live: marking it "Stopping…" left that status on a finished chat, and nothing cleared it
        boolean live = isRunning(Util.str(c, Keys.ID)) && Util.str(c, Keys.STATE).equals("working");
        if (live) STOP.add(Util.str(c, Keys.ID));
        unqueue(Util.str(c, Keys.ID));
        AGAIN.remove(Util.str(c, Keys.ID));
        for (Map<String, Object> a : openApprovals(c)) a.put(Keys.STATE, "deny");
        for (Map<String, Object> p : Util.maps(c.get(AutopilotKeys.PENDING))) toolResult(c, p, "Stopped by the owner before it ran.");
        c.put(AutopilotKeys.PENDING, new ArrayList<>());
        if (!live) { log(c, "note", "Stopped."); finish(c, "stopped", "Stopped"); }
        else {
            // (2026-12-12) seen at once: the chat says it's stopping (a model call or a
            // wait ends within a second; a tool already running finishes first)
            c.put(Keys.STATUS, "Stopping…");
            c.put(AutopilotKeys.STOPPING, true);
            log(c, "note", "Stopping…");
            save(c);
        }
    }

    public static void cont(Map<String, Object> c) {
        if (Util.str(c, Keys.STATE).equals("working") || queued(Util.str(c, Keys.ID))) return;
        if (!openApprovals(c).isEmpty()) throw new IllegalStateException("Answer the question in the chat first.");
        c.put(AutopilotKeys.TURN_STEPS, 0L);
        c.remove(AutopilotKeys.CHECK_NUDGED);   // (2026-12-12) the check before it says done: once per message
        c.remove(AutopilotKeys.CLOSE_NUDGED);   // (2026-12-19)
        c.remove(AutopilotKeys.STOPPING);       // (review 2026-12-15 #4)
        c.put(Keys.STATE, "working");
        c.put(Keys.STATUS, "Continuing…");
        log(c, "note", "Continued.");
        save(c);
        queue(Util.str(c, Keys.ID));
        if (!Util.str(c, AutopilotKeys.WF_RUN).isBlank()) AutopilotWorkflowRunner.stepContinued(c);
    }

    /** The owner's answer to a card: once | chat | deny. args: the tool's input as the owner changed it (2026-12-09);
     *  reason: why not, passed to the model with a deny. */
    public static void answer(Map<String, Object> c, String approvalId, String how, Object args, String reason) {
        Map<String, Object> a = null;
        for (Map<String, Object> x : openApprovals(c)) if (Util.str(x, Keys.ID).equals(approvalId)) a = x;
        if (a == null) throw new IllegalArgumentException("That question was already answered.");
        if (!List.of("once", "chat", "deny").contains(how)) throw new IllegalArgumentException("Answer once, chat or deny.");
        Map<String, Object> edited = null;   // (checked before the card changes: a refused edit leaves it open)
        if (args != null && !how.equals("deny") && Util.str(a, Keys.KIND).equals("tool")) {
            if (!(args instanceof Map<?, ?>)) throw new IllegalArgumentException("The changed values must be an object.");
            edited = Util.map(args);
            if (Json.write(edited).length() > 200_000) throw new IllegalArgumentException("The changed values are too long.");
            if (Json.write(edited).equals(Json.write(Util.map(a.get(AutopilotKeys.ARGS))))) edited = null;   // nothing changed
        }
        a.put(Keys.STATE, how);
        a.put(AutopilotKeys.ANSWERED, Util.stamp());
        if (Util.str(a, Keys.KIND).equals("paid")) {
            if (how.equals("deny")) { log(c, "note", "You said no to paid models."); finish(c, "stopped", "Waiting: no free model could answer. Add one, or Continue later."); return; }
            if (how.equals("chat")) c.put(AutopilotKeys.PAID_CHAT, true); else c.put(AutopilotKeys.PAID_ONCE, true);
        } else {
            for (Map<String, Object> p : Util.maps(c.get(AutopilotKeys.PENDING))) if (Util.str(p, Keys.ID).equals(Util.str(a, AutopilotKeys.CALL))) {
                if (how.equals("deny")) { p.put(AutopilotKeys.DENIED, true); if (reason != null && !reason.isBlank()) p.put(AutopilotKeys.DENY_REASON, Util.cut(reason.strip(), 1000)); }
                else { p.put(AutopilotKeys.APPROVED, true); if (edited != null) { p.put(AutopilotKeys.ARGS, edited); p.put(Keys.EDITED, true); } }
            }
            if (edited != null) { a.put(AutopilotKeys.ARGS, edited); a.put(Keys.EDITED, true); a.put(Keys.TEXT, AutopilotToolOffering.summary(Util.str(a, AutopilotKeys.TOOL), edited)); }
            if (how.equals("deny") && reason != null && !reason.isBlank()) a.put(AutopilotKeys.REASON, Util.cut(reason.strip(), 1000));
            if (how.equals("chat")) { List<Object> allow = Util.list(c.get(Keys.ALLOW)); if (!allow.contains(Util.str(a, AutopilotKeys.TOOL))) allow.add(Util.str(a, AutopilotKeys.TOOL)); c.put(Keys.ALLOW, allow); }
        }
        log(c, "answer", (how.equals("deny") ? "Denied: " : how.equals("chat") ? "Allowed for this chat: " : "Allowed once: ") + Util.str(a, Keys.TEXT)
                + (Util.truthy(a, Keys.EDITED) ? " (with your changes)" : "") + (a.containsKey(AutopilotKeys.REASON) ? " — " + Util.str(a, AutopilotKeys.REASON) : ""));
        c.remove(AutopilotKeys.STOPPING);   // (review 2026-12-15 #4)
        c.put(Keys.STATE, "working");
        c.put(Keys.STATUS, "Continuing…");
        save(c);
        queue(Util.str(c, Keys.ID));
        if (!Util.str(c, AutopilotKeys.WF_RUN).isBlank()) AutopilotWorkflowRunner.stepContinued(c);
    }

    static void toolResult(Map<String, Object> c, Map<String, Object> call, String text) {
        Util.list(c.get(AutopilotKeys.MESSAGES)).add(Util.obj(Keys.ROLE, "tool", AutopilotKeys.CALL_ID, Util.str(call, Keys.ID), Keys.NAME, Util.str(call, Keys.NAME), Keys.TEXT, text));
    }
}
