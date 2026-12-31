package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.ProgressReport;
import pixelstudios.videos.validation.ProgressReportValidator;
import pixelstudios.videos.ClipExport;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.http.Routes;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.Models;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.videos.Builds;
import pixelstudios.videos.Model;
import pixelstudios.videos.Progress;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** The /api routes. Everything that changes the model runs under Store.LOCK; network calls run outside it. */
public final class Api {
    private Api() {}

    /** How many scans of the download folders have finished; app.Main connects it to the watcher. */
    private static LongSupplier watcherScans = () -> 0L;

    public static void useWatcherScans(LongSupplier scans) { watcherScans = scans; }

    /** Routes answered outside the lock, in this order, before the locked ones: each waits on something slow. */
    private static final List<Routes> OUTSIDE_LOCK = List.of(
            BuildRoutes::route,   // the build queue: answered while a build runs
            FinishedCheckRoutes::route,   // the compiled video's checks: ffmpeg reads the whole video, so outside the lock
            AddOns::openApi,   // the installed open APIs (free online libraries): searches and saves wait on the site
            q -> q.is("POST", "videos", "upload") ? CatalogVideoRoutes.upload(q) : null,   // Catalog → Videos: converting takes a while
            CutoutRoutes::route,   // Remove background (a local model takes a moment; a site is waited for)
            CatalogSearchRoutes::route,   // the Catalog's one search: by meaning waits on the embedder
            SearchRoutes::route,   // (2026-12-16) the one search across every source: by meaning waits on the embedder
            ScoreRoutes::route,   // Accuracy score
            GenerateRoutes::route,   // a card's file got from a prompt (searching, downloading, scoring)
            VoiceSampleRoutes::route,   // (2026-12-31) voice samples: ffmpeg cuts a recording
            QueueRoutes::route,   // (2026-12-29) the waiting lines of work: a picture card in its connection's line, and the lines themselves
            FeatureFlagRoutes::route,   // (2026-12-21) Site Settings → Feature flags: reads add-on folders and one small file
            TagIdRoutes::route);   // (2026-12-21) each tag's id, for addresses that filter by tags (one small file)

