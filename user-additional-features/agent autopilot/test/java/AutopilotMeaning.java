package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Proc;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;

/** Part of `autopilot` (2026-12-13): search_catalog finds by meaning when the studio can (the semantic search add-on with an
 *  embedder), through the studio's own Catalog search; skipped when that add-on isn't there. */
final class AutopilotMeaning {
    private AutopilotMeaning() {}

    static void byMeaning(Ctx ctx, String cid) {
        Path fake = Env.ROOT.resolve("user-additional-features/semantic search/test/resources/fake_embedder.py");
        if (!Files.exists(fake) || Http.call("GET", "/api/semantic-index").status() != 200) return;
        Text.write(ctx.data.resolve("models/ap-embed/serve.py"), Text.read(fake));
        String python = Proc.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        String eid = ok("/api/local-models", J.obj("name", "TEST AP embedder", "role", "embedder", "type", "service", "start", python + " serve.py --port {port}",
                "port", Proc.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", "ap-embed")).str("id");
        J pic = ok("/api/images/code", J.obj("name", "AP Seaside", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"blue\"/></svg>"));
        ok("/api/images/" + pic.str("id"), J.obj("description", "ocean waves on a beach"));
        ok("/api/semantic-index", J.obj("provider", eid));
        waitFor(() -> { J s = Api.get("/api/semantic-index"); return s.num("indexed") == s.num("total") && !s.truthy("syncing"); }, "the index to catch up", 90);
        Ap.local(Ap.use("search_catalog", J.obj("query", "the sea", "kind", "images")), Ap.say("Found it."));
        J c = Ap.message(cid, "find a picture of the sea");
        String d = Ap.lastOf(c, "search_catalog").str("detail");
        check(d.startsWith("Found by meaning") && d.contains(pic.str("id")) && d.contains("1 marked close"), d.substring(0, Math.min(400, d.length())));
        ok("/api/semantic-index", J.obj("provider", ""));
        Ap.local(Ap.use("search_catalog", J.obj("query", "the sea", "kind", "images")), Ap.say("By words."));
        c = Ap.message(cid, "find it again");
        check(!Ap.lastOf(c, "search_catalog").str("detail").startsWith("Found by meaning"), "off: back to words");
        ok("/api/local-models/" + eid + "/stop");
        Api.delete("/api/local-models/" + eid);
        Api.delete("/api/images/" + pic.str("id"));
    }
}
