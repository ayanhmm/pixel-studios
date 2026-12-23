package pixelstudios.addons.autopilot.chat;

import pixelstudios.util.Log;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.ChatDao;
import static pixelstudios.addons.autopilot.chat.AutopilotTurn.*;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Auto-pilot's chats (2026-12-08, owner). The loop runs on the studio's server, not in the page, so it keeps going when
 * the tab closes and keys never reach the browser: the owner's message → the Talking and planning model (with the
 * tools not set to never) → each tool it asks for (allowed: run; ask: a card in the chat waits for Allow once / Allow
 * for this chat / Deny; never: refused) → again, until it answers without tools. One chat works at a time (a queue).
 *
 * <p>A chat file (chats/&lt;id&gt;.json) holds: title, state (idle | working | waiting | done | stopped | failed), status,
 * messages (for the model, neutral form, see AutopilotLlm), summary (of older messages, written by the Summarising job), log
 * (what the page shows, numbered), approvals, pending (tool calls not run yet), allow (tools allowed for this chat),
 * paid_chat / paid_once, drafts (video documents written in this chat), snapshots (videos before an import, for
 * Revert), made (what it created or changed), usage, page_jobs (builds an open Auto-pilot page does), notes (for the
 * model at its next turn).
 */
public final class AutopilotChat {
    private AutopilotChat() {}

    static final Map<String, Map<String, Object>> CHATS = new LinkedHashMap<>();   // loaded chats (under AutopilotData.LOCK)
    static final LinkedBlockingQueue<String> QUEUE = new LinkedBlockingQueue<>();
    static final Set<String> STOP = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Chats queued while their own turn was still running: queued again when it ends (under AutopilotData.LOCK). */
    static final Set<String> AGAIN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static volatile String running = "";
    /** The chat being answered now by the chats' own worker, or "" (a workflow's steps run on their own workers). */
    public static String running() { return running; }
    private static Thread worker;
    /**
     * (2026-12-19) A workflow's steps are chats too, answered by their own small pool of workers (Settings: steps at once, 2 by
     * default, 1–4), so two steps of a workflow really run side by side and the owner's own chats never wait behind them.
     */
    static final LinkedBlockingQueue<String> STEP_QUEUE = new LinkedBlockingQueue<>();
    /** Every chat a worker is answering now (the chats' worker and the steps' workers). */
    static final Set<String> BUSY = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static final int MOST_STEP_WORKERS = 4;
    private static final Object STEP_SLOTS = new Object();
    private static int stepsBusy;

    /** Whether a worker is answering this chat now. */
    public static boolean isRunning(String id) { return BUSY.contains(id); }

    /** Whether this chat waits in a queue. */
    static boolean queued(String id) { return QUEUE.contains(id) || STEP_QUEUE.contains(id); }

    static void unqueue(String id) { QUEUE.remove(id); STEP_QUEUE.remove(id); }

    /** How many steps may run at once (Settings → Workflows): 1–4, 2 when not set. */
    static int stepsAtOnce() {
        long n = (long) Util.num(AutopilotData.settings(), AutopilotKeys.STEPS_AT_ONCE);
        return n < 1 ? 2 : (int) Math.min(MOST_STEP_WORKERS, n);
    }

    public static synchronized void start() {
        if (worker != null) return;
        worker = new Thread(() -> {
            for (;;) {
                String id;
                try { id = QUEUE.take(); } catch (InterruptedException e) { return; }
                running = id;
                work(id);
                running = "";
            }
        }, "autopilot");
        worker.setDaemon(true);
        worker.start();
        for (int i = 0; i < MOST_STEP_WORKERS; i++) {
            Thread t = new Thread(() -> {
                for (;;) {
                    String id;
                    // (review 2026-12-19) the slot first, then the chat: a chat taken while waiting for a slot was neither
                    // queued nor busy, so Continue could queue it again and two workers ran it
                    try { synchronized (STEP_SLOTS) { while (stepsBusy >= stepsAtOnce()) STEP_SLOTS.wait(1000); stepsBusy++; } }
                    catch (InterruptedException e) { return; }
                    try { id = STEP_QUEUE.take(); }
                    catch (InterruptedException e) { synchronized (STEP_SLOTS) { stepsBusy--; STEP_SLOTS.notifyAll(); } return; }
                    try { work(id); }
                    finally { synchronized (STEP_SLOTS) { stepsBusy--; STEP_SLOTS.notifyAll(); } }
                }
            }, "autopilot-step-" + (i + 1));
            t.setDaemon(true);
            t.start();
        }
        synchronized (AutopilotData.LOCK) {   // chats that were working when the studio stopped
            for (Map<String, Object> c : list("", true)) if (List.of("working").contains(Util.str(c, Keys.STATE))) { Map<String, Object> full = chat(Util.str(c, Keys.ID)); if (full != null) finish(full, "stopped", "The studio restarted: press Continue"); }
        }
    }