    public static Response handle(Request q) throws IOException {
        // (2026-12-24) a tool past its time waiting for the person's word: answered first of all, before anything takes the lock
        // (saving waiting changes does), since the stuck tool may be the one holding it
        Response waiting = SlowToolRoutes.route(q);
        if (waiting != null) return waiting;
        boolean change = !q.method().equals("GET");
        if (q.is("POST", "save")) return Response.ok(Util.obj(Keys.SAVED, (long) StoreChanges.flush(), Keys.SAVED_AT, StoreChanges.savedAt()));
        if (change && !q.defer()) StoreChanges.flush();   // a real action (create, build, upload, delete…) saves everything waiting first
        StoreChanges.defer(change && q.defer());
        try {
            Response r;
            Layout.aliasBody(q.parts(), q.body());   // older field names (story_items, story_refs, pictures) still work
            Response t = SiteExtraRoutes.test(q);   // an open API's Test: asked outside the lock, so a slow answer never holds up the studio
            if (t != null) return t;
            List<String> pp = q.parts();   // how a Compile is going: answered while the build holds the lock
            if (q.method().equals("GET") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("progress")) return Response.ok(Progress.get(pp.get(1)));
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("progress")) {   // the page: getting ready (voices, scenes), or stopped
                ProgressReport report = ProgressReport.of(q.body());
                String bad = ProgressReportValidator.error(report);
                if (bad != null) return Response.err(400, bad);
                String video = pp.get(1);
                if (report.state().equals("beat")) { Progress.beat(video, report.run()); return Response.ok(Progress.get(video)); }   // still there (the answer says if it was cancelled meanwhile)
                if (report.state().equals("preparing") && Progress.takenByOther(video, report.run()))
                    return Response.err(409, "This video is already being made (in the build queue, building, or getting ready in another page). Wait for it, or cancel it on the Compiling page.");
                if (report.state().equals("preparing")) Progress.preparing(video, report.now(), report.percent(), report.steps(), report.run());
                else if (report.state().equals("cancelled")) Progress.cancel(video);
                else Progress.failed(video, report.error(), report.steps());
                return Response.ok(Progress.get(pp.get(1)));
            }
            Response slow = Routes.first(OUTSIDE_LOCK, q);   // routes that wait on ffmpeg, a site or a model: outside the lock
            if (slow != null) return slow;
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("build") && "1".equals(q.query().get(Keys.WAIT))) {
                synchronized (Store.LOCK) { r = StudioRoutes.locked(q); }   // put in line (or refused at once)
                if (r == null || r.status() != 200) return r;
                Builds.waitFor(pp.get(1), 60L * 60 * 1000);   // then wait for it, outside the lock (the old way: answers with the built video)
                Map<String, Object> pg = Progress.get(pp.get(1));
                synchronized (Store.LOCK) {
                    if (!"done".equals(pg.get(Keys.STATE))) return Response.err("cancelled".equals(pg.get(Keys.STATE)) ? 409 : 500, "cancelled".equals(pg.get(Keys.STATE)) ? "The build was cancelled." : Util.str(pg, Keys.ERROR));
                    Map<String, Object> reel = Store.REELS.get(pp.get(1));
                    return reel == null ? Response.err(404, "Reel not found") : Response.ok(Model.reelOut(reel));
                }
            }
            // (code review 2026-12-02 #7) slow work that takes the lock only for what it reads or changes
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("export")) return ClipExport.export(pp.get(1), q.body());
            if (q.is("POST", "backup", "export") || q.is("POST", "backup", "inspect")) return BackupRoutes.route(q);
            synchronized (Store.LOCK) { r = StudioRoutes.locked(q); }
            if (r != null) return r;
            r = network(q);
            if (r != null) return r;
            if (needsPublishing(q)) return Response.err(404, AddOns.NO_PUBLISH);   // the publishing add-on, or that platform of it, isn't there
            if (!pp.isEmpty() && pp.get(0).equals("watermarks") && AddOns.watermarks() == null) return Response.err(404, AddOns.NO_WATERMARKS);
            if (!pp.isEmpty() && pp.get(0).equals("semantic-index") && AddOns.meaning() == null) return Response.err(404, AddOns.NO_MEANING);   // the semantic search add-on isn't there
            if (!pp.isEmpty() && pp.get(0).equals("local-models") && !Models.installed()) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) the locally hosted models add-on isn't there
            if (!pp.isEmpty() && (pp.get(0).equals("agent-scripts") || q.is("GET", "docs", "agents") || (pp.size() > 2 && pp.get(0).equals("docs") && pp.get(1).equals("agents"))))
                return Response.err(404, AddOns.NO_AGENT);   // the agent autopilot add-on isn't there (2026-12-17: and its steps, docs/agents/steps…)
            if (q.method().equals("GET") && pp.size() == 2 && pp.get(0).equals("docs")) return Response.err(404, "No such guide");
            return Response.err(404, "No route " + q.method() + " /api/" + String.join("/", q.parts()));
        } finally {
            StoreChanges.defer(false);
            if (change) {   // memory may have changed without a file write: count it as a change
                StoreChanges.bump();
                if (q.parts().size() > 1 && q.parts().get(0).equals("reels")) {
                    Map<String, Object> reel;
                    synchronized (Store.LOCK) { reel = Store.REELS.get(q.parts().get(1)); }
                    if (reel != null) StoreChanges.touchReel(reel);
                }
            }
        }
    }

    /** Calls that go over the network: outside the lock, so the page stays responsive. (The add-ons' routes, the publishing
     *  ones among them, are asked from here too: NetworkRoutes.network.) */
    private static Response network(Request q) {
        if (q.is("GET", "watcher")) return Response.ok(Util.obj(Keys.SCANS, watcherScans.getAsLong()));   // download-folder scans finished (for tests)
        return NetworkRoutes.network(q);   // scenes rendered and the add-ons' routes (local models started, stopped and tested among them): outside the lock
    }

    /** A publishing route whose add-on, or platform, isn't installed (nothing answered it). */
    private static boolean needsPublishing(Request q) {
        List<String> p = q.parts();
        if (q.is("POST", "connections", "check")) return AddOns.platforms().isEmpty();
        String platform = q.is("GET", "docs", "instagram") ? "instagram"
                : p.size() >= 2 && (p.get(0).equals("publish") || p.get(0).equals("accounts")) ? p.get(1)
                : p.size() >= 2 && p.get(0).equals("youtube") ? "youtube"
                : p.size() >= 5 && p.get(0).equals("reels") && p.get(2).equals("publish") ? p.get(3) : "";
        return Store.PLATFORMS.contains(platform) && AddOns.platform(platform) == null;
    }
}
