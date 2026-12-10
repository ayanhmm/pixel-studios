package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Env;
import testsupport.helpers.J;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static testsupport.helpers.Api.ok;

/** Talking to Auto-pilot's chats, and writing what the stand-in model answers. */
final class Ap {
    private Ap() {}

    static final String CHATS = "/api/autopilot/chats", SETTINGS = "/api/autopilot/settings";

    /** The model answers with these words. */
    static J say(String text) { return J.obj("text", text); }

    /** The model calls this tool. */
    static J use(String tool, Object args) { return J.obj("calls", J.arr(J.obj("name", tool, "args", args))); }

    /** The model's provider says "too many requests". */
    static J limited(String retryAfter) { return J.obj("status", 429, "headers", J.obj("retry-after", retryAfter)); }

    /** What the stand-in "on this Mac" answers next. */
    static void local(J... replies) { FakeLlm.script(Env.AP_LOCAL, replies); }

    /** What the stand-in paid provider answers next. */
    static void remote(J... replies) { FakeLlm.script(Env.AP_REMOTE, replies); }

    static List<J> localLog() { return FakeLlm.log(Env.AP_LOCAL); }
    static List<J> remoteLog() { return FakeLlm.log(Env.AP_REMOTE); }

    /** The body of the n-th request the local stand-in got (-1: the last). */
    static J body(int n) {
        List<J> log = localLog();
        return J.of(log).get(n).get("body");
    }

    /** Everything the local stand-in was sent, as one text. */
    static String allSent() { return J.of(localLog()).toString(); }

    /** The chat once it has come to rest. */
    static J until(Supplier<J> chat, String what) {
        return Api.waitFor(() -> {
            J c = chat.get();
            return List.of("done", "waiting", "stopped", "failed").contains(c.str("state")) && !c.truthy("running") && !c.truthy("queued") ? c : null;
        }, what, 30);
    }

    static J await(String cid) { return until(() -> Api.get(CHATS + "/" + cid), "chat " + cid); }

    /** A new chat, waited for. */
    static J chat(String text) { return await(ok(CHATS, J.obj("text", text)).str("id")); }

    /** One more message to a chat, waited for. */
    static J message(String cid, String text) {
        ok(CHATS + "/" + cid + "/message", J.obj("text", text));
        return await(cid);
    }

    /** The approval cards still waiting for an answer. */
    static List<J> open(J chat) { return chat.get("approvals").filter(a -> a.str("state").equals("open")); }

    /** The chat's log entries about one tool. */
    static List<J> ofTool(J chat, String tool) { return chat.get("log").filter(x -> x.opt("tool").is(tool)); }

    /** The last log entry about one tool. */
    static J lastOf(J chat, String tool) { return Support.last(ofTool(chat, tool)); }

    /** The tool steps by tool name (a later one wins). */
    static Map<String, J> steps(J chat) {
        Map<String, J> out = new LinkedHashMap<>();
        for (J x : chat.get("log"))
            if (x.opt("kind").is("step")) out.put(x.str("tool"), x);
        return out;
    }

    static String text(J entry) { return entry.has("text") ? entry.str("text") : ""; }

    static J lastEntry(J chat) { return chat.get("log").get(-1); }

    static J state() { return Api.get("/api/state"); }
}
