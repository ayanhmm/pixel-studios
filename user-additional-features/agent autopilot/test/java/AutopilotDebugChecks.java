package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.JsonValue.obj;

/** Part of test group autopilot_workflows: the debugging digests and raising issues (2026-12-21). */
final class AutopilotDebugChecks {
    private AutopilotDebugChecks() {}

    static final String DEBUG = "/api/autopilot/debug", ISSUES = "/api/autopilot/issues";

    /**
     * A done run's digest names its steps and their chats; a step chat's digest counts its failed tool steps (the refused
     * output and the tool outside its step) and says where it stood; a run is found by its workflow's name too, and a
     * failed run's verdict names the step it failed at; nothing found is 404, nothing asked is 400. Every starter workflow
     * comes without alerts. An issue is kept (with a 16-hex id) and, while issues.json holds the placeholder form, not
     * sent; a title and details are needed. The run route lists each step chat's open questions (asks).
     */
    static void debugAndIssues(String workflowId, String doneRun) {
        JsonValue r = Api.get(DEBUG + "/run?run=" + doneRun);
        check(r.str("id").equals(doneRun) && r.str("state").equals("done") && r.get("steps").size() >= 4 && !r.str("verdict").isEmpty(), "a run's digest", r);
        JsonValue draft = r.get("steps").find(s -> s.str("name").equals("Draft"));
        eq(draft.num("tries"), 2L, draft);
        check(draft.has("chat_digest"), "a step that was sent back carries its chat's digest", draft);
        JsonValue run = Api.get("/api/autopilot/workflows/runs/" + doneRun).get("run");
        String first = run.get("nodes").get("n2").get("chats").get(0).str();
        // the run page lists each step chat's open questions, so they can be answered there (none open in a done run)
        JsonValue sc = Api.get("/api/autopilot/workflows/runs/" + doneRun).get("chats").get(first);
        check(sc.has("asks") && sc.get("asks").size() == 0 && !sc.truthy("waiting"), "a step chat's open questions", sc);
        JsonValue c = Api.get(DEBUG + "/chat?chat=" + first);
        check(c.str("id").equals(first) && c.get("counts").num("failed") >= 2 && c.get("failures").size() >= 2, "the first Draft's two refused steps", c);
        check(c.get("workflow_run").str("run").equals(doneRun), "a step chat names its run", c);
        check(!c.str("verdict").isEmpty() && c.has("last_lines") && c.has("longest_gaps"), c);
        // by the workflow's name: its newest run (the stopped one); and the run that failed at a gate
        JsonValue byName = Api.get(DEBUG + "/run?run=" + URLEncoder.encode("Check flow", StandardCharsets.UTF_8));
        eq(byName.str("workflow"), workflowId, byName);
        JsonValue runs = Api.get("/api/autopilot/workflows/runs?workflow=" + workflowId).get("runs");
        JsonValue failed = runs.find(x -> x.str("state").equals("failed"));
        JsonValue f = Api.get(DEBUG + "/run?run=" + failed.str("id"));
        check(f.str("verdict").contains("Draft"), "a failed run's verdict names the step", f);
        check(Support.status("GET", DEBUG + "/chat?chat=" + URLEncoder.encode("no chat has these words qjxvk", StandardCharsets.UTF_8), null) == 404, "no such chat");
        check(Support.status("GET", DEBUG + "/run?run=run-0000000000000000", null) == 404, "no such run");
        check(Support.status("GET", DEBUG + "/chat", null) == 400, "say which chat");
        // every starter comes without alerts
        for (String s : new String[] {"wf-make-a-video", "wf-debug-a-chat-or-run", "wf-make-a-short-from-an-idea", "wf-tidy-new-pictures"}) {
            JsonValue w = Api.get("/api/autopilot/workflows").get("workflows").find(x -> x.str("id").equals(s));
            check(w.truthy("built_in") && w.get("alerts").num("must") == 0 && w.get("alerts").num("should") == 0, s, w);
        }
        // raising an issue: kept, not sent while the form is the placeholder
        JsonValue i = ok(ISSUES, obj("title", "Draft step refused its output", "details", "The first Draft's output was refused twice.", "source", first));
        check(i.str("id").matches("iss-[0-9a-f]{16}") && !i.truthy("sent") && i.str("status").contains("no issue form"), i);
        check(Api.get(ISSUES).get("issues").any(x -> x.str("id").equals(i.str("id"))), "listed");
        check(Support.status("POST", ISSUES, obj("details", "x")) == 400, "a title is needed");
        check(Support.status("POST", ISSUES, obj("title", "x")) == 400, "details are needed");
        check(Support.status("POST", ISSUES, obj("title", "x".repeat(121), "details", "y")) == 400, "a title of at most 120 characters");
    }
}
