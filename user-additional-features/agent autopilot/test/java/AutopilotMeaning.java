package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;

/** Part of `autopilot` (2026-12-13): search_catalog finds by meaning when the studio can (the semantic search add-on with an
 *  embedder), through the studio's own Catalog search; skipped when that add-on isn't there. */
final class AutopilotMeaning {
    private AutopilotMeaning() {}

    static void byMeaning(TestContext ctx, String cid) {
        if (Http.call("GET", "/api/semantic-index").status() != 200) return;   // search by meaning isn't installed
        Text.write(ctx.data.resolve("models/ap-embed/serve.py"), Fixtures.fakeEmbedder());
        String python = Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        String eid = ok("/api/local-models", JsonValue.obj("name", "TEST AP embedder", "role", "embedder", "type", "service", "start", python + " serve.py --port {port}",
                "port", Programs.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", "ap-embed")).str("id");
        JsonValue pic = ok("/api/images/code", JsonValue.obj("name", "AP Seaside", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"blue\"/></svg>"));
        ok("/api/images/" + pic.str("id"), JsonValue.obj("description", "ocean waves on a beach"));
        ok("/api/semantic-index", JsonValue.obj("provider", eid));
        waitFor(() -> { JsonValue s = Api.get("/api/semantic-index"); return s.num("indexed") == s.num("total") && !s.truthy("syncing"); }, "the index to catch up", 90);
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "the sea", "kind", "images")), AutopilotChats.say("Found it."));
        JsonValue c = AutopilotChats.message(cid, "find a picture of the sea");
        String d = AutopilotChats.lastOf(c, "search_catalog").str("detail");
        check(d.startsWith("Found by meaning") && d.contains(pic.str("id")) && d.contains("1 marked close"), d.substring(0, Math.min(400, d.length())));
        ok("/api/semantic-index", JsonValue.obj("provider", ""));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "the sea", "kind", "images")), AutopilotChats.say("By words."));
        c = AutopilotChats.message(cid, "find it again");
        check(!AutopilotChats.lastOf(c, "search_catalog").str("detail").startsWith("Found by meaning"), "off: back to words");
        ok("/api/local-models/" + eid + "/stop");
        Api.delete("/api/local-models/" + eid);
        Api.delete("/api/images/" + pic.str("id"));
    }
}
