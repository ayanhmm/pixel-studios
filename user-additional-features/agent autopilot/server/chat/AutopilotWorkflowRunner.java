package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.WorkflowDao;
import pixelstudios.addons.autopilot.validation.WorkflowGraph;
import pixelstudios.addons.autopilot.validation.WorkflowOutputs;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs a workflow (2026-12-19): starts each node once everything before it has finished or was skipped, several at once when
 * a node leads to several, a condition picks its yes or no path, a send-back starts an earlier step again (up to its limit),
 * and a step that ends without valid output stops the run at that gate. Every method runs under AutopilotData.LOCK.
 */
public final class AutopilotWorkflowRunner {
    private AutopilotWorkflowRunner() {}

    /** A send-back link's at_limit: after its last time the run goes on along the condition's other way instead of stopping at a gate. */
    public static final String GO_ON = "go on";
    static final List<String> OVER = List.of("done", "skipped");

    /** A new run of a workflow (checked by the caller: no must-fix alerts, inputs as the workflow asks). */
    public static Map<String, Object> start(Map<String, Object> wf, Map<String, Object> inputs) {
        Map<String, Object> run = Util.obj(Keys.ID, WorkflowDao.newId("run"), AutopilotKeys.WORKFLOW, Util.str(wf, Keys.ID), Keys.NAME, Util.str(wf, Keys.NAME),
                AutopilotKeys.SNAPSHOT, Util.map(Json.parse(Json.write(wf))), Keys.STATE, "running", Keys.STATUS, "Starting", AutopilotKeys.INPUTS, inputs,
                AutopilotKeys.BACK, new LinkedHashMap<>(), AutopilotKeys.GATE, "", Keys.LOG, new ArrayList<>(), AutopilotKeys.STARTED, Util.stamp(), AutopilotKeys.ENDED, "");
        Map<String, Object> states = new LinkedHashMap<>();
        WorkflowGraph g = new WorkflowGraph(wf);
        for (String id : g.nodes.keySet()) states.put(id, Util.obj(Keys.STATE, "pending", AutopilotKeys.TRIES, 0L));
        String start = g.starts().get(0);
        states.put(start, Util.obj(Keys.STATE, "done", Keys.OUTPUT, inputs, AutopilotKeys.TRIES, 1L, AutopilotKeys.STARTED, Util.stamp(), AutopilotKeys.ENDED, Util.stamp()));
        run.put(AutopilotKeys.NODES, states);
        note(run, start, "Started");
        advance(run);
        return run;
    }

    private static void note(Map<String, Object> run, String node, String text) {
        List<Object> log = Util.list(run.get(Keys.LOG));
        log.add(Util.obj(Keys.AT, Util.stamp(), AutopilotKeys.NODE, node, Keys.TEXT, text));
        while (log.size() > 300) log.remove(0);
        run.put(Keys.LOG, log);
    }

    private static Map<String, Object> state(Map<String, Object> run, String node) { return Util.map(Util.map(run.get(AutopilotKeys.NODES)).get(node)); }

    private static void set(Map<String, Object> run, String node, String state) {
        Map<String, Object> s = state(run, node);
        s.put(Keys.STATE, state);
        Util.map(run.get(AutopilotKeys.NODES)).put(node, s);
    }

    /** Whether a link carries the run on: its source finished (not skipped), and a condition took this link's side. */
    private static boolean live(Map<String, Object> run, Map<String, Object> link) {
        Map<String, Object> s = state(run, Util.str(link, Keys.FROM));
        if (!Util.str(s, Keys.STATE).equals("done")) return false;
        String when = Util.str(link, Keys.WHEN);
        return when.isEmpty() || when.equals(Util.str(s, AutopilotKeys.WHEN_TAKEN));
    }

