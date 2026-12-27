package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.api.WorkflowService;
import pixelstudios.addons.autopilot.chat.AutopilotChat;
import pixelstudios.addons.autopilot.chat.AutopilotWorkflowRunner;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.WorkflowDao;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.validation.WorkflowAlerts;
import pixelstudios.addons.autopilot.validation.WorkflowValidator;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Workflows (2026-12-19). Each call takes AutopilotData.LOCK itself; what the alerts check against (the owner's guides, read
 * through the studio's own route) is read before it, outside the lock.
 */
public final class WorkflowServiceImpl implements WorkflowService {
    static final String OFF = "Workflows are off: turn them on in Site Settings → Auto-pilot → Workflows.";

    static boolean on() { return Util.truthy(AutopilotData.settings(), AutopilotKeys.WORKFLOWS); }

    private static void needOn() { if (!on()) throw new IllegalStateException(OFF); }

    /** What a workflow's names are checked against. Reads the guides through the studio's route: call it outside the lock. */
    static WorkflowAlerts.Env env() {
        Set<String> guides = new LinkedHashSet<>();
        try { for (Map<String, Object> g : AutopilotResources.guides()) guides.add(Util.str(g, Keys.ID)); }
        catch (IOException | RuntimeException e) { /* no guides known: any named one is flagged */ }
        Set<String> models = new LinkedHashSet<>();
        for (AutopilotRouter.Pick p : AutopilotRouter.allPicks()) models.add(p.pm());
        Map<String, String> modes = new LinkedHashMap<>();
        Map<String, Object> perm = Util.map(AutopilotData.settings().get(AutopilotKeys.PERMISSIONS));
        for (ToolGroup g : ToolGroup.ALL) modes.put(g.id(), Util.str(perm, g.id()).isBlank() ? g.mode() : Util.str(perm, g.id()));
        return new WorkflowAlerts.Env(AutopilotToolOffering.installed(), modes, models, guides);
    }

    /** A workflow's card: what the cards page shows, without its nodes' details. */
    static Map<String, Object> row(Map<String, Object> w, WorkflowAlerts.Env env, Map<String, Map<String, Object>> lastRuns) {
        List<Map<String, Object>> alerts = WorkflowAlerts.check(w, env);
        List<Object> steps = new ArrayList<>();
        for (Map<String, Object> n : Util.maps(w.get(AutopilotKeys.NODES))) if (Util.str(n, Keys.KIND).equals("step")) steps.add(Util.str(n, Keys.NAME));
        Map<String, Object> last = lastRuns.get(Util.str(w, Keys.ID));
        return Util.obj(Keys.ID, Util.str(w, Keys.ID), Keys.NAME, Util.str(w, Keys.NAME), Keys.DESCRIPTION, Util.str(w, Keys.DESCRIPTION), Keys.TAGS, Util.list(w.get(Keys.TAGS)),
                Keys.CREATED, Util.str(w, Keys.CREATED), Keys.UPDATED, Util.str(w, Keys.UPDATED), AutopilotKeys.BUILT_IN, Util.truthy(w, AutopilotKeys.BUILT_IN), Keys.STEPS, steps,
                AutopilotKeys.INPUTS, Util.list(w.get(AutopilotKeys.INPUTS)),
                AutopilotKeys.ALERTS, Util.obj("must", alerts.stream().filter(a -> Util.str(a, AutopilotKeys.LEVEL).equals("must")).count(), "should", alerts.stream().filter(a -> Util.str(a, AutopilotKeys.LEVEL).equals("should")).count()),
                AutopilotKeys.LAST_RUN, last == null ? null : runRow(last));
    }

    static Map<String, Object> runRow(Map<String, Object> r) {
        return Util.obj(Keys.ID, Util.str(r, Keys.ID), AutopilotKeys.WORKFLOW, Util.str(r, AutopilotKeys.WORKFLOW), Keys.NAME, Util.str(r, Keys.NAME), Keys.STATE, Util.str(r, Keys.STATE),
                Keys.STATUS, Util.str(r, Keys.STATUS), AutopilotKeys.GATE, Util.str(r, AutopilotKeys.GATE), AutopilotKeys.STARTED, Util.str(r, AutopilotKeys.STARTED), AutopilotKeys.ENDED, Util.str(r, AutopilotKeys.ENDED));
    }

    @Override public Response list() {
        WorkflowAlerts.Env env = env();
        synchronized (AutopilotData.LOCK) {
            Map<String, Map<String, Object>> last = new LinkedHashMap<>();
            for (Map<String, Object> r : WorkflowDao.runs()) last.putIfAbsent(Util.str(r, AutopilotKeys.WORKFLOW), r);
            List<Object> rows = new ArrayList<>();
            for (Map<String, Object> w : WorkflowDao.all()) rows.add(row(w, env, last));
            return Response.ok(Util.obj(Keys.ON, on(), AutopilotKeys.WORKFLOWS, rows, AutopilotKeys.STEPS_AT_ONCE, Util.num(AutopilotData.settings(), AutopilotKeys.STEPS_AT_ONCE) < 1 ? 2L : (long) Util.num(AutopilotData.settings(), AutopilotKeys.STEPS_AT_ONCE)));
        }
    }

    private static Map<String, Object> need(String id) {
        Map<String, Object> w = WorkflowDao.read(id);
        if (w == null) throw new WorkflowService.NotFound("No workflow " + Util.cut(id, 40));
        return w;
    }

    private static Response full(Map<String, Object> w, WorkflowAlerts.Env env) {
        List<Object> runs = new ArrayList<>();
        for (Map<String, Object> r : WorkflowDao.runs()) if (Util.str(r, AutopilotKeys.WORKFLOW).equals(Util.str(w, Keys.ID)) && runs.size() < 50) runs.add(runRow(r));
        return Response.ok(Util.obj(AutopilotKeys.WORKFLOW, w, AutopilotKeys.ALERTS, WorkflowAlerts.check(w, env), AutopilotKeys.RUNS, runs, Keys.ON, on()));
    }

    @Override public Response get(String id) {
        WorkflowAlerts.Env env = env();
        synchronized (AutopilotData.LOCK) { return full(need(id), env); }
    }

    @Override public Response create(Map<String, Object> body) {
        WorkflowAlerts.Env env = env();
        synchronized (AutopilotData.LOCK) {
            needOn();
            Map<String, Object> base = new LinkedHashMap<>();
            String from = Util.str(body, Keys.FROM);
            if (!from.isBlank()) {   // Copy: the whole workflow, a new id and name
                base = Util.map(Json.parse(Json.write(need(from))));
                base.remove(AutopilotKeys.BUILT_IN);
                if (!body.containsKey(Keys.NAME)) body = Util.obj(Keys.NAME, Util.cut(Util.str(base, Keys.NAME) + " (copy)", 80));
            }
            Map<String, Object> w = WorkflowValidator.clean(body, base);
            w.put(Keys.ID, WorkflowDao.newId("wf"));
            w.put(Keys.CREATED, Util.stamp());
            w.put(Keys.UPDATED, Util.stamp());
            WorkflowDao.write(w);
            return full(w, env);
        }
    }

    @Override public Response save(String id, Map<String, Object> body) {
        WorkflowAlerts.Env env = env();
        synchronized (AutopilotData.LOCK) {
            needOn();
            Map<String, Object> was = need(id);
            if (Util.truthy(was, AutopilotKeys.BUILT_IN)) throw new IllegalStateException("“" + Util.str(was, Keys.NAME) + "” comes with the studio and can't be changed: copy it, then change the copy.");
            Map<String, Object> w = WorkflowValidator.clean(body, was);
            w.put(Keys.UPDATED, Util.stamp());
            WorkflowDao.write(w);
            return full(w, env);
        }
    }

    @Override public Response delete(String id) throws IOException {
        synchronized (AutopilotData.LOCK) {
            needOn();
            Map<String, Object> w = need(id);
            if (Util.truthy(w, AutopilotKeys.BUILT_IN)) throw new IllegalStateException("“" + Util.str(w, Keys.NAME) + "” comes with the studio and can't be deleted.");
            for (Map<String, Object> r : WorkflowDao.runs()) if (Util.str(r, AutopilotKeys.WORKFLOW).equals(id) && List.of("running", "waiting").contains(Util.str(r, Keys.STATE)))
                throw new IllegalStateException("A run of it is still going: stop it first.");
            WorkflowDao.delete(id);
        }
        return list();
    }

    @Override public Response run(String id, Map<String, Object> body) {
        WorkflowAlerts.Env env = env();
        synchronized (AutopilotData.LOCK) {
            needOn();
            Map<String, Object> w = need(id);
            List<Map<String, Object>> alerts = WorkflowAlerts.check(w, env);
            if (WorkflowAlerts.blocking(alerts)) throw new IllegalArgumentException("Fix the workflow's must-fix alerts first: " + String.join(" ", alerts.stream().filter(a -> Util.str(a, AutopilotKeys.LEVEL).equals("must")).map(a -> Util.str(a, Keys.TEXT)).limit(3).toList()));
            Map<String, Object> inputs = WorkflowValidator.runInputs(w, Util.map(body.get(AutopilotKeys.INPUTS)));
            AutopilotChat.start();
            Map<String, Object> run = AutopilotWorkflowRunner.start(w, inputs);
            return Response.ok(Util.obj(AutopilotKeys.RUN, run));
        }
    }

    @Override public Response runs(String workflowId) {
        synchronized (AutopilotData.LOCK) {
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> r : WorkflowDao.runs()) if ((workflowId.isBlank() || Util.str(r, AutopilotKeys.WORKFLOW).equals(workflowId)) && out.size() < 100) out.add(runRow(r));
            return Response.ok(Util.obj(AutopilotKeys.RUNS, out));
        }
    }

    private static Map<String, Object> needRun(String id) {
        Map<String, Object> r = WorkflowDao.run(id);
        if (r == null) throw new WorkflowService.NotFound("No run " + Util.cut(id, 40));
        return r;
    }

    /** A run with each step's chat as the chats' list shows it (state, status, whether it waits for an answer). */
    private static Map<String, Object> runOut(Map<String, Object> r) {
        Map<String, Object> chats = new LinkedHashMap<>();
        for (Object v : Util.map(r.get(AutopilotKeys.NODES)).values()) for (Object cid : Util.list(Util.map(v).get(AutopilotKeys.CHATS))) {
            Map<String, Object> c = AutopilotChat.chat(String.valueOf(cid));
            if (c == null) continue;
            // (2026-12-21, owner: "workflows when it is asking permissions … I can't do it directly via the workflow chat") the
            // questions a step's chat waits on, so the workflow's Chats tab can answer them where the run is shown
            List<Object> asks = new ArrayList<>();
            for (Map<String, Object> a : Util.maps(c.get(AutopilotKeys.APPROVALS))) if (Util.str(a, Keys.STATE).equals("open"))
                asks.add(Util.obj(Keys.ID, Util.str(a, Keys.ID), Keys.KIND, Util.str(a, Keys.KIND), AutopilotKeys.TOOL, Util.str(a, AutopilotKeys.TOOL), Keys.TEXT, Util.cut(Util.str(a, Keys.TEXT), 600),
                        // what it will run with, so it can be read before it's allowed here as it can in Agent Chat
                        AutopilotKeys.ARGS, Util.map(a.get(AutopilotKeys.ARGS)), "cost", Util.str(a, "cost")));
            chats.put(String.valueOf(cid), Util.obj(Keys.ID, cid, Keys.TITLE, Util.str(c, Keys.TITLE), Keys.STATE, Util.str(c, Keys.STATE), Keys.STATUS, Util.str(c, Keys.STATUS),
                    Keys.WAITING, !asks.isEmpty(), AutopilotKeys.RUNNING, AutopilotChat.isRunning(String.valueOf(cid)), "asks", asks));
        }
        return Util.obj(AutopilotKeys.RUN, r, AutopilotKeys.CHATS, chats);
    }

    @Override public Response getRun(String runId) { synchronized (AutopilotData.LOCK) { return Response.ok(runOut(needRun(runId))); } }

    @Override public Response combined(String runId) {
        synchronized (AutopilotData.LOCK) {
            Map<String, Object> r = needRun(runId);
            Map<String, Object> snap = Util.map(r.get(AutopilotKeys.SNAPSHOT));
            Map<String, String> names = new LinkedHashMap<>();
            for (Map<String, Object> n : Util.maps(snap.get(AutopilotKeys.NODES))) names.put(Util.str(n, Keys.ID), Util.str(n, Keys.NAME));
            List<Map<String, Object>> all = new ArrayList<>();
            for (Map.Entry<String, Object> e : Util.map(r.get(AutopilotKeys.NODES)).entrySet()) for (Object cid : Util.list(Util.map(e.getValue()).get(AutopilotKeys.CHATS))) {
                Map<String, Object> c = AutopilotChat.chat(String.valueOf(cid));
                if (c == null) continue;
                for (Map<String, Object> l : Util.maps(c.get(Keys.LOG))) {
                    Map<String, Object> x = Util.obj(Keys.AT, Util.str(l, Keys.AT), Keys.KIND, Util.str(l, Keys.KIND), Keys.TEXT, Util.cut(Util.str(l, Keys.TEXT), 4000), AutopilotKeys.NODE, e.getKey(),
                            AutopilotKeys.WF_STEP, names.getOrDefault(e.getKey(), e.getKey()), AutopilotKeys.CHAT, cid);
                    for (String k : List.of("tool", "ok", "url", "approval")) if (l.containsKey(k)) x.put(k, l.get(k));   // (approval: its id, answered from the Chats tab, 2026-12-21)
                    if (l.containsKey(Keys.DETAIL)) x.put(Keys.DETAIL, Util.cut(Util.str(l, Keys.DETAIL), 600));
                    all.add(x);
                }
            }
            for (Map<String, Object> l : Util.maps(r.get(Keys.LOG))) all.add(Util.obj(Keys.AT, Util.str(l, Keys.AT), Keys.KIND, "run", Keys.TEXT, Util.str(l, Keys.TEXT), AutopilotKeys.NODE, Util.str(l, AutopilotKeys.NODE),
                    AutopilotKeys.WF_STEP, names.getOrDefault(Util.str(l, AutopilotKeys.NODE), "")));
            all.sort((a, b) -> Util.str(a, Keys.AT).compareTo(Util.str(b, Keys.AT)));   // stable: a chat's own order stays
            List<Map<String, Object>> tail = all.size() > 600 ? all.subList(all.size() - 600, all.size()) : all;
            return Response.ok(Util.obj(Keys.LOG, new ArrayList<Object>(tail), AutopilotKeys.RUN, runRow(r)));
        }
    }

    @Override public Response stopRun(String runId) { synchronized (AutopilotData.LOCK) { return Response.ok(runOut(AutopilotWorkflowRunner.stop(needRun(runId)))); } }

    @Override public Response approve(String runId, Map<String, Object> body) {
        synchronized (AutopilotData.LOCK) {
            needOn();
            AutopilotChat.start();
            return Response.ok(runOut(AutopilotWorkflowRunner.approve(needRun(runId), Util.str(body, AutopilotKeys.NODE))));
        }
    }
}
