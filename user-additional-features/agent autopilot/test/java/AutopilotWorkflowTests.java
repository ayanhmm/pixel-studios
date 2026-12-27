package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import static addontests.autopilot.AutopilotChats.say;
import static addontests.autopilot.AutopilotChats.use;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.JsonValue.arr;
import static testsupport.helpers.JsonValue.obj;

/** Test group: autopilot_workflows. */
final class AutopilotWorkflowTests {
    private AutopilotWorkflowTests() {}

    static final String W = "/api/autopilot/workflows";

    /**
     * (2026-12-19) Auto-pilot's workflows: off until turned on; the starter workflow can be copied, not changed; alerts
     * (a condition with no yes link must be fixed before a run); a run whose steps are chats of their own: each only uses
     * its step's tools, hands over through finish_step (an output that doesn't match its schema is refused), a condition
     * sends the work back once, a step that can build waits for the owner's OK; the combined log, the runs' history, a
     * step that ends without an output stops the run at a gate, Stop, and deleting.
     */
    static void autopilotWorkflows(TestContext ctx) {
        if (!Api.addonThere("agent-autopilot")) return;
        FakeLlm.start();
        JsonValue l = Api.get(W);
        check(!l.truthy("on"), "off by default", l);
        check(Support.status("POST", W, obj("name", "x")) == 409, "off: nothing is made");
        check(Support.status("POST", AutopilotChats.SETTINGS, obj("workflow_steps_at_once", 5)) == 400, "1–4 steps at once");
        String local = "http://127.0.0.1:" + TestEnvironment.AP_LOCAL;
        JsonValue prov = ok("/api/autopilot/providers", obj("name", "Workflow model", "style", "openai", "url", local + "/v1", "models", arr(obj("id", "fake-small")))).get("provider");
        String m = prov.str("id") + "/fake-small";
        // one step at a time, so the stand-in model's answers go to the steps in order
        ok(AutopilotChats.SETTINGS, obj("workflows", true, "workflow_steps_at_once", 1, "jobs", obj("talking", arr(m), "writing", arr(m))));
        try {
            starter();
            prompts();
            AutopilotFreshReaderChecks.freshReader();   // (2026-12-27)
            String id = ok(W, obj("name", "Check flow", "tags", arr("test"), "inputs", arr(obj("name", "topic", "type", "text", "required", true)))).get("workflow").str("id");
            JsonValue saved = ok(W + "/" + id, obj("nodes", nodes(), "links", arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n4"), link("n4", "n2").with("when", "no", "back", true, "max", 1))));
            check(saved.get("alerts").any(a -> a.str("level").equals("must") && a.str("text").contains("no yes link")), saved.get("alerts"));
            check(saved.get("alerts").any(a -> a.str("level").equals("should") && a.str("node").equals("n5")), "Build it can't be reached", saved.get("alerts"));
            check(Support.status("POST", W + "/" + id + "/run", obj("inputs", obj("topic", "cats"))) == 400, "a must-fix alert stops a run");
            JsonValue fromStep = ok(W + "/" + id, obj("links", arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n2").with("back", true, "max", 1)))).get("alerts");
            check(fromStep.any(a -> a.str("level").equals("must") && a.str("text").contains("only a condition can send back")), fromStep);
            saved = ok(W + "/" + id, obj("links", arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n4"), link("n4", "n2").with("when", "no", "back", true, "max", 1), link("n4", "n5").with("when", "yes"))));
            check(saved.get("alerts").all(a -> !a.str("level").equals("must")), saved.get("alerts"));
            check(saved.get("workflow").get("nodes").find(n -> n.str("id").equals("n5")).truthy("pause_before"), "a step that can build waits for an OK");
            check(Support.status("POST", W + "/" + id + "/run", obj("inputs", obj())) == 400, "topic is required");
            String rid = sendBackRun(id);
            history(id, rid);
            gateAndStop(id);
            goOn(id);
            fewLeft(id);
            modelsBack(ctx, id);
            AutopilotDebugChecks.debugAndIssues(id, rid);   // (2026-12-21) the debugging digests and raising issues
            check(Support.status("DELETE", W + "/" + id, null) == 200, "deleted once no run is going");
            check(Api.get(W).get("workflows").all(w -> !w.str("id").equals(id)), "gone from the list");
        } finally {
            ok(AutopilotChats.SETTINGS, obj("workflows", false, "workflow_steps_at_once", 2));
        }
        check(Support.status("POST", W, obj("name", "x")) == 409, "off again");
    }

    private static JsonValue link(String from, String to) { return obj("from", from, "to", to); }

    private static JsonValue nodes() {
        return arr(
            obj("id", "n1", "kind", "start", "name", "Start", "x", 0, "y", 0),
            obj("id", "n2", "kind", "step", "name", "Draft", "x", 100, "y", 0, "instruction", "Write a line about the topic.", "groups", arr("reading"),
                "inputs", arr(obj("from", "n1", "field", "topic"), obj("from", "n3", "field", "note", "optional", true)), "output", arr(obj("name", "line", "type", "text", "required", true))),
            obj("id", "n3", "kind", "step", "name", "Judge", "x", 200, "y", 0, "instruction", "Say whether the line is good.", "groups", arr("reading"),
                "inputs", arr(obj("from", "n2", "field", "line")), "output", arr(obj("name", "good", "type", "boolean", "required", true), obj("name", "note", "type", "text", "required", false))),
            obj("id", "n4", "kind", "condition", "name", "Good?", "x", 300, "y", 0, "from", "n3", "field", "good", "op", "is", "value", "true"),
            obj("id", "n5", "kind", "step", "name", "Build it", "x", 400, "y", 0, "instruction", "Say it's done.", "groups", arr("reading", "building"),
                "inputs", arr(obj("from", "n2", "field", "line")), "output", arr(obj("name", "done", "type", "boolean", "required", true))));
    }

    /**
     * (2026-12-20) a step's step-wise prompts are kept in order (blank ones dropped, at most 20, each at most 4000
     * characters), stand in for an empty instruction, and a workflow with no step at all must be fixed before a run.
     */
    private static void prompts() {
        String id = ok(W, obj("name", "Prompts flow")).get("workflow").str("id");
        try {
            JsonValue fresh = Api.get(W + "/" + id).get("alerts");
            check(fresh.any(a -> a.str("level").equals("must") && a.str("text").contains("no steps yet")), "Start alone can't run", fresh);
            JsonValue step = obj("id", "n2", "kind", "step", "name", "Write", "x", 230, "y", 0, "instruction", "", "groups", arr("reading"),
                "prompts", arr(" Write the outline ", "", "Write the script from it"), "output", arr(obj("name", "script", "type", "text", "required", true)));
            JsonValue saved = ok(W + "/" + id, obj("nodes", arr(obj("id", "n1", "kind", "start", "name", "Start", "x", 0, "y", 0), step), "links", arr(link("n1", "n2"))));
            JsonValue kept = saved.get("workflow").get("nodes").find(n -> n.str("id").equals("n2")).get("prompts");
            eq(kept.size(), 2, "blank prompts are dropped");
            eq(kept.get(0).str(), "Write the outline", "prompts are trimmed and kept in order");
            check(saved.get("alerts").all(a -> !a.str("level").equals("must")), "prompts stand in for the instruction", saved.get("alerts"));
            JsonValue many = arr(); for (int i = 0; i < 21; i++) many = many.add("p" + i);
            check(Support.status("POST", W + "/" + id, obj("nodes", arr(obj("id", "n1", "kind", "start", "name", "Start"), step.with("prompts", many)))) == 400, "at most 20 prompts");
            JsonValue none = ok(W + "/" + id, obj("nodes", arr(obj("id", "n1", "kind", "start", "name", "Start"), step.with("prompts", arr(), "instruction", "Write it."))));
            check(!none.get("workflow").get("nodes").find(n -> n.str("id").equals("n2")).has("prompts"), "no prompts: nothing saved for them");
        } finally {
            Support.status("DELETE", W + "/" + id, null);
        }
    }

    /** The starter comes with the studio, has no alerts, can't be changed or deleted, and copies whole. */
    private static void starter() {
        JsonValue s = Api.get(W).get("workflows").find(w -> w.str("id").equals("wf-make-a-video"));
        check(s.truthy("built_in") && s.get("alerts").num("must") == 0 && s.get("alerts").num("should") == 0, s);
        check(Support.status("POST", W + "/wf-make-a-video", obj("name", "Mine")) == 409, "a starter can't be changed");
        check(Support.status("DELETE", W + "/wf-make-a-video", null) == 409, "or deleted");
        JsonValue copy = ok(W, obj("from", "wf-make-a-video")).get("workflow");
        check(copy.str("name").equals("Make a video (copy)") && !copy.truthy("built_in") && copy.get("nodes").size() == 12 && !copy.str("id").equals("wf-make-a-video"), copy);
        Api.delete(W + "/" + copy.str("id"));
        check(Support.status("GET", W + "/wf-nothere", null) == 404);
    }

    private static JsonValue run(String rid) { return Api.get(W + "/runs/" + rid); }

    /** The run once nothing in it is at work. */
    static JsonValue rest(String rid) {
        return Api.waitFor(() -> {
            JsonValue r = run(rid);
            return !r.get("run").str("state").equals("running") && r.get("chats").values().stream().noneMatch(c -> c.truthy("running")) ? r : null;
        }, "run " + rid, 60);
    }

    /** Draft (a wrong output refused, a tool outside its step refused), Judge says no, Draft again, Judge yes, Build it waits for the OK. */
    private static String sendBackRun(String id) {
        AutopilotChats.local(
            use("finish_step", obj("output", obj("line", 5))),
            use("save_guide", obj("fields", obj("title", "x", "text", "y"))),
            use("finish_step", obj("output", obj("line", "A long first line"), "summary", "wrote it")),
            use("finish_step", obj("output", obj("good", false, "note", "Shorter"))),
            use("finish_step", obj("output", obj("line", "Short line"))),
            use("finish_step", obj("output", obj("good", true))));
        String rid = ok(W + "/" + id + "/run", obj("inputs", obj("topic", "cats"))).get("run").str("id");
        JsonValue r = rest(rid);
        JsonValue run = r.get("run"), nodes = run.get("nodes");
        eq(run.str("state"), "waiting", run);
        check(run.str("status").contains("Build it waits for your OK"), run);
        eq(nodes.get("n5").str("state"), "approval");
        eq(nodes.get("n2").num("tries"), 2L);
        eq(nodes.get("n2").get("output").str("line"), "Short line");
        eq(run.get("back").num("n4>n2"), 1L);
        check(nodes.get("n3").get("output").truthy("good"), nodes);
        // the first Draft's chat: its wrong output and the tool outside its step were refused
        JsonValue first = Api.get(AutopilotChats.CHATS + "/" + nodes.get("n2").get("chats").get(0).str());
        check(first.get("log").any(x -> x.opt("tool").is("finish_step") && x.opt("kind").is("step") && !x.truthy("ok")), first.get("log"));
        check(first.get("log").any(x -> x.opt("tool").is("save_guide") && !x.truthy("ok") && x.toString().contains("only use the tools")), first.get("log"));
        // (2026-12-24) a step that handed over is done: no more model calls only to say goodbye (3 for the first Draft, 1 for each other step)
        eq((long) AutopilotChats.localLog().size(), 6L);
        eq(first.str("state"), "done", first.str("status"));
        String sent = JsonValue.of(AutopilotChats.localLog().subList(0, 1)).toString();
        check(sent.contains("finish_step") && sent.contains("one step of a workflow") && !sent.contains("\"save_guide\""), "a step is offered only its tools and finish_step");
        check(AutopilotChats.allSent().contains("try 2: it was sent back") && AutopilotChats.allSent().contains("Shorter"), "the second Draft gets the Judge's note");
        check(AutopilotChats.allSent().contains("Your last try handed over this") && AutopilotChats.allSent().contains("A long first line"), "the second Draft sees its last output, to change that same work");
        check(AutopilotChats.allSent().contains("It was sent back after “Judge”, which said"), "and why it was sent back, whatever its inputs are");
        // step chats aren't in the chats' list
        JsonValue list = Api.get(AutopilotChats.CHATS).get("chats");
        check(list.all(c -> !c.str("id").equals(nodes.get("n2").str("chat"))), "step chats stay off the chats' list");
        // the owner's OK: Build it runs, and the run is done
        AutopilotChats.local(use("finish_step", obj("output", obj("done", true))));
        ok(W + "/runs/" + rid + "/approve", obj("node", "n5"));
        r = rest(rid);
        eq(r.get("run").str("state"), "done", r.get("run"));
        check(Support.status("POST", W + "/runs/" + rid + "/approve", obj("node", "n5")) == 409, "nothing waits any more");
        return rid;
    }

    /** The combined log of every step, the runs of the workflow, and its card's last run. */
    private static void history(String id, String rid) {
        JsonValue c = Api.get(W + "/runs/" + rid + "/combined");
        check(c.get("log").any(x -> x.str("wf_step").equals("Judge")) && c.get("log").any(x -> x.str("kind").equals("run") && x.str("text").contains("Sent back")), c);
        JsonValue runs = Api.get(W + "/runs?workflow=" + id).get("runs");
        check(runs.size() == 1 && runs.get(0).str("id").equals(rid), runs);
        JsonValue card = Api.get(W).get("workflows").find(w -> w.str("id").equals(id));
        eq(card.get("last_run").str("state"), "done", card);
    }

    /** (2026-12-24) A send-back at its limit: the run stops at a gate, or, when the link says go on, carries on with the last try. */
    private static void goOn(String id) {
        JsonValue back = link("n4", "n2").with("when", "no", "back", true, "max", 1), others = arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n4"), link("n4", "n5").with("when", "yes"));
        check(Support.status("POST", W + "/" + id, obj("links", others.copy().add(back.with("at_limit", "carry on")))) == 400, "only stop or go on");
        for (String limit : new String[] {"stop", "go on"}) {
            ok(W + "/" + id, obj("links", others.copy().add(back.with("at_limit", limit))));
            AutopilotChats.local(use("finish_step", obj("output", obj("line", "One"))), use("finish_step", obj("output", obj("good", false, "note", "No"))),
                use("finish_step", obj("output", obj("line", "Two"))), use("finish_step", obj("output", obj("good", false, "note", "Still no"))));
            String rid = ok(W + "/" + id + "/run", obj("inputs", obj("topic", "fish"))).get("run").str("id");
            JsonValue run = rest(rid).get("run");
            if (limit.equals("stop")) { eq(run.str("state"), "failed", run); check(run.str("gate").contains("the limit"), run);
                check(Api.get("/api/autopilot/debug/run?run=" + rid).str("verdict").contains("the limit"), "its digest says why"); continue; }
            eq(run.get("nodes").get("n5").str("state"), "approval", run);
            check(run.get("log").any(x -> x.str("text").contains("goes on with the last try")), run.get("log"));
            ok(W + "/runs/" + rid + "/stop", obj());
        }
        JsonValue alerts = ok(W + "/" + id, obj("links", arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n4"), back.with("at_limit", "go on")))).get("alerts");
        check(alerts.any(a -> a.str("level").equals("must") && a.str("text").contains("goes on after its last time")), alerts);
    }

    /** (2026-12-24) A step near its limit of model calls is told once to hand over what it has. */
    private static void fewLeft(String id) {
        JsonValue few = nodes();
        ok(W + "/" + id, obj("nodes", few.map(n -> n.str("id").equals("n2") ? n.with("max_steps", 16) : n), "links", arr(link("n1", "n2"), link("n2", "n3"), link("n3", "n4"), link("n4", "n5").with("when", "yes"))));
        JsonValue[] answers = new JsonValue[9];
        for (int i = 0; i < 7; i++) answers[i] = use("save_guide", obj("fields", obj("title", "x")));
        answers[7] = use("finish_step", obj("output", obj("line", "Fish swim")));
        answers[8] = use("finish_step", obj("output", obj("good", false)));
        AutopilotChats.local(answers);
        rest(ok(W + "/" + id + "/run", obj("inputs", obj("topic", "fish"))).get("run").str("id"));
        java.util.List<JsonValue> sent = AutopilotChats.localLog();
        check(!sent.get(6).toString().contains("more answers from you fit"), "not told before");
        check(sent.get(7).toString().contains("Only 8 more answers from you fit"), "told at eight");
        ok(W + "/" + id, obj("nodes", nodes()));
    }

    /** (2026-12-24) No model can answer for longer than a chat waits: a workflow's step waits for the first one that is free, then goes on. */
    private static void modelsBack(TestContext ctx, String id) {
        java.nio.file.Path cfg = ctx.data.resolve("configs/addons/agent autopilot/memory.json");
        try { java.nio.file.Files.createDirectories(cfg.getParent()); java.nio.file.Files.writeString(cfg, "{\"failed_provider_rest_seconds\": 1}"); } catch (java.io.IOException e) { throw new AssertionError(e); }
        JsonValue down = obj("status", 502);
        AutopilotChats.local(down, down, down, use("finish_step", obj("output", obj("line", "Worth the wait"))), use("finish_step", obj("output", obj("good", false))));
        JsonValue run = rest(ok(W + "/" + id + "/run", obj("inputs", obj("topic", "waiting"))).get("run").str("id")).get("run");
        eq(run.get("nodes").get("n2").get("output").str("line"), "Worth the wait", run);
        JsonValue chat = Api.get(AutopilotChats.CHATS + "/" + run.get("nodes").get("n2").str("chat"));
        check(chat.get("log").any(x -> x.str("text").contains("No model can answer now. Waiting until")), chat.get("log"));
        try { java.nio.file.Files.delete(cfg); } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    /** A step that ends without handing over (after one reminder) stops the run at a gate; Stop stops a run at work. */
    private static void gateAndStop(String id) {
        AutopilotChats.local(say("I wrote nothing."), say("Still nothing."));
        String rid = ok(W + "/" + id + "/run", obj("inputs", obj("topic", "dogs"))).get("run").str("id");
        JsonValue r = rest(rid).get("run");
        eq(r.str("state"), "failed", r);
        check(r.str("gate").contains("without handing over"), r);
        check(AutopilotChats.allSent().contains("isn't finished until you hand over"), "it was reminded once");
        // Stop while Build it waits for its OK: nothing more starts
        AutopilotChats.local(use("finish_step", obj("output", obj("line", "Birds fly"))), use("finish_step", obj("output", obj("good", true))));
        String rid2 = ok(W + "/" + id + "/run", obj("inputs", obj("topic", "birds"))).get("run").str("id");
        eq(rest(rid2).get("run").get("nodes").get("n5").str("state"), "approval");
        JsonValue s = ok(W + "/runs/" + rid2 + "/stop", obj()).get("run");
        eq(s.str("state"), "stopped", s);
        eq(s.get("nodes").get("n5").str("state"), "stopped", s.get("nodes"));
        check(Support.status("POST", W + "/runs/" + rid2 + "/approve", obj("node", "n5")) == 409, "a stopped run takes no OK");
    }
}