    /** Starts every node that can start now, until nothing changes; then says how the run stands. Saves the run. */
    static void advance(Map<String, Object> run) {
        WorkflowGraph g = new WorkflowGraph(Util.map(run.get(AutopilotKeys.SNAPSHOT)));
        boolean changed = true;
        while (changed && Util.str(run, Keys.STATE).equals("running")) {
            changed = false;
            for (String id : g.nodes.keySet()) {
                if (!Util.str(state(run, id), Keys.STATE).equals("pending") || g.kind(id).equals("start")) continue;
                List<Map<String, Object>> in = g.in(id);
                if (in.isEmpty()) continue;   // nothing leads here (an alert): never runs
                boolean ready = in.stream().allMatch(l -> OVER.contains(Util.str(state(run, Util.str(l, Keys.FROM)), Keys.STATE)));
                if (!ready) continue;
                changed = true;
                if (in.stream().noneMatch(l -> live(run, l))) { set(run, id, "skipped"); note(run, id, "Skipped (its path wasn't taken)"); continue; }
                if (g.kind(id).equals("condition")) { decide(run, g, id); if (!Util.str(run, Keys.STATE).equals("running")) break; continue; }
                startStep(run, g, id);
            }
        }
        settle(run, g);
        WorkflowDao.writeRun(run);
    }

    private static void decide(Map<String, Object> run, WorkflowGraph g, String id) {
        Map<String, Object> n = g.nodes.get(id);
        Map<String, Object> src = Util.map(state(run, Util.str(n, Keys.FROM)).get(Keys.OUTPUT));
        boolean yes = WorkflowOutputs.decide(src, Util.str(n, AutopilotKeys.FIELD), Util.str(n, AutopilotKeys.OP), Util.str(n, Keys.VALUE));
        String side = yes ? "yes" : "no";
        Map<String, Object> s = state(run, id);
        s.put(Keys.STATE, "done");
        s.put(AutopilotKeys.WHEN_TAKEN, side);
        s.put(Keys.OUTPUT, Util.obj(AutopilotKeys.RESULT, yes));
        s.put(AutopilotKeys.TRIES, (long) Util.num(s, AutopilotKeys.TRIES) + 1);
        s.put(AutopilotKeys.ENDED, Util.stamp());
        note(run, id, "“" + g.name(id) + "”: " + side);
        for (Map<String, Object> b : g.backs) if (Util.str(b, Keys.FROM).equals(id) && (Util.str(b, Keys.WHEN).isEmpty() || Util.str(b, Keys.WHEN).equals(side))) { sendBack(run, g, b); return; }
    }

    /** A send-back: the earlier node and everything after it start again (their last output stays readable), up to the link's limit. */
    private static void sendBack(Map<String, Object> run, WorkflowGraph g, Map<String, Object> link) {
        String to = Util.str(link, Keys.TO), key = Util.str(link, Keys.FROM) + ">" + to;
        Map<String, Object> counts = Util.map(run.get(AutopilotKeys.BACK));
        long n = (long) Util.num(counts, key) + 1;
        if (n > Util.num(link, Keys.MAX) && Util.str(link, AutopilotKeys.AT_LIMIT).equals(GO_ON)) {   // (2026-12-24) the owner's choice on the link: go on with the last try
            Map<String, Object> s = state(run, Util.str(link, Keys.FROM));
            s.put(AutopilotKeys.WHEN_TAKEN, Util.str(link, Keys.WHEN).equals("yes") ? "no" : "yes");
            note(run, Util.str(link, Keys.FROM), "Sent back " + (long) Util.num(link, Keys.MAX) + " times already: goes on with the last try, as this link says");
            return;
        }
        if (n > Util.num(link, Keys.MAX)) {
            gate(run, Util.str(link, Keys.FROM), "“" + g.name(Util.str(link, Keys.FROM)) + "” sent the work back to “" + g.name(to) + "” " + (long) Util.num(link, Keys.MAX) + " times already: the limit. Look at the last try, then change the workflow or run it again.");
            return;
        }
        counts.put(key, n);
        run.put(AutopilotKeys.BACK, counts);
        List<String> again = new ArrayList<>(List.of(to));
        again.addAll(g.after(to));
        for (String id : again) {
            Map<String, Object> s = state(run, id);
            if (Util.str(s, Keys.STATE).equals("working")) continue;   // a side branch still at work finishes as it is
            s.put(Keys.STATE, "pending");
            s.remove(AutopilotKeys.WHEN_TAKEN);
            s.remove(AutopilotKeys.APPROVED);
        }
        // (2026-12-24, found in the starter: Write was sent back by the check after the build, but only got the review's notes) the
        // step it goes back to is told what the step before the condition said
        state(run, to).put(AutopilotKeys.SENT_BY, Util.str(g.nodes.get(Util.str(link, Keys.FROM)), Keys.FROM));
        note(run, to, "Sent back to “" + g.name(to) + "” (" + n + " of " + (long) Util.num(link, Keys.MAX) + ")");
    }

