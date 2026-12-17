package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: watcher. */
final class WatcherTests {
    private WatcherTests() {}

    private static JsonValue first(JsonValue r) { return VideoHelp.clip(r.str("id"), 0); }

    /** Put a download in the inbox, tagged with where it came from (no addresses: no tag). */
    private static Path drop(Path inbox, String name, Path src, String... urls) {
        Path f = VideoHelp.drop(inbox.resolve(name), src);
        if (urls.length > 0) Media.tag(f, urls);
        return f;
    }

    static void watcher(TestContext ctx) {
        Path inbox = ctx.data.resolve("downloads");
        JsonValue k = Api.newReel("cinematic-nature", "K reel");       // kling
        JsonValue p = Api.newReel("funny-animals", "P reel");          // pixverse
        JsonValue a = Api.newReel("anime-shorts", "U reel");           // seedance, gets the untagged one
        for (JsonValue r : List.of(k, p, a))
            ok("/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id") + "/await");
        Api.sleep(1.1);

        drop(inbox, "a_pix.mp4", ctx.tall, "https://media.pixverse.ai/v/1.mp4", "https://app.pixverse.ai/create");
        drop(inbox, "b_canva.mp4", ctx.tall, "https://export-download.canva.com/x.mp4", "https://www.canva.com/");
        drop(inbox, "c_kling.mp4", ctx.tall, "blob:https://app.klingai.com/abc");
        Api.waitFor(() -> first(k).get("status").is("ready") && first(p).get("status").is("ready"), "kling and pixverse pick-up");
        JsonValue kc = first(k), pc = first(p);
        check(kc.get("source_site").is("kling") && kc.get("original").is("downloads/kling/" + k.str("folder") + "/K reel - clip 1.mp4"), kc);
        eq(kc.get("source_name"), "c_kling.mp4");
        String kb = "/api/reels/" + k.str("id");
        // a clip and a project can carry a description (a note; never part of the prompt)
        JsonValue d = ok(kb + "/clips/" + kc.str("id"), JsonValue.obj("description", "hook shot"));
        check(d.get("description").is("hook shot") && !d.str("full_prompt").contains("hook shot"), d);
        eq(ok("/api/projects", JsonValue.obj("id", "cinematic-nature", "description", "Wildlife facts")).get("description"), "Wildlife facts");
        // files keep their names: renaming the video or reordering its clips only changes the records
        ok(kb + "/clips", JsonValue.obj("prompt", "second"));
        ok(kb, JsonValue.obj("title", "K reel renamed"));
        JsonValue k2 = reel(k.str("id"));
        ok(kb + "/order", JsonValue.obj("clip_ids", JsonValue.arr(k2.get("clips").get(1).get("id"), kc.get("id"))));
        JsonValue moved = reel(k.str("id")).get("clips").byId(kc.str("id"));
        eq(moved.get("original"), kc.get("original"), moved);
        check(Files.exists(ctx.data.resolve(kc.str("original"))) && reel(k.str("id")).get("folder").is(k.get("folder")));
        Api.delete(kb + "/clips/" + k2.get("clips").get(1).str("id"));
        check(pc.get("source_site").is("pixverse") && pc.get("source_page").is("https://app.pixverse.ai/create") && pc.get("source_manual").isFalse(), pc);
        check(Files.exists(inbox.resolve("b_canva.mp4")), "a download from an unused site must be left alone");
        eq(first(a).get("status"), "waiting");
        drop(inbox, "d_untagged.mp4", ctx.tall);
        Api.waitFor(() -> first(a).get("status").is("ready"), "untagged pick-up");
        JsonValue ac = first(a);
        check(ac.get("source_site").is("") && ac.str("original").startsWith("downloads/seedance-dreamina/" + a.str("folder") + "/"), ac);
        // untagged files are skipped when the setting is off; cancel stops waiting
        String ab = "/api/reels/" + a.str("id") + "/clips/" + ac.str("id");
        ok("/api/settings", JsonValue.obj("accept_unknown_source", false));
        ok(ab + "/await");
        Api.sleep(1.1);
        drop(inbox, "e_untagged.mp4", ctx.tall);
        scansPast(3);   // a download is taken after two scans see its size settle: three finished scans prove it wasn't
        check(Files.exists(inbox.resolve("e_untagged.mp4")) && first(a).get("status").is("waiting"), first(a));
        JsonValue c = ok(ab + "/cancel");
        eq(c.get("status"), "ready");
        ok("/api/settings", JsonValue.obj("accept_unknown_source", true));
        // an extra watched folder works too
        ok("/api/settings", JsonValue.obj("watch_folders", JsonValue.arr(ctx.extraWatch.toString())));
        ok(kb + "/clips/" + kc.str("id") + "/await");
        Api.sleep(1.1);
        Path f = drop(ctx.extraWatch, "k2.mp4", ctx.wide, "https://cdn.klingai.com/x.mp4");
        Api.waitFor(() -> first(k).get("source_name").is("k2.mp4") && first(k).get("status").is("ready"), "extra folder pick-up");
        check(!Files.exists(f));
        ok("/api/settings", JsonValue.obj("watch_folders", JsonValue.arr()));
    }

    /** Wait until the download watcher has finished n more scans (code review 2026-12-02 #37). */
    private static void scansPast(int n) {
        long start = Api.get("/api/watcher").num("scans");
        long t0 = System.currentTimeMillis();
        while (Api.get("/api/watcher").num("scans") < start + n) {
            check(System.currentTimeMillis() - t0 < 60_000, "the watcher stopped scanning");
            Api.sleep(0.2);
        }
    }
}
