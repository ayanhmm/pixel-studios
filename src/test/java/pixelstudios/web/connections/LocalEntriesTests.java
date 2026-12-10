package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Proc;

import static pixelstudios.web.connections.LocalRun.model;
import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: the renderer, background remover and web page entries, idle stop, and entries as sites. */
final class LocalEntriesTests {
    private LocalEntriesTests() {}

    static void entries(LocalRun run) {
        int rp = Proc.freePort();
        J ren = ok("/api/local-models", run.entry("name", "Stand-in renderer", "role", "render", "port", rp, "show_in", "audio"));
        run.renderer = ren;
        String renId = ren.str("id");
        eq(ren.str("show_in"), "render", ren);   // the role decides the section (renderers apart from generators, 2026-11-30); show_in is ignored
        J tr = ok("/api/local-models/" + renId + "/test");
        check(tr.str("kind").equals("video") && Math.abs(tr.dbl("duration") - 2) < 0.2, tr);
        eq(Http.call("GET", "/user-data/" + tr.str("file")).status(), 200);
        // a background remover (role cutout): in Connections → Background removal; its Test cuts the sample apple out
        J cu = ok("/api/local-models", run.entry("name", "Stand-in cutout", "role", "cutout", "port", Proc.freePort()));
        String cuId = cu.str("id");
        eq(cu.str("show_in"), "background-removal", cu);
        J tc = ok("/api/local-models/" + cuId + "/test");
        check(tc.get("ok").isTrue() && tc.str("kind").equals("image") && tc.str("file").endsWith("-cutout.png"), tc);
        eq(Http.call("GET", "/user-data/" + tc.str("file")).status(), 200);   // its result is shown in the card
        eq(state().get("sites").byId(cuId).str("kind"), "background-removal");
        testsupport.helpers.Api.delete("/api/local-models/" + cuId);
        // a page-type entry with no start command: started elsewhere, so the studio only checks it
        J pg = ok("/api/local-models", J.obj("name", "Some web UI", "role", "image", "type", "page", "port", Proc.freePort(), "start", "", "folder", "", "page_path", "/", "health", "/health"));
        eq(Http.call("POST", "/api/local-models/" + pg.str("id") + "/start").status(), 502);   // nothing there, no start command
        testsupport.helpers.Api.delete("/api/local-models/" + pg.str("id"));
        // a start command that fails shows its log
        J bad = ok("/api/local-models", run.entry("name", "Broken", "port", Proc.freePort(), "start", "echo oops-it-broke; exit 3"));
        Http.Res d = Http.call("POST", "/api/local-models/" + bad.str("id") + "/start");
        check(d.status() == 502 && d.error().contains("oops-it-broke"), d);
        testsupport.helpers.Api.delete("/api/local-models/" + bad.str("id"));
        // stopped when idle (the watcher looks every 15 s)
        String vid = run.voice.str("id"), tiId = run.timing.str("id");
        ok("/api/local-models", J.obj("id", vid, "idle_minutes", 0.05));
        ok("/api/local-models/" + vid + "/start");
        waitFor(() -> model(vid).str("status").equals("stopped"), "idle stop", 60);
        // every entry is also a site of its role's kind: a project can be made on a local renderer, which then can't be removed
        J sites = state().get("sites");
        check(sites.byId(renId).str("kind").equals("render") && sites.byId(renId).get("local").truthy() && sites.byId(tiId).str("kind").equals("captions")
                && sites.byId(vid).str("kind").equals("audio"));
        // a local renderer's watermark areas and marked times, like a video site's: new projects on it start cropped and trimmed
        ok("/api/sites/" + renId + "/watermarks", J.obj("areas", J.arr(J.obj("label", "logo", "x", 80, "y", 90, "w", 20, "h", 10)), "times", J.arr(J.obj("from", 0, "to", 0.5))));
        J rs = state().get("sites").byId(renId);
        check(rs.get("watermarks_own").truthy() && rs.get("watermarks").get(0).str("label").equals("logo") && rs.get("times").truthy() && rs.dbl("trim_start") == 0.5, rs);
        J lp = ok("/api/projects", J.obj("name", "On my Mac", "topic", "t", "site", renId, "format", "vertical"));
        run.project = lp;
        check(lp.get("crop").dbl("bottom") >= 10 || lp.get("crop").dbl("right") >= 20, lp.get("crop"));   // cut away from the start
        eq(post("/api/projects", J.obj("name", "Voice as site", "topic", "t", "site", vid, "format", "vertical")), 400);   // a voice doesn't make videos
        d = Http.call("DELETE", "/api/local-models/" + renId);
        check(d.status() == 400 && d.error().contains("On my Mac"), d);
        eq(post("/api/local-models", J.obj("id", renId, "role", "voice")), 400);   // its role can't change while a project uses it
    }
}
