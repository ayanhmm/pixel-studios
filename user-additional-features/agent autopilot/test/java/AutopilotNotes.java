package addontests.autopilot;

import testsupport.helpers.JsonValue;
import pixelstudios.web.addons.Support;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Auto-pilot reads the usage notes of the connections (2026-12-27): all of one kind, one connection, or a line each. */
final class AutopilotNotes {
    private AutopilotNotes() {}

    static void notes(String cid) {
        ok("/api/sites/elevenlabs/notes", JsonValue.obj("usage_notes", "Rachel: soft, for bedtime stories"));
        String audio = read(cid, JsonValue.obj("kind", "audio")), one = read(cid, JsonValue.obj("id", "kling")), all = read(cid, JsonValue.obj()), none = read(cid, JsonValue.obj("kind", "smells"));
        ok("/api/sites/elevenlabs/notes", JsonValue.obj("usage_notes", null));
        check(audio.contains("Rachel: soft") && !audio.contains("kling:"), Support.head(audio, 400));
        check(one.contains("kling:") && one.contains("Use it for:") && !one.contains("elevenlabs"), Support.head(one, 400));
        check(all.contains("kling:") && all.contains("elevenlabs:"), Support.head(all, 400));
        check(none.contains("The kinds:"), Support.head(none, 300));
        // a provider's: saved apart from its key, and with the provider's own form
        String p = "/api/autopilot/providers";
        String id = ok(p, JsonValue.obj("name", "Notes provider", "style", "openai", "url", "http://127.0.0.1:9/v1", "plan", "free", "preset", "groq", "models", JsonValue.arr())).get("provider").str("id");
        check(ok(p + "/" + id + "/notes", JsonValue.obj("usage_notes", "Only for titles")).truthy("usage_notes_own"), "kept");
        check(read(cid, JsonValue.obj("kind", "ai-agents")).contains("Only for titles"), "read");
        check(!ok(p + "/" + id + "/notes", JsonValue.obj("usage_notes", null)).str("usage_notes").isEmpty(), "providers.json's notes back");
        testsupport.helpers.Api.delete(p + "/" + id);
    }

    private static String read(String cid, JsonValue what) {
        AutopilotChats.local(AutopilotChats.use("connection_notes", what), AutopilotChats.say("Read."));
        return AutopilotChats.lastOf(AutopilotChats.message(cid, "which connection fits"), "connection_notes").str("detail");
    }
}
