package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import static addontests.autopilot.AutopilotChats.use;
import static addontests.autopilot.AutopilotWorkflowTests.W;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.JsonValue.arr;
import static testsupport.helpers.JsonValue.obj;

/**
 * Part of the test group autopilot_workflows (2026-12-27): a step with fresh eyes that reads line by line. The lines are
 * kept from it until it says what it expects; what it said goes back to the writer; the next reader is a new chat that
 * knows of no earlier try; both story starters have the script, the reader and the loop between them.
 */
final class AutopilotFreshReaderChecks {
    private AutopilotFreshReaderChecks() {}

    private static JsonValue read(boolean swipe, String expect) { return use("next_line", obj("swipe", swipe, "expect", expect, "why", "because")); }

    static void freshReader() {
        starters();
        JsonValue reader = obj("id", "n3", "kind", "step", "name", "Reader", "instruction", "Judge it.", "groups", arr(), "guides", arr("gd-359c6b9a104ef576"), "fresh", true, "one_by_one", "lines",
            "inputs", arr(obj("from", "n2", "field", "lines")), "output", arr(obj("name", "ok", "type", "boolean", "required", true), obj("name", "notes", "type", "text", "required", false)));
        JsonValue nodes = arr(
            obj("id", "n1", "kind", "start", "name", "Start", "x", 0, "y", 0),
            obj("id", "n2", "kind", "step", "name", "Script", "instruction", "Write it.", "groups", arr("reading"), "inputs", arr(obj("from", "n1", "field", "topic")), "output", arr(obj("name", "lines", "type", "list", "required", true))),
            reader,
            obj("id", "n4", "kind", "condition", "name", "OK?", "from", "n3", "field", "ok", "op", "is", "value", "true"),
            obj("id", "n5", "kind", "step", "name", "Next", "instruction", "Go on.", "groups", arr("reading"), "inputs", arr(obj("from", "n2", "field", "lines")), "output", arr(obj("name", "done", "type", "boolean", "required", true))));
        JsonValue links = arr(obj("from", "n1", "to", "n2"), obj("from", "n2", "to", "n3"), obj("from", "n3", "to", "n4"), obj("from", "n4", "to", "n5", "when", "yes"),
            obj("from", "n4", "to", "n2", "when", "no", "back", true, "max", 3, "at_limit", "go on"));
        String id = ok(W, obj("name", "Fresh flow", "inputs", arr(obj("name", "topic", "type", "text", "required", true)))).get("workflow").str("id");
        try {
            JsonValue saved = ok(W + "/" + id, obj("nodes", nodes, "links", links));
            check(saved.get("alerts").all(a -> !a.str("level").equals("must") && !a.str("text").contains("guide")), "no tools is right for fresh eyes, and its guide comes with Auto-pilot", saved.get("alerts"));
            JsonValue wrong = ok(W + "/" + id, obj("nodes", nodes.map(n -> n.str("id").equals("n3") ? n.with("one_by_one", "words", "groups", arr("reading")) : n))).get("alerts");
            check(wrong.any(a -> a.str("level").equals("must") && a.str("text").contains("line by line")) && wrong.any(a -> a.str("text").contains("fresh eyes but has tools")), wrong);
            ok(W + "/" + id, obj("nodes", nodes));
            AutopilotChats.local(
                use("finish_step", obj("output", obj("lines", arr("ZZ-FIRST he waits", "ZZ-SECOND she never comes")))),
                use("finish_step", obj("output", obj("ok", true))),                       // refused: nothing read yet
                use("next_line", obj()), use("next_line", obj()),                         // the second is refused: it says nothing
                read(true, "she never comes"), read(false, "nothing"),
                use("finish_step", obj("output", obj("ok", false, "notes", "I guessed it"))),
                use("finish_step", obj("output", obj("lines", arr("ZZ-NEW he leaves first")))),
                use("next_line", obj()), read(false, "nothing"),
                use("finish_step", obj("output", obj("ok", true))),
                use("finish_step", obj("output", obj("done", true))));
            String rid = ok(W + "/" + id + "/run", obj("inputs", obj("topic", "ZZ-BRIEF a sad wait"))).get("run").str("id");
            JsonValue run = AutopilotWorkflowTests.rest(rid).get("run"), step = run.get("nodes").get("n3");
            eq(run.str("state"), "done", run);
            eq(step.get("chats").size(), 2, "a new chat for each reader");
            java.util.List<JsonValue> sent = AutopilotChats.localLog();
            String first = sent.get(1).toString(), beforeSecond = sent.get(4).toString(), rewrite = sent.get(7).toString(), second = sent.get(8).toString();
            check(first.contains("fresh eyes") && first.contains("next_line") && first.contains("Would I swipe here?"), "its own short instructions, and the guide", first);
            check(!first.contains("ZZ-BRIEF") && !first.contains("ZZ-FIRST") && !first.contains("studio_overview"), "not the brief, the lines or the studio's instructions", first);
            check(beforeSecond.contains("ZZ-FIRST") && !beforeSecond.contains("ZZ-SECOND"), "the next line only after it said what it expects");
            check(rewrite.contains("would swipe (because); expected next: she never comes") && rewrite.contains("I guessed it"), "the writer gets its reading", rewrite);
            check(second.contains("next_line") && !second.contains("try 2") && !second.contains("I guessed it") && !second.contains("ZZ-"), "the second reader knows of no first one", second);
            check(Api.get(W + "/runs/" + rid + "/combined").get("log").any(x -> x.str("text").contains("Would swipe here; expects: she never comes")), "its log says it in words");
        } finally {
            Api.delete(W + "/" + id);
        }
    }

    private static void starters() {
        for (String s : new String[] {"wf-make-a-video", "wf-make-a-short-from-an-idea"}) {
            JsonValue r = Api.get(W + "/" + s), w = r.get("workflow");
            eq(r.get("alerts").size(), 0, r.get("alerts"));
            JsonValue reader = w.get("nodes").find(n -> n.str("name").equals("Fresh reader"));
            check(reader.truthy("fresh") && reader.str("one_by_one").equals("lines") && reader.get("groups").size() == 0 && reader.get("guides").size() == 1, reader);
            check(w.get("links").any(l -> l.truthy("back") && l.num("max") == 3 && l.str("at_limit").equals("go on")), "the loop has its limit", w.get("links"));
        }
    }
}
