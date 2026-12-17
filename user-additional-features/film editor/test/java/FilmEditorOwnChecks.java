package addontests.filmeditor;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.charset.StandardCharsets;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the film_editor group: its own projects, of any files from the Mac. */
final class FilmEditorOwnChecks {
    private FilmEditorOwnChecks() {}

    static void ownProjects(TestContext ctx) {
        JsonValue fp = ok("/api/film-editor/projects", JsonValue.obj("name", "TEST film", "ratio", "landscape"));
        String pid = fp.str("id"), base = "/api/film-editor/projects/" + pid;
        Http.Res e = Support.post("/api/film-editor/projects", JsonValue.obj("name", "x", "ratio", "round"));
        check(e.status() == 400);
        Http.Res up = Support.raw("/api/film-editor/media?project=" + pid, Text.bytes(ctx.wide), "wide.mp4");
        JsonValue m = up.json();
        check(up.status() == 200 && m.get("media").str("kind").equals("video") && m.get("media").dbl("duration") > 2, m);
        e = Support.raw("/api/film-editor/media?project=" + pid, "nope".getBytes(StandardCharsets.UTF_8), "notes.txt");
        check(e.status() == 400);
        int st = Support.status("/" + m.str("url"));
        check(st == 200, st);
        JsonValue doc = Api.get(base).get("doc");
        JsonValue src = JsonValue.obj("media", m.get("media").str("id"));
        doc.put("media", JsonValue.arr(m.get("media")));
        doc.put("items", JsonValue.arr(JsonValue.obj("id", "it-a", "track", "v1", "src", src, "name", "Wide", "at", 0, "in", 0.5, "len", 1.5, "speed", 1, "volume", 100),
                JsonValue.obj("id", "it-b", "track", "v1", "src", src, "name", "Wide fast", "at", 1.5, "in", 0, "len", 1.0, "speed", 2, "volume", 100, "fade_out", 0.3)));
        ok(base, JsonValue.obj("doc", doc));
        check(Api.get("/api/film-editor/projects").get("projects").any(x -> x.str("id").equals(pid)));
        JsonValue ex = ok(base + "/export", JsonValue.obj());
        check(Math.abs(ex.dbl("duration") - 2.5) < 0.15, ex);
        Media.checkSpec(ctx.data.resolve(ex.str("file")), 1920, 1080);
        // (review 2026-12-11 #10) a second export (the same second or minute) keeps its own file; the first stays
        JsonValue ex2 = ok(base + "/export", JsonValue.obj());
        check(!ex2.str("file").equals(ex.str("file")) && java.nio.file.Files.isRegularFile(ctx.data.resolve(ex.str("file"))) && java.nio.file.Files.isRegularFile(ctx.data.resolve(ex2.str("file"))), ex.str("file"), ex2.str("file"));
        Api.delete(base);
        st = Support.status(base);
        check(st == 404);
    }
}
