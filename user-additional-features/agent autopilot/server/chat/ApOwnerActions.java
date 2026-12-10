package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.ApData;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.nio.file.Files;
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
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;

/** Auto-pilot: what the owner does to a chat: start, send, stop, continue, answer an approval. */
public final class ApOwnerActions {
    private ApOwnerActions() {}

    // ------------------------------------------------------------ owner's actions
    public static Map<String, Object> create(String text) {
        synchronized (ApData.LOCK) {
            String id;
            do id = "ch-" + U.hex(3); while (Files.exists(file(id)));
            Map<String, Object> c = U.obj("id", id, "title", U.cut(text.strip().replaceAll("\\s+", " "), 60), "created", U.stamp(), "state", "idle", "status", "",
                    "messages", new ArrayList<>(), "log", new ArrayList<>(), "log_n", 0L, "approvals", new ArrayList<>(), "pending", new ArrayList<>(), "allow", new ArrayList<>(),
                    "drafts", new LinkedHashMap<>(), "snapshots", new LinkedHashMap<>(), "made", new ArrayList<>(), "usage", U.obj("tokens_in", 0L, "tokens_out", 0L, "cost", 0.0),
                    "page_jobs", new ArrayList<>(), "notes", new ArrayList<>());
            CHATS.put(id, c);
            return send(c, text);
        }
    }

    /** The owner's message (refused while it's working or a question waits). */
    public static Map<String, Object> send(Map<String, Object> c, String text) {
        if (text.isBlank()) throw new IllegalArgumentException("Write a message first.");
        if (text.length() > 20_000) throw new IllegalArgumentException("That message is too long (over 20,000 characters).");
        if (U.str(c, "state").equals("working") || QUEUE.contains(U.str(c, "id"))) throw new IllegalStateException("It's still working: wait, or press Stop first.");
        if (!openApprovals(c).isEmpty()) throw new IllegalStateException("Answer the question in the chat first (or press Stop).");
        U.list(c.get("messages")).add(U.obj("role", "user", "text", text));
        log(c, "user", text);
        c.put("turn_steps", 0L);
        c.put("state", "working");
        c.put("status", "Thinking…");
        save(c);
        queue(U.str(c, "id"));
        return c;
    }

    public static void stop(Map<String, Object> c) {
        STOP.add(U.str(c, "id"));
        QUEUE.remove(U.str(c, "id"));
        for (Map<String, Object> a : openApprovals(c)) a.put("state", "deny");
        for (Map<String, Object> p : U.maps(c.get("pending"))) toolResult(c, p, "Stopped by the owner before it ran.");
        c.put("pending", new ArrayList<>());
        if (!running.equals(U.str(c, "id"))) { log(c, "note", "Stopped."); finish(c, "stopped", "Stopped"); }
        else save(c);
    }

    public static void cont(Map<String, Object> c) {
        if (U.str(c, "state").equals("working") || QUEUE.contains(U.str(c, "id"))) return;
        if (!openApprovals(c).isEmpty()) throw new IllegalStateException("Answer the question in the chat first.");
        c.put("turn_steps", 0L);
        c.put("state", "working");
        c.put("status", "Continuing…");
        log(c, "note", "Continued.");
        save(c);
        queue(U.str(c, "id"));
    }

    /** The owner's answer to a card: once | chat | deny. args: the tool's input as the owner changed it (2026-12-09);
     *  reason: why not, passed to the model with a deny. */
    public static void answer(Map<String, Object> c, String approvalId, String how, Object args, String reason) {
        Map<String, Object> a = null;
        for (Map<String, Object> x : openApprovals(c)) if (U.str(x, "id").equals(approvalId)) a = x;
        if (a == null) throw new IllegalArgumentException("That question was already answered.");
        if (!List.of("once", "chat", "deny").contains(how)) throw new IllegalArgumentException("Answer once, chat or deny.");
        Map<String, Object> edited = null;   // (checked before the card changes: a refused edit leaves it open)
        if (args != null && !how.equals("deny") && U.str(a, "kind").equals("tool")) {
            if (!(args instanceof Map<?, ?>)) throw new IllegalArgumentException("The changed values must be an object.");
            edited = U.map(args);
            if (Json.write(edited).length() > 200_000) throw new IllegalArgumentException("The changed values are too long.");
            if (Json.write(edited).equals(Json.write(U.map(a.get("args"))))) edited = null;   // nothing changed
        }
        a.put("state", how);
        a.put("answered", U.stamp());
        if (U.str(a, "kind").equals("paid")) {
            if (how.equals("deny")) { log(c, "note", "You said no to paid models."); finish(c, "stopped", "Waiting: no free model could answer. Add one, or Continue later."); return; }
            if (how.equals("chat")) c.put("paid_chat", true); else c.put("paid_once", true);
        } else {
            for (Map<String, Object> p : U.maps(c.get("pending"))) if (U.str(p, "id").equals(U.str(a, "call"))) {
                if (how.equals("deny")) { p.put("denied", true); if (reason != null && !reason.isBlank()) p.put("deny_reason", U.cut(reason.strip(), 1000)); }
                else { p.put("approved", true); if (edited != null) { p.put("args", edited); p.put("edited", true); } }
            }
            if (edited != null) { a.put("args", edited); a.put("edited", true); a.put("text", ApToolOffering.summary(U.str(a, "tool"), edited)); }
            if (how.equals("deny") && reason != null && !reason.isBlank()) a.put("reason", U.cut(reason.strip(), 1000));
            if (how.equals("chat")) { List<Object> allow = U.list(c.get("allow")); if (!allow.contains(U.str(a, "tool"))) allow.add(U.str(a, "tool")); c.put("allow", allow); }
        }
        log(c, "answer", (how.equals("deny") ? "Denied: " : how.equals("chat") ? "Allowed for this chat: " : "Allowed once: ") + U.str(a, "text")
                + (U.truthy(a, "edited") ? " (with your changes)" : "") + (a.containsKey("reason") ? " — " + U.str(a, "reason") : ""));
        c.put("state", "working");
        c.put("status", "Continuing…");
        save(c);
        queue(U.str(c, "id"));
    }

    static void toolResult(Map<String, Object> c, Map<String, Object> call, String text) {
        U.list(c.get("messages")).add(U.obj("role", "tool", "call_id", U.str(call, "id"), "name", U.str(call, "name"), "text", text));
    }
}