    private static void startStep(Map<String, Object> run, WorkflowGraph g, String id) {
        Map<String, Object> n = g.nodes.get(id), s = state(run, id);
        if (Util.truthy(n, AutopilotKeys.PAUSE_BEFORE) && !Util.truthy(s, AutopilotKeys.APPROVED)) {
            set(run, id, "approval");
            note(run, id, "“" + g.name(id) + "” waits for your OK");
            return;
        }
        s.put(AutopilotKeys.TRIES, (long) Util.num(s, AutopilotKeys.TRIES) + 1);
        s.put(Keys.STATE, "working");
        s.put(AutopilotKeys.STARTED, Util.stamp());
        s.put(AutopilotKeys.ENDED, "");
        s.remove(AutopilotKeys.APPROVED);   // a second pass (after a send-back) asks again
        String cid;
        try {
            cid = AutopilotWorkflowSteps.start(run, g, id);
        } catch (RuntimeException e) {   // the step's chat couldn't start: the run stops at a gate, not the step that came before
            s.put(Keys.STATE, "failed");
            s.put(AutopilotKeys.ENDED, Util.stamp());
            gate(run, id, "“" + g.name(id) + "” couldn't start: " + String.valueOf(e.getMessage()));
            return;
        }
        s.put(AutopilotKeys.CHAT, cid);
        List<Object> chats = Util.list(s.get(AutopilotKeys.CHATS));
        chats.add(cid);
        s.put(AutopilotKeys.CHATS, chats);
        note(run, id, "“" + g.name(id) + "” started");
    }

    private static void gate(Map<String, Object> run, String node, String why) {
        run.put(Keys.STATE, "failed");
        run.put(AutopilotKeys.GATE, why);
        run.put(Keys.STATUS, why);
        run.put(AutopilotKeys.ENDED, Util.stamp());
        note(run, node, "Stopped at a gate: " + why);
    }

    /** The run's state and status from its nodes. */
    private static void settle(Map<String, Object> run, WorkflowGraph g) {
        if (List.of("failed", "stopped", "done").contains(Util.str(run, Keys.STATE))) return;
        List<String> working = new ArrayList<>(), waiting = new ArrayList<>(), asking = new ArrayList<>();
        for (String id : g.nodes.keySet()) {
            String st = Util.str(state(run, id), Keys.STATE);
            if (st.equals("working")) {
                Map<String, Object> c = AutopilotChat.chat(Util.str(state(run, id), AutopilotKeys.CHAT));
                (c != null && Util.str(c, Keys.STATE).equals("waiting") ? asking : working).add(g.name(id));
            }
            if (st.equals("approval")) waiting.add(g.name(id));
        }
        if (!waiting.isEmpty() || !asking.isEmpty()) {
            run.put(Keys.STATE, "waiting");
            run.put(Keys.STATUS, (!waiting.isEmpty() ? String.join(", ", waiting) + " waits for your OK" : String.join(", ", asking) + " asks you something") + (working.isEmpty() ? "" : "; " + String.join(", ", working) + " working"));
        } else if (!working.isEmpty()) {
            run.put(Keys.STATE, "running");
            run.put(Keys.STATUS, String.join(", ", working) + (working.size() == 1 ? " is" : " are") + " working");
        } else {
            run.put(Keys.STATE, "done");
            run.put(Keys.STATUS, "Done");
            run.put(AutopilotKeys.ENDED, Util.stamp());
            note(run, "", "Done");
        }
    }

