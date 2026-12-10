package pixelstudios.web.basics;

import pixelstudios.web.backup.ZipFiles;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: one_file. */
final class OneFileTests {
    private OneFileTests() {}

    private static Http.Res inspect(byte[] zip) {
        return Http.raw("POST", "/api/backup/inspect", zip, Map.of("X-Filename", "one.zip"));
    }

    /**
     * Export as one file (2026-12-09): a project, or one video with its project's settings, as a backup zip; brought back
     * into a project that's already here, only its missing videos are added. Sign-ins never go in.
     */
    static void oneFile(Ctx ctx) {
        Path data = ctx.data;
        J p = ok("/api/projects", J.obj("name", "One File Test", "site", "kling"));
        String pid = p.str("id");
        J r1 = newReel(pid, "First of two", List.of("a fox")), r2 = newReel(pid, "Second of two", List.of("a hen"));
        String id1 = r1.str("id"), id2 = r2.str("id");
        for (J body : List.of(J.obj("videos", J.arr()), J.obj("videos", "x"), J.obj("videos", J.arr("no-such-video")),
                J.obj("videos", J.arr(id1), "projects", J.arr(pid)),
                J.obj("videos", J.arr(id1), "connections", true, "passphrase", "correct horse 123"))) {
            Http.Res e = Http.call("POST", "/api/backup/export", body);
            eq(e.status(), 400, body, e);
        }
        J d = ok("/api/backup/export", J.obj("videos", J.arr(id1), "label", "First / of two", "connections", false));
        check(d.str("name").startsWith("Pixel Studios – First of two ") && d.str("name").endsWith(".zip") && !d.str("name").contains("/"), d);
        check(d.num("projects") == 1 && d.num("videos") == 1 && d.num("connections") == 0, d);
        byte[] zipBytes = Text.bytes(data.resolve(d.str("file")));
        ZipFiles z = ZipFiles.open(zipBytes);
        J man = J.parse(z.text("backup.json"));
        List<String> names = z.names();
        check(man.str("scope").equals("videos") && man.get("videos").is(List.of(id1)) && man.get("projects").is(List.of(pid)), man);
        check(names.contains("work/projects/" + pid + ".json") && names.contains("work/reels/" + r1.str("folder") + "/reel.json"), names);
        check(names.stream().noneMatch(n -> n.startsWith("work/reels/" + r2.str("folder") + "/")), names);
        check(!names.contains("connections.enc") && names.stream().noneMatch(n -> n.startsWith("accounts/") || n.equals("youtube-client.json")));
        J whole = ok("/api/backup/export", J.obj("projects", J.arr(pid), "label", "One File Test"));
        check(whole.str("name").startsWith("Pixel Studios – One File Test ") && whole.num("videos") == 2, whole);
        check(!J.parse(ZipFiles.open(data.resolve(whole.str("file"))).text("backup.json")).has("scope"));
        Http.Res res = inspect(zipBytes);
        check(res.status() == 200 && res.json().str("scope").equals("videos"), res);
        J ins = res.json();
        eq(ins.get("projects"), J.arr(J.obj("id", pid, "name", "One File Test", "exists", true, "videos", 1, "new_videos", 0)), ins);
        testsupport.helpers.Api.delete("/api/reels/" + id1);   // gone from this Mac: the file brings it back into the project still here
        ins = inspect(zipBytes).json();
        eq(ins.get("projects").get(0).num("new_videos"), 1, ins);
        J got = ok("/api/backup/import", J.obj("token", ins.get("token"), "projects", J.arr(pid)));
        check(got.get("added").num("projects") == 0 && got.get("added").num("videos") == 1, got);
        List<J> back = state().get("reels").filter(x -> x.str("id").equals(id1));
        check(!back.isEmpty() && back.get(0).str("title").equals("First of two") && back.get(0).str("project").equals(pid), back);
        eq(state().get("reels").filter(x -> x.str("project").equals(pid)).size(), 2);
        testsupport.helpers.Api.delete("/api/reels/" + id1);
        testsupport.helpers.Api.delete("/api/reels/" + id2);
        testsupport.helpers.Api.delete("/api/projects/" + pid);
    }
}