    /** One chat's turn on the worker that took it. */
    private static void work(String id) {
        BUSY.add(id);
        final String cid = id;
        pixelstudios.addons.autopilot.api.StopSignal.set(() -> STOP.contains(cid));   // (2026-12-12) a model call or a wait ends as soon as Stop is pressed
        try { turn(id); }
        catch (RuntimeException e) {
            synchronized (AutopilotData.LOCK) { Map<String, Object> c = chat(id); if (c != null) { log(c, "error", "Auto-pilot stopped on an error: " + e); finish(c, "failed", "Stopped on an error"); } }
            Log.warn("Auto-pilot: chat " + id + " stopped on an error", e);
        } finally {
            // (review 2026-12-11 #4) cleared under the lock the owner's actions hold, and a chat they queued while this
            // turn was ending (an approval answered between finish(…, "waiting") and here) goes back in line
            pixelstudios.addons.autopilot.api.StopSignal.clear();
            synchronized (AutopilotData.LOCK) { BUSY.remove(id); STOP.remove(id); if (AGAIN.remove(id)) queue(id); }
        }
    }

    static void queue(String id) {
        if (BUSY.contains(id)) { AGAIN.add(id); return; }   // (review 2026-12-11 #4) not dropped: taken again once this turn ends
        Map<String, Object> c = CHATS.get(id);
        LinkedBlockingQueue<String> q = c != null && !Util.str(c, AutopilotKeys.WF_RUN).isBlank() ? STEP_QUEUE : QUEUE;
        if (!q.contains(id)) q.add(id);
    }

    // ------------------------------------------------------------ files
    public static Map<String, Object> chat(String id) {
        if (!id.matches("ch-" + Util.ID_TAIL)) return null;
        Map<String, Object> c = CHATS.get(id);
        if (c != null) return c;
        Map<String, Object> d = ChatDao.read(id + ".json");
        if (d.isEmpty()) return null;
        CHATS.put(id, d);
        return d;
    }

    public static void save(Map<String, Object> c) {
        c.put(Keys.UPDATED, Util.stamp());
        ChatDao.write(Util.str(c, Keys.ID), c);
    }

    /** A chat's row for the list as last read from its file, with the file's time then: {Long, Map}. */
    private static final Map<String, Object[]> LIGHT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Every chat, newest first, light (no messages). */
    public static List<Map<String, Object>> list() { return list("", false); }

    /** The owner's own chats holding every word of q (a workflow's step chats are listed with their run, not here). */
    public static List<Map<String, Object>> list(String q) { return list(q, false); }