    /** A step's chat came to rest (done, waiting, stopped or failed): its run goes on, waits or stops. */
    static void stepEnded(Map<String, Object> c) {
        Map<String, Object> run = WorkflowDao.run(Util.str(c, AutopilotKeys.WF_RUN));
        if (run == null) return;
        String node = Util.str(c, AutopilotKeys.WF_NODE), cid = Util.str(c, Keys.ID);
        Map<String, Object> s = state(run, node);
        if (!cid.equals(Util.str(s, AutopilotKeys.CHAT))) return;   // an older try's chat
        WorkflowGraph g = new WorkflowGraph(Util.map(run.get(AutopilotKeys.SNAPSHOT)));
        String chatState = Util.str(c, Keys.STATE);
        if (chatState.equals("done") && c.containsKey(AutopilotKeys.WF_OUTPUT)) {
            if (Util.str(s, Keys.STATE).equals("done")) return;   // already handed over (the owner talked to the step again)
            s.put(Keys.STATE, "done");
            s.put(Keys.OUTPUT, Util.map(c.get(AutopilotKeys.WF_OUTPUT)));   // locked: later steps read this copy
            s.put(AutopilotKeys.ENDED, Util.stamp());
            note(run, node, "“" + g.name(node) + "” handed over its output");
            if (!Util.str(run, Keys.STATE).equals("running") && node.equals(Util.str(run, AutopilotKeys.GATE_NODE))) { run.put(Keys.STATE, "running"); run.put(AutopilotKeys.GATE, ""); run.remove(AutopilotKeys.GATE_NODE); }
            if (Util.str(run, Keys.STATE).equals("waiting")) run.put(Keys.STATE, "running");
            advance(run);
            return;
        }
        if (chatState.equals("done") && Util.str(run, Keys.STATE).equals("stopped")) { s.put(Keys.STATE, "stopped"); s.put(AutopilotKeys.ENDED, Util.stamp()); WorkflowDao.writeRun(run); return; }   // the owner stopped the run
        if (chatState.equals("done")) {
            s.put(Keys.STATE, "failed");
            s.put(AutopilotKeys.ENDED, Util.stamp());
            gate(run, node, "“" + g.name(node) + "” ended without handing over a valid output. Open its chat, tell it what to fix, and it carries the run on once it hands over.");
            run.put(AutopilotKeys.GATE_NODE, node);
            WorkflowDao.writeRun(run);
            return;
        }
        if (chatState.equals("waiting")) {
            if (Util.str(run, Keys.STATE).equals("running")) run.put(Keys.STATE, "waiting");
            settle(run, g);
            WorkflowDao.writeRun(run);
            return;
        }
        if (List.of("stopped", "failed").contains(chatState)) {
            if (Util.str(run, Keys.STATE).equals("stopped")) { s.put(Keys.STATE, "stopped"); WorkflowDao.writeRun(run); return; }   // the owner stopped the run
            s.put(Keys.STATE, chatState);
            s.put(AutopilotKeys.ENDED, Util.stamp());
            if (!List.of("failed", "stopped").contains(Util.str(run, Keys.STATE))) {
                run.put(Keys.STATE, "stopped");
                run.put(AutopilotKeys.GATE, "“" + g.name(node) + "” " + (chatState.equals("failed") ? "failed" : "stopped") + ": " + Util.str(c, Keys.STATUS) + ". Continue it from its chat to carry the run on.");
                run.put(Keys.STATUS, Util.str(run, AutopilotKeys.GATE));
                run.put(AutopilotKeys.GATE_NODE, node);
                run.put(AutopilotKeys.ENDED, Util.stamp());
                note(run, node, "“" + g.name(node) + "” " + chatState);
            }
            WorkflowDao.writeRun(run);
        }
    }

