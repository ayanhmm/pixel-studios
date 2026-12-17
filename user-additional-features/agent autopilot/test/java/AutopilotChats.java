package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static testsupport.helpers.Api.ok;

/** Talking to Auto-pilot's chats, and writing what the stand-in model answers. */
final class AutopilotChats {
    private AutopilotChats() {}

    static final String CHATS = "/api/autopilot/chats", SETTINGS = "/api/autopilot/settings";

    /** The model answers with these words. */
    static JsonValue say(String text) { return JsonValue.obj("text", text); }

    /** The model calls this tool. */
    static JsonValue use(String tool, Object args) { return JsonValue.obj("calls", JsonValue.arr(JsonValue.obj("name", tool, "args", args))); }

    /** The model's provider says "too many requests". */
    static JsonValue limited(String retryAfter) { return JsonValue.obj("status", 429, "headers", JsonValue.obj("retry-after", retryAfter)); }

    /** What the stand-in "on this Mac" answers next. */
    static void local(JsonValue... replies) { FakeLlm.script(TestEnvironment.AP_LOCAL, replies); }

    /** What the stand-in paid provider answers next. */
    static void remote(JsonValue... replies) { FakeLlm.script(TestEnvironment.AP_REMOTE, replies); }

    static List<JsonValue> localLog() { return FakeLlm.log(TestEnvironment.AP_LOCAL); }
    static List<JsonValue> remoteLog() { return FakeLlm.log(TestEnvironment.AP_REMOTE); }

    /** The body of the n-th request the local stand-in got (-1: the last). */
    static JsonValue body(int n) {
        List<JsonValue> log = localLog();
        return JsonValue.of(log).get(n).get("body");
    }

    /** Everything the local stand-in was sent, as one text. */
    static String allSent() { return JsonValue.of(localLog()).toString(); }

    /** The chat once it has come to rest. */
    static JsonValue until(Supplier<JsonValue> chat, String what) {
        return Api.waitFor(() -> {
            JsonValue c = chat.get();
            return List.of("done", "waiting", "stopped", "failed").contains(c.str("state")) && !c.truthy("running") && !c.truthy("queued") ? c : null;
        }, what, 30);
    }

    static JsonValue await(String cid) { return until(() -> Api.get(CHATS + "/" + cid), "chat " + cid); }

    /** A new chat, waited for. */
    static JsonValue chat(String text) { return await(ok(CHATS, JsonValue.obj("text", text)).str("id")); }

    /** One more message to a chat, waited for. */
    static JsonValue message(String cid, String text) {
        ok(CHATS + "/" + cid + "/message", JsonValue.obj("text", text));
        return await(cid);
    }

    /** The approval cards still waiting for an answer. */
    static List<JsonValue> open(JsonValue chat) { return chat.get("approvals").filter(a -> a.str("state").equals("open")); }

    /** The chat's log entries about one tool. */
    static List<JsonValue> ofTool(JsonValue chat, String tool) { return chat.get("log").filter(x -> x.opt("tool").is(tool)); }

    /** The last log entry about one tool. */
    static JsonValue lastOf(JsonValue chat, String tool) { return Support.last(ofTool(chat, tool)); }

    /** The tool steps by tool name (a later one wins). */
    static Map<String, JsonValue> steps(JsonValue chat) {
        Map<String, JsonValue> out = new LinkedHashMap<>();
        for (JsonValue x : chat.get("log"))
            if (x.opt("kind").is("step")) out.put(x.str("tool"), x);
        return out;
    }

    static String text(JsonValue entry) { return entry.has("text") ? entry.str("text") : ""; }

    static JsonValue lastEntry(JsonValue chat) { return chat.get("log").get(-1); }

    static JsonValue state() { return Api.get("/api/state"); }
}