    /** (2026-12-09) Only the chats whose title or anything said or done in them holds every word of q (any case); steps: a workflow's step chats too. */
    static List<Map<String, Object>> list(String q, boolean steps) {
        List<String> words = new ArrayList<>();
        for (String w : q.toLowerCase(java.util.Locale.ROOT).split("\\s+")) if (!w.isBlank()) words.add(w);
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            for (String f : ChatDao.fileNames()) {
                String id = Util.stem(f);
                // (2026-12-12) a chat not open in memory is read from its file only when the
                // file changed: the list (every 15 s, under the lock a working chat needs) used to read and parse every chat
                long changed = 0;
                if (!CHATS.containsKey(id) && words.isEmpty()) {
                    try { changed = java.nio.file.Files.getLastModifiedTime(ChatDao.file(id)).toMillis() * 31 + java.nio.file.Files.size(ChatDao.file(id)); } catch (IOException e) { changed = 0; }
                    Object[] seen = LIGHT.get(id);
                    if (seen != null && changed != 0 && (long) seen[0] == changed) { if (steps || Util.str(Util.map(seen[1]), AutopilotKeys.WF_RUN).isBlank()) out.add(new LinkedHashMap<>(Util.map(seen[1]))); continue; }
                }
                Map<String, Object> c = CHATS.containsKey(id) ? CHATS.get(id) : ChatDao.read(f);
                if (!steps && !Util.str(c, AutopilotKeys.WF_RUN).isBlank() && !words.isEmpty()) continue;
                String hit = "";
                if (!words.isEmpty()) {
                    StringBuilder all = new StringBuilder(Util.str(c, Keys.TITLE)).append('\n');
                    for (Map<String, Object> l : Util.maps(c.get(Keys.LOG))) all.append(Util.str(l, Keys.TEXT)).append(' ').append(Util.str(l, Keys.DETAIL)).append('\n');
                    String low = all.toString().toLowerCase(java.util.Locale.ROOT);
                    if (!words.stream().allMatch(low::contains)) continue;
                    int at = low.indexOf(words.get(0));   // a bit of what matched, for the list
                    hit = all.substring(Math.max(0, at - 30), Math.min(all.length(), at + 70)).replaceAll("\\s+", " ").strip();
                }
                Map<String, Object> row = Util.obj(Keys.ID, id, Keys.TITLE, Util.str(c, Keys.TITLE), Keys.STATE, Util.str(c, Keys.STATE), Keys.STATUS, Util.str(c, Keys.STATUS), Keys.UPDATED, Util.str(c, Keys.UPDATED), Keys.PINNED, Util.truthy(c, Keys.PINNED), Keys.HIT, hit,
                        Keys.WAITING, !openApprovals(c).isEmpty(), Keys.JOBS, Util.maps(c.get(AutopilotKeys.PAGE_JOBS)).stream().filter(j -> !List.of("done", "failed").contains(Util.str(j, Keys.STATE))).count());
                if (!Util.str(c, AutopilotKeys.WF_RUN).isBlank()) row.put(AutopilotKeys.WF_RUN, Util.str(c, AutopilotKeys.WF_RUN));   // (2026-12-19) a workflow's step
                if (changed != 0) LIGHT.put(id, new Object[] { changed, new LinkedHashMap<>(row) });
                if (steps || !row.containsKey(AutopilotKeys.WF_RUN)) out.add(row);
            }
        } catch (IOException e) { Log.warn("Auto-pilot chats: " + e.getMessage()); }
        out.sort((a, b) -> Util.str(b, Keys.UPDATED).compareTo(Util.str(a, Keys.UPDATED)));
        return out;
    }

    /** What the page sees of a chat: everything but the model's messages, drafts and snapshots; log items after since. */
    public static Map<String, Object> out(Map<String, Object> c, long since) {
        Map<String, Object> o = new LinkedHashMap<>();
        for (String k : List.of("id", "title", "state", "status", "created", "updated", "model", "usage", "made", "pinned", "approvals", "page_jobs", "allow", "paid_chat", "stopping", "wf_run", "wf_node", "wf_output")) if (c.containsKey(k)) o.put(k, c.get(k));
        List<Object> log = new ArrayList<>();
        for (Map<String, Object> l : Util.maps(c.get(Keys.LOG))) if (Util.num(l, AutopilotKeys.N) > since) log.add(l);
        o.put(Keys.LOG, log);
        o.put(AutopilotKeys.LOG_N, (long) Util.num(c, AutopilotKeys.LOG_N));
        o.put(AutopilotKeys.DRAFTS, new ArrayList<>(Util.map(c.get(AutopilotKeys.DRAFTS)).keySet()));
        o.put(AutopilotKeys.RUNNING, isRunning(Util.str(c, Keys.ID)));
        o.put(Keys.QUEUED, queued(Util.str(c, Keys.ID)));
        o.put(AutopilotKeys.UNDOABLE, AutopilotTurnUndo.undoable(c));   // (2026-12-17) messages whose changes can be undone
        return o;
    }

    static Map<String, Object> log(Map<String, Object> c, String kind, String text, Object... more) {
        long n = (long) Util.num(c, AutopilotKeys.LOG_N) + 1;
        c.put(AutopilotKeys.LOG_N, n);
        Map<String, Object> l = Util.obj(AutopilotKeys.N, n, Keys.AT, Util.stamp(), Keys.KIND, kind, Keys.TEXT, text);
        for (int i = 0; i + 1 < more.length; i += 2) if (more[i + 1] != null) l.put((String) more[i], more[i + 1]);
        List<Object> all = Util.list(c.get(Keys.LOG));
        all.add(l);
        c.put(Keys.LOG, all);
        return l;
    }

    static void finish(Map<String, Object> c, String state, String status) {
        c.remove(AutopilotKeys.STOPPING);
        c.put(Keys.STATE, state);
        c.put(Keys.STATUS, status);
        save(c);
        if (!Util.str(c, AutopilotKeys.WF_RUN).isBlank()) AutopilotWorkflowRunner.stepEnded(c);   // (2026-12-19) a workflow's step: its run goes on
    }

    static List<Map<String, Object>> openApprovals(Map<String, Object> c) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : Util.maps(c.get(AutopilotKeys.APPROVALS))) if (Util.str(a, Keys.STATE).equals("open")) out.add(a);
        return out;
    }

    /** Thrown when a model call needs the owner's yes to use a paid model (or a cap was reached): the tool call waits. */
    static final class Wait extends pixelstudios.addons.autopilot.api.ChatPause {
        private static final long serialVersionUID = 1L;
        Wait(String m) { super(m); }
    }
}