    /** A step's chat was continued (by the owner): it counts as working again, and a run it stopped goes back to running. */
    static void stepContinued(Map<String, Object> c) {
        Map<String, Object> run = WorkflowDao.run(Util.str(c, AutopilotKeys.WF_RUN));
        if (run == null) return;
        String node = Util.str(c, AutopilotKeys.WF_NODE);
        Map<String, Object> s = state(run, node);
        if (!Util.str(c, Keys.ID).equals(Util.str(s, AutopilotKeys.CHAT)) || Util.str(s, Keys.STATE).equals("done")) return;
        s.put(Keys.STATE, "working");
        if (List.of("stopped", "failed").contains(Util.str(run, Keys.STATE)) && node.equals(Util.str(run, AutopilotKeys.GATE_NODE))) {
            run.put(Keys.STATE, "running"); run.put(AutopilotKeys.GATE, ""); run.remove(AutopilotKeys.GATE_NODE); run.put(AutopilotKeys.ENDED, "");
            note(run, node, "“" + Util.str(Util.map(c.get(AutopilotKeys.WF_STEP)), Keys.NAME) + "” continued");
        }
        if (Util.str(run, Keys.STATE).equals("waiting")) run.put(Keys.STATE, "running");
        if (Util.str(run, Keys.STATE).equals("running")) settle(run, new WorkflowGraph(Util.map(run.get(AutopilotKeys.SNAPSHOT))));
        WorkflowDao.writeRun(run);
    }

    /** The owner's OK for a step that waits before it starts. */
    public static Map<String, Object> approve(Map<String, Object> run, String node) {
        Map<String, Object> s = state(run, node);
        if (!Util.str(s, Keys.STATE).equals("approval")) throw new IllegalStateException("That step isn't waiting for an OK.");
        s.put(AutopilotKeys.APPROVED, true);
        s.put(Keys.STATE, "pending");
        note(run, node, "You said OK");
        if (Util.str(run, Keys.STATE).equals("waiting")) run.put(Keys.STATE, "running");
        advance(run);
        return run;
    }

    /** Stop: every step at work is stopped, and nothing new starts. */
    public static Map<String, Object> stop(Map<String, Object> run) {
        if (List.of("done", "failed", "stopped").contains(Util.str(run, Keys.STATE))) return run;
        String id = Util.str(run, Keys.ID);
        run.put(Keys.STATE, "stopped");
        run.put(Keys.STATUS, "Stopped by you");
        run.put(AutopilotKeys.ENDED, Util.stamp());
        note(run, "", "Stopped by you");
        WorkflowDao.writeRun(run);
        for (Object v : Util.map(run.get(AutopilotKeys.NODES)).values()) {   // a chat that stops at once saves the run itself (stepEnded)
            Map<String, Object> c = Util.str(Util.map(v), Keys.STATE).equals("working") ? AutopilotChat.chat(Util.str(Util.map(v), AutopilotKeys.CHAT)) : null;
            if (c != null && List.of("working", "waiting").contains(Util.str(c, Keys.STATE))) AutopilotOwnerActions.stop(c);
        }
        Map<String, Object> saved = WorkflowDao.run(id);
        for (Object v : Util.map(saved.get(AutopilotKeys.NODES)).values()) {
            Map<String, Object> s = Util.map(v);
            Map<String, Object> c = AutopilotChat.chat(Util.str(s, AutopilotKeys.CHAT));
            if (Util.str(s, Keys.STATE).equals("approval") || (Util.str(s, Keys.STATE).equals("working") && (c == null || !Util.str(c, Keys.STATE).equals("working")))) s.put(Keys.STATE, "stopped");
        }
        WorkflowDao.writeRun(saved);
        return saved;
    }
}
