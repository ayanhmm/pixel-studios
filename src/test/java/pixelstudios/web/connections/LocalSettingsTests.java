package pixelstudios.web.connections;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;

import static pixelstudios.web.connections.LocalRun.model;
import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** (2026-12-30) Part of local_models: a model's own settings (offered by its pixel-host.json, kept on its entry, given to its
 *  program), its memory line, and a model whose program runs from the app: its folder needs no file of the app's. */
final class LocalSettingsTests {
    private LocalSettingsTests() {}

    static void settings(LocalRun run) {
        Path dir = run.ctx.data.resolve("models/own-settings");
        Text.write(dir.resolve("serve.py"), """
                import http.server, json, os, sys
                class H(http.server.BaseHTTPRequestHandler):
                    def log_message(self, *a): pass
                    def do_GET(self):
                        b = json.dumps({"ok": True}).encode(); self.send_response(200); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
                open("began.txt", "a", newline="\\n").write(os.environ.get("PS_SET_MEMORY", "none") + "\\n")
                http.server.HTTPServer(("127.0.0.1", int(sys.argv[1])), H).serve_forever()
                """);
        JsonValue memory = JsonValue.obj("key", "memory", "name", "Memory", "default", "low", "choices", JsonValue.arr(
                JsonValue.obj("value", "low", "name", "Low"), JsonValue.obj("value", "fast", "name", "Faster", "needs_gb", 3)));
        Text.write(dir.resolve("pixel-host.json"), JsonValue.obj("name", "Own settings", "needs_gb", 1.5, "settings", JsonValue.arr(memory, JsonValue.obj("key", "BAD KEY"))).toString());
        String python = Programs.must("python3", "-I", "-c", "import sys; print(sys.executable)").stdout().strip();
        JsonValue m = ok("/api/local-models", JsonValue.obj("name", "TEST own settings", "role", "other", "type", "service", "folder", "own-settings", "port", Programs.freePort(), "start", python + " serve.py {port}", "start_timeout", 30));
        String id = m.str("id"), at = "/api/local-models/" + id;
        try {
            check(m.get("own_settings").size() == 1 && m.get("own_settings").get(0).is("value", "low"), m);
            check(Api.get(at + "/memory").dbl("needs_gb") == 1.5 && Api.get(at + "/memory").has("free_gb"), Api.get(at + "/memory"));
            ok(at + "/start");
            for (JsonValue bad : java.util.List.of(JsonValue.obj("memory", "huge"), JsonValue.obj("colour", "red"))) eq(post("/api/local-models", JsonValue.obj("id", id, "settings", bad)), 400, bad);
            ok("/api/local-models", JsonValue.obj("id", id, "settings", JsonValue.obj("memory", "fast")));
            check(model(id).get("own_settings").get(0).is("value", "fast") && Api.get(at + "/memory").dbl("needs_gb") == 3, model(id));
            check(model(id).str("status").equals("running"), "a change doesn't stop it at once");
            ok(at + "/start");   // used within the last few seconds: left running as it is
            eq(Text.read(dir.resolve("began.txt")), "low\n");
            try { Thread.sleep(5300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            ok(at + "/start");
            eq(Text.read(dir.resolve("began.txt")), "low\nfast\n");
        } finally { Api.delete(at); }
        // the app's own Qwen program: a folder with nothing of the app's in it is enough, and an old copy there is not used
        // (2027-01-01) a connected model keeps the logo its folder's name or its own pixel-host.json says; a name that is no file's is none
        for (String[] c : new String[][]{{"hyperframes-render", "{}", "hyperframes"}, {"own-settings", "{\"logo\": \"google\"}", "/graphics/company-logos/google.png"}, {"own-settings", "{\"logo\": \"../google\"}", ""}}) {   // (2027-01-02) Google's is kept once, with the studio
            Path f = run.ctx.data.resolve("models/" + c[0]);
            try { Files.createDirectories(f); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            Text.write(f.resolve("pixel-host.json"), c[1]);
            JsonValue one = ok("/api/local-models", JsonValue.obj("name", "TEST logo", "role", "render", "type", "service", "folder", c[0], "port", Programs.freePort()));
            try { eq(model(one.str("id")).str("icon"), c[2].isEmpty() || c[2].startsWith("/") ? c[2] : "/addons/locally-hosted-models/logos/" + c[2] + ".png"); } finally { Api.delete("/api/local-models/" + one.str("id")); }
        }
        Path q = run.ctx.data.resolve("models/qwen3-tts-voice");
        try { Files.createDirectories(q); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        JsonValue read = ok("/api/local-models/read-folder", JsonValue.obj("folder", "qwen3-tts-voice"));
        check(read.str("start").contains("{hosts}/qwen3-tts-voice/serve.py"), read);
        Text.write(q.resolve("pixel-host.json"), "{\"name\": \"old copy\", \"start\": \"python serve.py\"}");
        check(!ok("/api/local-models/read-folder", JsonValue.obj("folder", "qwen3-tts-voice")).is("name", "old copy"));
    }
}
