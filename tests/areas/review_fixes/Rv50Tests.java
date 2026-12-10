package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test group: rv50 (routes that had no test). */
final class Rv50Tests {
    private Rv50Tests() {}

    /**
     * Code review 2026-12-08 #50: routes that had no test: a clip's video read again (reprocess), a video's own
     * thumbnail uploaded and removed, and the film editor's progress while it exports.
     */
    static void rv50(Ctx ctx) {
        J p = Shared.project("TEST rv50");
        J r = Api.newReel(p.str("id"), "TEST rv50 v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            // reprocess: refused with no video yet; with one, it's read again and comes back as it was
            String c0 = r.get("clips").get(0).str("id"), c1 = r.get("clips").get(1).str("id");
            Http.Res refused = Http.call("POST", "/api/reels/" + rid + "/clips/" + c1 + "/reprocess", J.obj());
            check(refused.status() == 400 && refused.error().contains("No video"), refused);
            J first = Api.importAndWait(r, 0, ctx.tall);
            J d = ok("/api/reels/" + rid + "/clips/" + c0 + "/reprocess", J.obj());
            eq(d.str("status"), "processing", d);
            Api.waitFor(() -> List.of("ready", "error").contains(Api.clip(rid, c0).str("status")), "clip read again");
            J again = Api.clip(rid, c0);
            check(again.str("status").equals("ready") && again.truthy("file") && again.get("width").is(first.get("width")) && again.get("height").is(first.get("height"))
                    && Math.abs(again.dbl("duration") - first.dbl("duration")) < 0.05, first, again);
            // thumbnail: a picture uploaded is the video's own (not a text file); removed, it has none
            Http.Res text = Shared.send("/api/reels/" + rid + "/thumbnail/upload", "not a picture".getBytes(StandardCharsets.UTF_8), "notes.txt");
            check(text.status() == 400 && text.error().contains("picture"), text);
            d = Api.okRaw("/api/reels/" + rid + "/thumbnail/upload", Shared.png(ctx.tmp().resolve("rv50-thumb.png"), "blue", "640x360"));
            J t = reel(rid).opt("thumb");
            check(t.truthy() && t.truthy("file") && Files.isRegularFile(ctx.data.resolve(t.str("file"))), d, t);
            Api.delete("/api/reels/" + rid + "/thumbnail");
            check(!reel(rid).truthy("thumb"), reel(rid).opt("thumb"));
            // the film editor's progress: idle, working (with how far) while it exports, idle again after
            if (Api.addonThere("film-editor")) {
                Api.importAndWait(r, 1, ctx.tall);
                String progress = "/api/film-editor/progress/" + Text.quote("reel:" + rid);
                eq(Api.get(progress), J.obj("state", "idle"));
                Api.get("/api/film-editor/reel/" + rid);
                var done = new Shared.Background<>(() -> Http.call("POST", "/api/film-editor/reel/" + rid + "/export", J.obj()));
                List<J> seen = new ArrayList<>();
                while (done.alive()) {
                    J pr = Api.get(progress);
                    if (!pr.str("state").equals("idle")) seen.add(pr);
                    Api.sleep(0.02);
                }
                done.join(120);
                eq(done.result().status(), 200, done.result());
                check(!seen.isEmpty() && seen.stream().allMatch(x -> x.str("state").equals("working") && 0 <= x.dbl("percent") && x.dbl("percent") <= 99),
                        seen.subList(0, Math.min(3, seen.size())));
                eq(Api.get(progress), J.obj("state", "idle"));
            }
        } finally {
            Shared.drop(r, p);
        }
    }
}
