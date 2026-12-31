package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.util.List;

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
        int rp = Programs.freePort();
        JsonValue ren = ok("/api/local-models", run.entry("name", "Stand-in renderer", "role", "render", "port", rp, "show_in", "audio"));
        run.renderer = ren;
        String renId = ren.str("id");
        eq(ren.str("show_in"), "render", ren);   // the role decides the section (renderers apart from generators, 2026-11-30); show_in is ignored
        JsonValue tr = ok("/api/local-models/" + renId + "/test");
        check(tr.str("kind").equals("video") && Math.abs(tr.dbl("duration") - 2) < 0.2, tr);
        eq(Http.call("GET", "/user-data/" + tr.str("file")).status(), 200);
        // a background remover (role cutout): in Connections → Background removal; its Test cuts the sample apple out
        JsonValue cu = ok("/api/local-models", run.entry("name", "Stand-in cutout", "role", "cutout", "port", Programs.freePort()));
        String cuId = cu.str("id");
        eq(cu.str("show_in"), "background-removal", cu);
        JsonValue tc = ok("/api/local-models/" + cuId + "/test");
        check(tc.get("ok").isTrue() && tc.str("kind").equals("image") && tc.str("file").endsWith("-cutout.png"), tc);
        eq(Http.call("GET", "/user-data/" + tc.str("file")).status(), 200);   // its result is shown in the card
        eq(state().get("sites").byId(cuId).str("kind"), "background-removal");
        testsupport.helpers.Api.delete("/api/local-models/" + cuId);
        // (2026-12-31) a scorer (role score): its Test sends the sample picture with a description, or the sample voice when it scores sound only
        for (boolean sound : new boolean[] {false, true}) {
            JsonValue sc = ok("/api/local-models", run.entry("name", "Stand-in scorer " + sound, "role", "score", "port", Programs.freePort(), "media", sound ? List.of("audio") : List.of("image", "video")));
            JsonValue ts = ok("/api/local-models/" + sc.str("id") + "/test");
            check(ts.get("ok").isTrue() && ts.str("kind").equals("score") && ts.dbl("score") == 0.73 && ts.str("message").contains(sound ? "voice" : "apple"), ts);
            testsupport.helpers.Api.delete("/api/local-models/" + sc.str("id"));
        }
        // a page-type entry with no start command: started elsewhere, so the studio only checks it
        JsonValue pg = ok("/api/local-models", JsonValue.obj("name", "Some web UI", "role", "image", "type", "page", "port", Programs.freePort(), "start", "", "folder", "", "page_path", "/", "health", "/health"));
        eq(Http.call("POST", "/api/local-models/" + pg.str("id") + "/start").status(), 502);   // nothing there, no start command
        testsupport.helpers.Api.delete("/api/local-models/" + pg.str("id"));
        // a start command that fails shows its log
        JsonValue bad = ok("/api/local-models", run.entry("name", "Broken", "port", Programs.freePort(), "start", "echo oops-it-broke; exit 3"));
        Http.Res d = Http.call("POST", "/api/local-models/" + bad.str("id") + "/start");
        check(d.status() == 502 && d.error().contains("oops-it-broke"), d);
        testsupport.helpers.Api.delete("/api/local-models/" + bad.str("id"));
        // stopped when idle (the watcher looks every 15 s)
        String vid = run.voice.str("id"), tiId = run.timing.str("id");
        ok("/api/local-models", JsonValue.obj("id", vid, "idle_minutes", 0.05));
        ok("/api/local-models/" + vid + "/start");
        waitFor(() -> model(vid).str("status").equals("stopped"), "idle stop", 60);
        // every entry is also a site of its role's kind: a project can be made on a local renderer, which then can't be removed
        JsonValue sites = state().get("sites");
        check(sites.byId(renId).str("kind").equals("render") && sites.byId(renId).get("local").truthy() && sites.byId(tiId).str("kind").equals("captions")
                && sites.byId(vid).str("kind").equals("audio"));
        // a local renderer's watermark areas and marked times, like a video site's: new projects on it start cropped and trimmed
        ok("/api/sites/" + renId + "/watermarks", JsonValue.obj("areas", JsonValue.arr(JsonValue.obj("label", "logo", "x", 80, "y", 90, "w", 20, "h", 10)), "times", JsonValue.arr(JsonValue.obj("from", 0, "to", 0.5))));
        JsonValue rs = state().get("sites").byId(renId);
        check(rs.get("watermarks_own").truthy() && rs.get("watermarks").get(0).str("label").equals("logo") && rs.get("times").truthy() && rs.dbl("trim_start") == 0.5, rs);
        JsonValue lp = ok("/api/projects", JsonValue.obj("name", "On my Mac", "topic", "t", "site", renId, "format", "vertical"));
        run.project = lp;
        check(lp.get("crop").dbl("bottom") >= 10 || lp.get("crop").dbl("right") >= 20, lp.get("crop"));   // cut away from the start
        eq(post("/api/projects", JsonValue.obj("name", "Voice as site", "topic", "t", "site", vid, "format", "vertical")), 400);   // a voice doesn't make videos
        d = Http.call("DELETE", "/api/local-models/" + renId);
        check(d.status() == 400 && d.error().contains("On my Mac"), d);
        eq(post("/api/local-models", JsonValue.obj("id", renId, "role", "voice")), 400);   // its role can't change while a project uses it
    }
}
