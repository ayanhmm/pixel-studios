package addontests.filmeditor;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;

/** Part of the film_editor group: Compile again, a changed or new scene, captions, backup and Recently deleted. */
final class FilmEditorLaterChecks {
    private FilmEditorLaterChecks() {}

    private static boolean newInTheVideo(JsonValue d) { return d.get("notes").any(n -> n.str().contains("New in the video")); }

    private static boolean holdsScene(JsonValue doc, String scene) { return doc.get("items").any(x -> x.get("src").opt("scene").is(scene)); }

    static void afterTheEdit(TestContext ctx, String project, JsonValue r, String compiled, double cut) {
        String rid = r.str("id"), editor = "/api/film-editor/reel/" + rid;
        // Compile again: the compiled video is the Final video; the edit is kept, out of date
        Api.built(r);
        JsonValue rr = reel(rid);
        check(rr.str("final").equals(compiled) && rr.get("post").get("use").isFalse() && rr.get("post").truthy("stale") && !rr.truthy("final_compiled"), rr);
        // a scene trimmed after the edit: its piece keeps its place, its length fits
        String c1 = rr.get("clips").get(1).str("id");
        ok("/api/reels/" + rid + "/clips/" + c1, JsonValue.obj("edit", JsonValue.obj("start", 0, "end", 1.5)));
        JsonValue d3 = Api.get(editor);
        JsonValue s1 = d3.get("doc").get("items").find(x -> x.get("src").opt("scene").is(c1));
        check(s1.truthy("changed") && s1.dbl("len") <= 1.52 && Math.abs(s1.dbl("at") - cut) < 0.01 && d3.truthy("notes"), s1, d3.get("notes"));
        // a still of a scene, served
        JsonValue fr = ok("/api/film-editor/frame", JsonValue.obj("reel", rid, "src", JsonValue.obj("scene", c1), "t", 0.5));
        int st = Support.status("/" + fr.str("url"));
        check(st == 200, st);
        // forget the edit: laid out as Compile joins it again
        Api.delete(editor);
        JsonValue d4 = Api.get(editor);
        check(!d4.truthy("saved"), d4);
        // (later 2026-12-08) Overlay is above the scenes (the list is top to bottom), and every scene is known
        List<String> tracks = d4.get("doc").get("tracks").strs("id");
        check(tracks.subList(0, 2).equals(List.of("v2", "v1"))
                && d4.get("doc").get("scenes_seen").strs().stream().sorted().toList().equals(rr.get("clips").strs("id").stream().sorted().toList()), d4.get("doc"));
        // a scene the edit hasn't seen yet is pointed out once, and never put in by itself
        String c0 = rr.get("clips").get(0).str("id");
        JsonValue doc4 = d4.get("doc");
        doc4.put("items", doc4.get("items").filter(x -> !x.get("src").opt("scene").is(c1)));
        doc4.put("scenes_seen", JsonValue.arr(c0));
        ok(editor, JsonValue.obj("doc", doc4));
        JsonValue d5 = Api.get(editor);
        check(newInTheVideo(d5) && !holdsScene(d5.get("doc"), c1), d5.get("notes"));
        check(!newInTheVideo(Api.get(editor)));
        // a captioned version follows the Final video it was made from
        ok(editor + "/export");
        ok("/api/reels/" + rid, JsonValue.obj("captions", "site"));
        Path cap = ctx.data.resolve(reel(rid).str("final"));
        Http.Res up = Support.raw("/api/reels/" + rid + "/captions/upload", Text.bytes(cap), "captioned.mp4");
        JsonValue cr = up.json();
        check(up.status() == 200 && cr.get("captioned").str("status").equals("ready") && !cr.get("captioned").truthy("stale")
                && cr.get("captioned").str("from").startsWith(reel(rid).str("final") + "|"), cr.opt("captioned"));
        check(ok(editor + "/use", JsonValue.obj("edited", false)).get("reel").get("captioned").truthy("stale"));
        check(!ok(editor + "/use", JsonValue.obj("edited", true)).get("reel").get("captioned").truthy("stale"));
        backupAndBin(ctx, project, rid, fr);
    }

    /** The edit's own files (a still) go into a backup with the video, and into Recently deleted with it and back. */
    private static void backupAndBin(TestContext ctx, String project, String rid, JsonValue still) {
        JsonValue bk = ok("/api/backup/export", JsonValue.obj("projects", JsonValue.arr(project), "media", true));
        try (ZipFile z = new ZipFile(ctx.data.resolve(bk.str("file")).toFile())) {
            ZipEntry entry = z.getEntry("backup.json");
            check(entry != null, "no backup.json in the backup");
            JsonValue man = JsonValue.parse(new String(z.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
            List<String> own = man.get("files").keys().stream().filter(n -> n.startsWith("film-editor/video-" + rid + "/")).toList();
            check(!own.isEmpty() && own.stream().allMatch(n -> man.get("files").str(n).equals("reel:" + rid)) && own.stream().allMatch(n -> z.getEntry(n) != null), own);
        } catch (IOException e) {
            throw new AssertionError("cannot read the backup: " + e);
        }
        Support.delete(ctx.data.resolve(bk.str("file")));
        Api.delete("/api/reels/" + rid);
        check(!Files.exists(ctx.data.resolve("film-editor/video-" + rid)));
        JsonValue item = Api.get("/api/bin").get("items").find(x -> x.opt("meta").opt("id").is(rid));
        check(item.get("files").contains("film-editor/video-" + rid), item);
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(item.str("id"))));
        int st = Support.status("/" + still.str("url"));
        check(st == 200, st);
    }
}
