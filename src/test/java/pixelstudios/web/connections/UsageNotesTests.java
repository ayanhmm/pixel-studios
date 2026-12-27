package pixelstudios.web.connections;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;

import java.nio.file.Files;
import java.nio.file.Path;

import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: usage_notes (2026-12-27). Every built-in connection comes with notes; the owner's take their place and can be given back. */
final class UsageNotesTests {
    private UsageNotesTests() {}

    static void usageNotes(TestContext ctx) throws Exception {
        for (JsonValue s : state().get("sites").list())
            if (!s.truthy("custom") && !s.truthy("local")) check(s.truthy("usage_notes") && !s.truthy("usage_notes_own"), "no usage notes: " + s.str("id"));
        String kling = "/api/sites/kling/notes", builtIn = site("kling").str("usage_notes");
        JsonValue d = ok(kling, JsonValue.obj("usage_notes", "  Mine: only for rain.\r\nTwo a day.  "));
        eq(d.str("usage_notes"), "Mine: only for rain.\nTwo a day.");
        check(d.truthy("usage_notes_own") && d.str("usage_notes_default").equals(builtIn), d);
        ok("/api/sites/kling/limit", JsonValue.obj("reset", true));   // another setting of the site leaves them alone
        eq(site("kling").str("usage_notes"), "Mine: only for rain.\nTwo a day.");
        check(ok(kling, JsonValue.obj("usage_notes", "")).truthy("usage_notes_own") && site("kling").str("usage_notes").isEmpty(), "emptied on purpose stays empty");
        check(!ok(kling, JsonValue.obj("usage_notes", null)).truthy("usage_notes_own") && site("kling").str("usage_notes").equals(builtIn), "the built-in ones back");
        check(!ok(kling, JsonValue.obj("usage_notes", builtIn)).truthy("usage_notes_own"), "the same words are not the owner's own");
        for (JsonValue bad : new JsonValue[]{JsonValue.obj(), JsonValue.obj("usage_notes", 5), JsonValue.obj("usage_notes", "x".repeat(6001))}) eq(post(kling, bad), 400);
        eq(post("/api/sites/no-such/notes", JsonValue.obj("usage_notes", "x")), 404);
        models(ctx);
    }

    /** A model set up before its host had notes takes the ones of the app's host of that folder name; its folder's own win. */
    private static void models(TestContext ctx) throws Exception {
        Path folder = Files.createDirectories(ctx.data.resolve("models/goonj-voice"));
        JsonValue m = ok("/api/local-models", JsonValue.obj("name", "Notes voice", "role", "voice", "type", "service", "port", Programs.freePort(), "folder", folder.toString(), "start", "", "voices", JsonValue.arr("en_sameer")));
        String id = m.str("id");
        try {
            check(m.str("usage_notes").contains("en_sameer:") && !m.truthy("usage_notes_own"), m);
            check(site(id).str("usage_notes").contains("en_sameer:"), "the same on its row among the sites");
            m = ok("/api/local-models", JsonValue.obj("id", id, "usage_notes", "en_sameer: mine"));
            check(m.str("usage_notes").equals("en_sameer: mine") && m.truthy("usage_notes_own"), m);
            check(ok("/api/local-models", JsonValue.obj("id", id, "idle_minutes", 5)).str("usage_notes").equals("en_sameer: mine"), "its other settings leave them alone");
            eq(post("/api/sites/" + id + "/notes", JsonValue.obj("usage_notes", "x")), 400);   // kept with the model
            eq(post("/api/local-models", JsonValue.obj("id", id, "usage_notes", "x".repeat(6001))), 400);
            Files.writeString(folder.resolve("pixel-host.json"), "{\"usage_notes\": [\"one\", \"two\"]}");
            check(ok("/api/local-models", JsonValue.obj("id", id, "usage_notes", null)).str("usage_notes").equals("one\ntwo"), "its own folder's notes win");
        } finally {
            Files.deleteIfExists(folder.resolve("pixel-host.json"));
            Api.delete("/api/local-models/" + id);
            eq(Http.call("GET", "/api/state").status(), 200);
        }
    }

    private static JsonValue site(String id) { return state().get("sites").byId(id); }
}
