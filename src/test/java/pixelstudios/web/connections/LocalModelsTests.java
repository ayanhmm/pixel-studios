package pixelstudios.web.connections;

import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Proc;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.util.List;

import static pixelstudios.web.connections.LocalRun.model;
import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: local_models. */
final class LocalModelsTests {
    private LocalModelsTests() {}

    /**
     * Connections → Locally hosted: a model folder with pixel-host.json is read, added through the API, started by the
     * studio, tested for its role (voice, word timing, renderer), stopped, and stopped when idle; bad entries refused.
     */
    static void localModels(Ctx ctx) {
        LocalRun run = new LocalRun(ctx);
        addVoice(run);
        LocalHeardTests.heard(run);
        LocalEntriesTests.entries(run);
        LocalScenesTests.scenes(run);
        LocalQueueTests.queued(run);
        LocalVoiceTests.voices(run);
        for (J x : List.of(run.voice, run.timing, run.renderer))
            testsupport.helpers.Api.delete("/api/local-models/" + x.str("id"));   // stops it; its folder stays
        check(Files.exists(run.folder.resolve("serve.py")) && !state().get("local_models").truthy());
    }

    /** The folder is read, the voice added, tested and stopped. */
    private static void addVoice(LocalRun run) {
        run.folder = run.ctx.data.resolve("models/stand-in");
        Text.write(run.folder.resolve("serve.py"), Fixtures.standInHost());
        int port = Proc.freePort();
        String python = Proc.must("python3", "-I", "-c", "import sys; print(sys.executable)").stdout().strip();
        Text.write(run.folder.resolve("pixel-host.json"), J.obj("name", "Stand-in voice", "role", "voice", "type", "service", "start", python + " serve.py --port {port}",
                "port", port, "health", "/health", "idle_minutes", 10, "start_timeout", 30, "languages", J.arr("en", "hi"), "voices", J.arr("v1", "v2")).toString());
        check(Files.isDirectory(run.ctx.data.resolve("models")));
        eq(post("/api/local-models/read-folder", J.obj("folder", "nope")), 400);
        J m = ok("/api/local-models/read-folder", J.obj("folder", "stand-in"));
        check(m.str("name").equals("Stand-in voice") && m.num("port") == port && m.get("voices").is(List.of("v1", "v2")) && m.str("folder_path").endsWith("models/stand-in"), m);
        J base = J.obj();
        for (String k : List.of("name", "role", "type", "start", "port", "health", "idle_minutes", "start_timeout", "languages", "voices")) base.put(k, m.get(k));
        base.put("folder", "stand-in");
        run.base = base;
        for (J bad : List.of(J.obj("port", 80), J.obj("port", testsupport.helpers.Env.PORT), J.obj("role", "wizard"), J.obj("type", "x"), J.obj("folder", "missing-folder"),
                J.obj("health", "health"), J.obj("name", ""), J.obj("folder", "", "start", "python3 x.py"))) {
            J body = base.copy();
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/local-models", body), 400, bad);
        }
        J v = ok("/api/local-models", base);
        run.voice = v;
        String vid = v.str("id");
        check(v.str("show_in").equals("audio") && v.str("status").equals("stopped") && !v.get("folder_missing").truthy(), v);
        eq(post("/api/local-models", run.entry("name", "Same port")), 400);   // one entry per port
        check(state().get("local_models").any(x -> x.str("id").equals(vid)));
        // Test starts it, speaks, and keeps the result
        J t = ok("/api/local-models/" + vid + "/test", J.obj("text", "Hello", "language", "en", "voice", "v2"));
        check(t.str("kind").equals("audio") && t.dbl("duration") > 0.9 && t.str("voice").equals("v2"), t);
        eq(Http.call("GET", "/user-data/" + t.str("file")).status(), 200);
        J st = model(vid);
        check(st.str("status").equals("running") && st.get("started_here").truthy() && st.get("last_test").get("ok").truthy(), st);
        eq(post("/api/local-models/" + vid + "/test", J.obj("voice", "bad")), 502);   // the host's own error is passed on
        check(testsupport.helpers.Api.get("/api/local-models/" + vid + "/log").str("log").contains("starting:"));   // what it printed, for when something goes wrong
        ok("/api/local-models/" + vid + "/stop");
        eq(model(vid).str("status"), "stopped");
        check(!Proc.listening(port), "the host should be stopped");
    }
}
