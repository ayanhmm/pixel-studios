package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The /api routes. Everything that changes the model runs under Store.LOCK; network calls run outside it. */
public final class Api {
    private Api() {}

    public record Resp(int status, Object body) {
        static Resp ok(Object b) { return new Resp(200, b); }
        static Resp err(int s, String m) { return new Resp(s, U.obj("error", m)); }
    }

    /**
     * One request. body = parsed JSON (or empty), raw = the bytes, upload = a streamed file for clip uploads,
     * query = the ?a=b part, defer = the page's "wait for Save" edits (header X-Defer: 1).
     */
    public record Req(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename,
                      Map<String, String> query, boolean defer) {
        Req(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename) {
            this(method, parts, body, raw, upload, filename, Map.of(), false);
        }
        boolean is(String m, String... p) { return method.equals(m) && parts.equals(List.of(p)); }
    }

    public static Resp handle(Req q) throws IOException {
        boolean change = !q.method().equals("GET");
        if (q.is("POST", "save")) return Resp.ok(U.obj("saved", (long) Store.flush(), "saved_at", Store.savedAt()));
        if (change && !q.defer()) Store.flush();   // a real action (create, build, upload, delete…) saves everything waiting first
        Store.DEFER.set(change && q.defer());
        try {
            Resp r;
            Layout.aliasBody(q.parts(), q.body());   // older field names (story_items, story_refs, pictures) still work
            Resp t = Sites.test(q);   // an open API's Test: asked outside the lock, so a slow answer never holds up the studio
            if (t != null) return t;
            List<String> pp = q.parts();   // how a Compile is going: answered while the build holds the lock
            if (q.method().equals("GET") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("progress")) return Resp.ok(Progress.get(pp.get(1)));
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("progress")) {   // the page: getting ready (voices, scenes), or stopped
                Map<String, Object> b = q.body();
                if (!List.of("preparing", "beat", "cancelled", "failed").contains(U.str(b, "state"))) return Resp.err(400, "state must be preparing, beat, cancelled or failed");
                if (U.str(b, "state").equals("beat")) { Progress.beat(pp.get(1), U.str(b, "run")); return Resp.ok(Progress.get(pp.get(1))); }   // still there (the answer says if it was cancelled meanwhile)
                if (U.str(b, "state").equals("preparing") && Progress.takenByOther(pp.get(1), U.str(b, "run")))
                    return Resp.err(409, "This video is already being made (in the build queue, building, or getting ready in another page). Wait for it, or cancel it on the Compiling page.");
                if (U.str(b, "state").equals("preparing")) Progress.preparing(pp.get(1), U.str(b, "now"), U.num(b, "percent"), U.list(b.get("steps")), U.str(b, "run"));
                else if (U.str(b, "state").equals("cancelled")) Progress.cancel(pp.get(1));
                else Progress.failed(pp.get(1), U.truthy(b, "error") ? U.str(b, "error") : "Stopped", U.list(b.get("steps")));
                return Resp.ok(Progress.get(pp.get(1)));
            }
            Resp bq = Builds.route(q);   // the build queue: answered while a build runs
            if (bq != null) return bq;
            // picture searches only read settings, and may wait on the site and on transparency checks: outside the lock
            if (q.is("GET", "commons", "search")) return Commons.search(q.query());
            if (q.is("POST", "videos", "upload")) return Videos.upload(q);   // Catalog → Videos: converting takes a while, so outside the lock
            Resp cut = Cutout.route(q);   // Remove background (a local model takes a moment; a site is waited for): outside the lock
            if (cut != null) return cut;
            Resp sc = Scores.route(q);   // Accuracy score: outside the lock
            if (sc != null) return sc;
            Resp gn = Generate.route(q);   // a card's file got from a prompt (searching, downloading, scoring): outside the lock
            if (gn != null) return gn;
            if (q.is("POST", "videos", "commons")) return withAlias(Videos.saveCommons(q.body()), "video", Store.VIDEOS, q.body());
            if (q.is("GET", "openverse", "images", "search")) return Openverse.imageSearch(q.query());
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("build") && "1".equals(q.query().get("wait"))) {
                synchronized (Store.LOCK) { r = locked(q); }   // put in line (or refused at once)
                if (r == null || r.status() != 200) return r;
                Builds.waitFor(pp.get(1), 60L * 60 * 1000);   // then wait for it, outside the lock (the old way: answers with the built video)
                Map<String, Object> pg = Progress.get(pp.get(1));
                synchronized (Store.LOCK) {
                    if (!"done".equals(pg.get("state"))) return Resp.err("cancelled".equals(pg.get("state")) ? 409 : 500, "cancelled".equals(pg.get("state")) ? "The build was cancelled." : U.str(pg, "error"));
                    Map<String, Object> reel = Store.REELS.get(pp.get(1));
                    return reel == null ? Resp.err(404, "Reel not found") : Resp.ok(Model.reelOut(reel));
                }
            }
            // (code review 2026-12-02 #7) slow work that takes the lock only for what it reads or changes
            if (q.method().equals("POST") && pp.size() == 3 && pp.get(0).equals("reels") && pp.get(2).equals("export")) return Clips.export(pp.get(1), q.body());
            if (q.is("POST", "backup", "export") || q.is("POST", "backup", "inspect")) return Backup.route(q);
            synchronized (Store.LOCK) { r = locked(q); }
            if (r != null) return r;
            r = network(q);
            if (r != null) return r;
            return Resp.err(404, "No route " + q.method() + " /api/" + String.join("/", q.parts()));
        } finally {
            Store.DEFER.set(false);
            if (change) {   // memory may have changed without a file write: count it as a change
                Store.REV.incrementAndGet();
                if (q.parts().size() > 1 && q.parts().get(0).equals("reels")) {
                    Map<String, Object> reel;
                    synchronized (Store.LOCK) { reel = Store.REELS.get(q.parts().get(1)); }
                    if (reel != null) Store.touchReel(reel);
                }
            }
        }
    }

    /** Calls that go over the network: outside the lock, so the page stays responsive. */
    private static Resp network(Req q) {
        List<String> p = q.parts();
        boolean post = q.method().equals("POST");
        // stats: /publish/<platform>/stats (every account), /publish/<platform>/<account>/stats, /reels/<id>/publish/<platform>/<account>/stats
        if (post && p.size() >= 3 && p.get(0).equals("publish") && Store.PLATFORMS.contains(p.get(1)) && p.get(p.size() - 1).equals("stats")
                && p.size() <= 4) {
            List<String> ids = null;
            if (q.body().get("reel_ids") instanceof List<?> l) { ids = new ArrayList<>(); for (Object o : l) ids.add(String.valueOf(o)); }
            return Publish.refreshStats(p.get(1), p.size() == 4 ? p.get(2) : null, ids);
        }
        if (post && p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("publish") && Store.PLATFORMS.contains(p.get(3))
                && p.get(5).equals("stats"))
            return Publish.refreshStats(p.get(3), p.get(4), List.of(p.get(1)));
        if (q.is("GET", "watcher")) return Resp.ok(U.obj("scans", Watcher.SCANS.get()));   // download-folder scans finished (for tests)
        Resp lm = LocalModels.network(q);   // starting, stopping and testing local models: outside the lock
        if (lm != null) return lm;
        if (q.is("GET", "openverse", "search")) return Openverse.search(q.query());   // free, openly licensed audio (Catalog → Audios)
        if (q.is("POST", "commons", "save")) return withAlias(Commons.save(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "lottie", "search")) return Lottie.search(q.query());   // LottieFiles animations (Catalog → Images)
        if (q.is("POST", "lottie", "save")) return withAlias(Lottie.save(q.body()), "image", Store.IMAGES, q.body());   // a LottieFiles animation (Catalog → Images)
        if (q.is("POST", "openverse", "save")) return withAlias(Openverse.save(q.body()), "audio", Store.AUDIO, q.body());   // free, openly licensed audio (Catalog → Audios)
        if (q.is("POST", "openverse", "images", "save")) return withAlias(Openverse.imageSave(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "openverse", "related")) return Openverse.related(q.query());
        if (q.is("GET", "commons", "depicts")) return Commons.depicts(q.query());   // Wikidata items by name, for depicts=
        if (q.is("POST", "connections", "check")) {
            Map<String, Object> result = Connections.checkAll();
            return Resp.ok(U.obj("result", result, "accounts", Accounts.allOut()));
        }
        if (p.isEmpty() || !p.get(0).equals("accounts") || p.size() < 2 || !Store.PLATFORMS.contains(p.get(1))) return null;
        String platform = p.get(1), id = p.size() > 2 ? p.get(2) : null;
        try {
            // add an Instagram account, or change one's user ID / token (then test it)
            if (post && platform.equals("instagram") && (p.size() == 2 || (p.size() == 3 && (q.body().containsKey("ig_user_id")
                    || U.truthy(q.body(), "access_token"))))) {
                String aid;
                Map<String, Object> newIg = null;
                synchronized (Store.LOCK) {
                    Map<String, Object> ig = id == null ? null : Accounts.get("instagram", id);
                    if (id != null && ig == null) return Resp.err(404, "No such Instagram account.");
                    boolean isNew = ig == null;
                    if (isNew) ig = U.obj("id", Accounts.newId("instagram"), "name", U.str(q.body(), "name").strip(), "created", U.stamp());
                    if (q.body().containsKey("ig_user_id")) {
                        String uid = U.str(q.body(), "ig_user_id").strip();
                        // (2026-12-02 #31) digits only: it goes into the Graph API's address
                        if (!uid.matches("\\d{1,30}")) return Resp.err(400, "An Instagram user ID is a number (it usually starts with 1784)." + Instagram.WHERE_ID);
                        ig.put("ig_user_id", uid);
                    }
                    if (U.truthy(q.body(), "access_token")) {
                        String tok = U.str(q.body(), "access_token").strip();
                        if (!tok.equals(U.str(ig, "access_token"))) ig.put("token_saved", U.stamp());   // for the "expires soon" warning
                        ig.put("access_token", tok);
                    }
                    if (q.body().containsKey("name")) ig.put("name", U.str(q.body(), "name").strip());
                    if (!U.truthy(ig, "ig_user_id") || !U.truthy(ig, "access_token"))
                        return Resp.err(400, "An Instagram account needs its user ID (a number) and an access token.");
                    for (Map<String, Object> other : Accounts.list("instagram"))
                        if (!U.str(other, "id").equals(U.str(ig, "id")) && U.str(other, "ig_user_id").equals(U.str(ig, "ig_user_id")))
                            return Resp.err(400, "That Instagram account is already here (" + U.str(Accounts.out("instagram", other), "label") + "). Edit it instead.");
                    aid = U.str(ig, "id");
                    if (isNew) newIg = ig;   // a new account is saved only once its ID and token work (below)
                    else Accounts.save("instagram", ig);
                }
                if (newIg != null) {
                    Map<String, Object> me;
                    try {
                        me = Instagram.check(Instagram.base(), U.str(newIg, "ig_user_id"), U.str(newIg, "access_token"));
                    } catch (Net.PubError e) {
                        return Resp.err(400, e.getMessage() + " (Nothing was saved: fix it and press Add & test again.)");
                    }
                    synchronized (Store.LOCK) {
                        newIg.put("username", U.str(me, "username"));
                        newIg.put("checked", U.stamp());
                        Accounts.save("instagram", newIg);
                        Accounts.linkToUnlinkedProjects("instagram", aid);
                    }
                    return Resp.ok(U.obj("account", Accounts.out("instagram", Accounts.get("instagram", aid)), "username", me.get("username")));
                }
                Map<String, Object> me;
                try {
                    me = Instagram.test(aid);
                } catch (Net.PubError e) {
                    Connections.problem("instagram", aid, e);
                    return Resp.err(400, e.getMessage() + " (The account was saved; fix the token and press Save & test again.)");
                }
                return Resp.ok(U.obj("account", Accounts.out("instagram", Accounts.get("instagram", aid)), "username", me.get("username")));
            }
            if (post && p.size() == 4 && p.get(3).equals("test")) {
                if (Accounts.get(platform, id) == null) return Resp.err(404, "No such account.");
                Map<String, Object> r = platform.equals("instagram") ? Instagram.test(id) : YouTube.channel(id);
                return Resp.ok(U.obj("account", Accounts.out(platform, Accounts.get(platform, id)), "result", r));
            }
            if (q.method().equals("DELETE") && p.size() == 3) {   // remove an account (YouTube: revoke the sign-in at Google first)
                if (Accounts.get(platform, id) == null) return Resp.err(404, "No such account.");
                if (platform.equals("youtube")) YouTube.revoke(id);
                synchronized (Store.LOCK) {
                    Accounts.unlinkEverywhere(platform, id);
                    Accounts.delete(platform, id);
                }
                return Resp.ok(U.obj("ok", true));
            }
        } catch (Net.PubError e) {
            if (id != null) Connections.problem(platform, id, e);
            return Resp.err(400, e.getMessage());
        }
        return null;
    }

    // ------------------------------------------------------------ state
    /** Everything, in full (agents and tests use this; the page polls the lighter GET /api/outline). */
    public static Map<String, Object> publicState() {
        Map<String, Object> st = baseState();
        List<Object> reelsOut = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) reelsOut.add(Model.reelOut(r));
        st.put("reels", reelsOut);
        st.put("ideas", Ideas.list());
        return st;
    }

    private static List<Map<String, Object>> reelsNewestFirst() {
        List<Map<String, Object>> reels = new ArrayList<>(Store.REELS.values());
        reels.sort(Comparator.comparing((Map<String, Object> x) -> U.str(x, "created")).reversed());
        return reels;
    }

    /** When the page's code last changed (static/app.js): an open page that loaded older code offers to reload. */
    static long pageVersion() {
        try { return Files.getLastModifiedTime(Config.STATIC.resolve("app.js")).toMillis(); } catch (IOException e) { return 0; }
    }

    /** Sites, projects, accounts and settings: small, so always sent whole. */
    private static Map<String, Object> baseState() {
        Map<String, Object> s = Store.loadSettings();
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : Config.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("match_domains", Config.sortedDomains(x));
            if (Config.BY_MEDIA.contains(Config.siteKind(x))) o.put("media", Config.siteMedia(x));   // what a scorer or remover works on
            // where its watermark is: the owner's own areas, else the researched default (with a note on how sure it is)
            String sid = U.str(x, "id");
            Map<String, Object> dflt = U.map(Config.watermarkDefaults().get(sid));
            o.put("watermarks", Store.SITE_MARKS.containsKey(sid) ? Store.SITE_MARKS.get(sid) : U.list(dflt.get("areas")));
            o.put("watermarks_own", Store.SITE_MARKS.containsKey(sid));
            o.put("watermarks_default", U.list(dflt.get("areas")));
            o.put("watermarks_note", U.str(dflt, "note"));
            o.put("watermarks_by_shape", Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));   // its own areas for one shape of video
            double[] tr = Config.siteTrim(sid);
            o.put("trim_start", tr[0]);
            o.put("trim_end", tr[1]);
            o.put("times", Config.siteTimes(sid));   // the parts of its videos with a mark on the whole picture
            o.put("times_note", U.str(dflt, "times_note"));
            o.put("trim_own", Store.SITE_TRIMS.containsKey(sid));
            Sites.addOut(sid, o);   // its limit, how much of it is used, its icon
            sites.add(o);
        }
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        List<Object> order = U.list(Store.LAYOUT.get("order"));   // the owner's order (drag and drop); new ones go last, oldest first
        projects.sort(Comparator.comparing((Map<String, Object> p) -> { int i = order.indexOf(U.str(p, "id")); return i < 0 ? Integer.MAX_VALUE : i; })
                .thenComparing(p -> U.str(p, "created")));
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("sites", sites);
        List<Object> projOut = new ArrayList<>();
        for (Map<String, Object> p : projects) projOut.add(Cards.decorate(p));   // its cards say whether they need generating
        st.put("projects", projOut);
        st.put("folders", folders());
        List<Object> marks = new ArrayList<>();
        for (Object w : Brand.all()) marks.add(Brand.out(U.map(w)));
        st.put("watermarks", marks);
        st.put("watermark_folders", Brand.folders());
        st.put("watermark_fonts", Brand.fontsOut());
        st.put("render_options", Scenes.options());
        st.put("addons", AddOns.out());   // (2026-12-03) the add-ons installed (user-additional-features/)
        st.put("voice_emotions", Voice.DEFAULT_EMOTIONS);   // the emotion table every project starts with
        st.put("templates", Templates.out());
        st.put("local_models", LocalModels.list());
        st.put("instructions", Instructions.list());   // Concepts → User's instructions
        st.put("instruction_topics", Instructions.topics());
        st.put("styles", Styles.list());   // User's instructions → Creation style
        st.put("guides", Guides.list());   // User's instructions → Guides (2026-12-01)
        st.put("guide_topics", Guides.topics());
        st.put("style_headers", Styles.headers());   // blocks and templates (Resources → Templates)
        st.put("library", Extras.library());
        List<Object> aud = new ArrayList<>(), imgs = new ArrayList<>();
        for (Object a : Library.list(Store.AUDIO)) aud.add(Library.audioOut(U.map(a)));
        for (Object a : Library.list(Store.IMAGES)) imgs.add(Library.imageOut(U.map(a)));
        st.put("audio", aud);
        st.put("images", imgs);
        st.put("image_tabs", Library.mediaTabs("images"));   // Catalog → Images, Audios, Videos: the owner's tabs beside "All …"
        st.put("audio_tabs", Library.mediaTabs("audio"));
        st.put("video_tabs", Library.mediaTabs("videos"));
        st.put("movements", Movements.list());   // Catalog → Templates → Movements
        st.put("aspects", Aspects.list());   // Catalog → Templates → Movable aspects
        st.put("videos", Videos.all());   // Catalog → Videos
        st.put("generators", Generate.generators());   // what can get a scene's picture or video from a prompt (BG / Images → Generate)
        st.put("video_qualities", Videos.QUALITIES);
        st.put("accounts", Accounts.allOut());
        st.put("youtube_client", U.obj("has_client", U.truthy(Accounts.client(), "client_id"), "client_id", U.str(Accounts.client(), "client_id"),
                "redirect_uri", Config.redirectUri()));
        st.put("config", U.obj("watch_folders", s.get("watch_folders"), "ffmpeg_threads", s.get("ffmpeg_threads"),
                "accept_unknown_source", s.getOrDefault("accept_unknown_source", true), "autosave", s.get("autosave"),
                "custom_sizes", U.list(s.get("custom_sizes")), "unsaved", (long) Store.unsaved(), "saved_at", Store.savedAt(), "agent_scripts", (long) AgentScripts.count(),
                "inbox", Store.downloadsDir(null).toString(), "user_data", Config.UD.toString(), "app_dir", Config.APP.toString(), "page_version", pageVersion()));
        return st;
    }

    /**
     * What the page polls: everything it needs for lists, without the heavy parts (clips in full, scripts, publish
     * details, idea notes), which it fetches per item. With since=<rev> it answers {same: true} when nothing changed,
     * and otherwise only the videos that changed (reel_ids lists them all, in order, so the page can drop deleted ones).
     */
    static Map<String, Object> outline(String sinceText) {
        long rev = Store.REV.get(), since;
        try { since = sinceText == null ? 0 : Long.parseLong(sinceText); } catch (NumberFormatException e) { since = 0; }
        if (since == rev) return U.obj("same", true, "rev", rev);
        boolean full = since < Store.START || since > rev || since < Store.globalRev();
        Map<String, Object> st = baseState();
        List<Object> ids = new ArrayList<>(), out = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) {
            ids.add(r.get("id"));
            if (full || Store.reelRev(r) > since) out.add(Model.reelLight(r));
        }
        st.put("rev", rev);
        st.put("full", full);
        st.put("reel_ids", ids);
        st.put("reels", out);
        st.put("ideas", Ideas.light());
        return st;
    }

    /** For code already holding Store.LOCK (the Idea Board making a video). */
    static Resp handleLocked(Req q) throws IOException { return locked(q); }

    /** A file saved from a search keeps the words searched (body.q) as an alias, so searching them again finds it. */
    static Resp withAlias(Resp r, String key, Map<String, Map<String, Object>> all, Map<String, Object> body) {
        if (r == null || r.status() != 200 || U.str(body, "q").isBlank()) return r;
        Map<String, Object> out = U.map(U.map(r.body()).get(key));
        synchronized (Store.LOCK) {
            Map<String, Object> e = all.get(U.str(out, "id"));
            if (e == null || !Library.addAlias(e, U.str(body, "q"))) return r;
            Path p = key.equals("image") ? Library.imageDir() : key.equals("audio") ? Library.audioDir() : Videos.dir();
            Store.writeJson(p.resolve(U.str(e, "id") + ".json"), e);
            if (key.equals("image")) Library.writeIndex();
            out.put("aliases", e.get("aliases"));
        }
        return r;
    }

    /** The guide for AI agents as one text: agents/main.md, then each file it links to, in that order, then any others. */
    static Map<String, Object> agentsGuide() throws IOException {
        Path dir = Config.APP.resolve("agents");
        List<String> order = new ArrayList<>(List.of("main.md"));
        String main = Files.exists(dir.resolve("main.md")) ? Files.readString(dir.resolve("main.md")) : "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\]\\(([a-z0-9-]+\\.md)\\)").matcher(main);
        while (m.find()) if (!order.contains(m.group(1))) order.add(m.group(1));
        try (var ds = Files.newDirectoryStream(dir, "*.md")) { List<String> rest = new ArrayList<>(); for (Path f : ds) rest.add(f.getFileName().toString()); rest.sort(null); for (String f : rest) if (!order.contains(f)) order.add(f); }
        catch (IOException e) { /* no folder */ }
        StringBuilder text = new StringBuilder();
        long newest = 0;
        for (String f : order) {
            Path p = dir.resolve(f);
            if (!Files.isRegularFile(p)) continue;
            if (text.length() > 0) text.append("\n\n---\n\n<!-- agents/").append(f).append(" -->\n\n");
            text.append(Files.readString(p).strip());
            newest = Math.max(newest, Files.getLastModifiedTime(p).toMillis());
        }
        return U.obj("name", "agents/main.md", "files", order, "text", text.toString(), "updated", U.stamp(newest == 0 ? System.currentTimeMillis() : newest));
    }

    // ------------------------------------------------------------ routes that need no network
    private static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(publicState());
        if (q.is("GET", "outline")) return Resp.ok(outline(q.query().get("since")));
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels") && Store.REELS.containsKey(q.parts().get(1)))
            Media.ensureProbed(Store.REELS.get(q.parts().get(1)));   // whenever it's fetched, missing lengths are read and saved
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels")) {   // one video in full
            Map<String, Object> reel = Store.REELS.get(q.parts().get(1));
            return reel == null ? Resp.err(404, "No such video.") : Resp.ok(Model.reelOut(reel));
        }
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("ideas")) {   // one idea in full
            Map<String, Object> idea = Store.IDEAS.get(q.parts().get(1));
            return idea == null ? Resp.err(404, "No such idea.") : Resp.ok(idea);
        }
        if (q.is("GET", "ideas")) return Resp.ok(U.obj("ids", Ideas.find(q.query().getOrDefault("q", ""))));   // search all the notes

        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("docs")) {   // the guides shown in Instructions
            if (q.parts().get(1).equals("agents")) return Resp.ok(agentsGuide());   // the agents/ folder, main.md first
            String name = switch (q.parts().get(1)) {
                case "human" -> "README.md";
                case "instagram" -> "docs/CONNECT-INSTAGRAM.md";
                default -> null;
            };
            if (name == null) return Resp.err(404, "No such guide");
            Path f = Config.APP.resolve(name);
            boolean exists = Files.exists(f);
            return Resp.ok(U.obj("name", name, "text", exists ? Files.readString(f) : "",
                    "updated", exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
        }

        if (q.is("POST", "settings")) {
            Map<String, Object> s = Store.loadSettings();
            if (body.containsKey("watch_folders")) {
                List<Object> folders = new ArrayList<>();
                for (Object x : U.list(body.get("watch_folders"))) if (x != null && !x.toString().isBlank()) folders.add(x.toString().strip());
                s.put("watch_folders", folders);
            }
            if (body.containsKey("ffmpeg_threads")) {
                long t = body.get("ffmpeg_threads") instanceof Number n ? n.longValue() : Long.parseLong(body.get("ffmpeg_threads").toString());
                s.put("ffmpeg_threads", Math.max(1, Math.min(8, t)));
            }
            if (body.containsKey("accept_unknown_source")) s.put("accept_unknown_source", U.truthy(body.get("accept_unknown_source")));
            if (body.containsKey("custom_sizes")) {   // the owner's own sizes for crop versions: [{id, name, width, height}]
                List<Object> sizes = new ArrayList<>();
                List<String> ids = new ArrayList<>();
                for (Object o : U.list(body.get("custom_sizes"))) {
                    Map<String, Object> c = U.map(o);
                    String name = U.str(c, "name").strip(), id = U.str(c, "id");
                    if (name.isEmpty() || name.length() > 40) return Resp.err(400, "A custom size needs a name of at most 40 characters.");
                    String bad = Model.sizeError(c.get("width"), c.get("height"));
                    if (bad != null) return Resp.err(400, name + ": " + bad + ".");
                    if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("s");
                    ids.add(id);
                    sizes.add(U.obj("id", id, "name", name, "width", (long) U.num(c, "width"), "height", (long) U.num(c, "height")));
                }
                if (sizes.size() > 50) return Resp.err(400, "At most 50 custom sizes.");
                s.put("custom_sizes", sizes);
            }
            if (body.containsKey("autosave")) {   // seconds; 0 = off
                long a = body.get("autosave") instanceof Number n ? n.longValue() : Long.parseLong(body.get("autosave").toString());
                s.put("autosave", Math.max(0, Math.min(3600, a)));
            }
            Store.writeJson(Store.settingsPath(), s);
            return Resp.ok(U.map(publicState().get("config")));
        }
        // ---- the Google Cloud app all YouTube channels share
        if (q.is("POST", "youtube", "client")) {
            String cid = U.str(body, "client_id").strip(), secret = U.str(body, "client_secret").strip();
            if (!cid.endsWith(".apps.googleusercontent.com"))
                return Resp.err(400, "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com).");
            Map<String, Object> c = Accounts.client();
            boolean changed = !U.str(c, "client_id").equals(cid);
            if (changed) c = new LinkedHashMap<>();
            c.put("client_id", cid);
            if (!secret.isEmpty()) c.put("client_secret", secret);
            if (!U.truthy(c, "client_secret")) return Resp.err(400, "Paste the app's client secret too.");
            Accounts.saveClient(c);
            return Resp.ok(U.obj("ok", true, "changed", changed && !Accounts.list("youtube").isEmpty()));
        }
        // ---- add a YouTube channel (or sign an existing one in again): returns Google's sign-in address
        if (q.is("POST", "accounts", "youtube") || (q.method().equals("POST") && q.parts().size() == 4
                && q.parts().get(0).equals("accounts") && q.parts().get(1).equals("youtube") && q.parts().get(3).equals("signin"))) {
            String id = q.parts().size() == 4 ? q.parts().get(2) : null;
            if (id != null && Accounts.get("youtube", id) == null) return Resp.err(404, "No such YouTube channel.");
            try { return Resp.ok(U.obj("auth_url", YouTube.authUrl(id, U.str(body, "name").strip()))); }
            catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
        }
        // ---- rename an account (no network)
        if (q.method().equals("POST") && q.parts().size() == 3 && q.parts().get(0).equals("accounts") && Store.PLATFORMS.contains(q.parts().get(1))
                && !body.containsKey("ig_user_id") && !U.truthy(body, "access_token")) {
            Map<String, Object> a = Accounts.get(q.parts().get(1), q.parts().get(2));
            if (a == null) return Resp.err(404, "No such account.");
            if (body.containsKey("name")) a.put("name", U.str(body, "name").strip());
            Accounts.save(q.parts().get(1), a);
            return Resp.ok(U.obj("account", Accounts.out(q.parts().get(1), a)));
        }
        if (q.is("POST", "reveal-data")) {
            U.run("open", Config.UD.toString());
            return Resp.ok(U.obj("ok", true));
        }

        Resp r = Sites.route(q);
        if (r == null) r = sites(q);
        if (r == null) r = Story.projectRoute(q);   // a project's common characters and places
        if (r == null) r = projects(q);
        if (r == null) r = reels(q);
        if (r == null) r = Ideas.route(q);
        if (r == null) r = Brand.route(q);
        if (r == null) r = Extras.libraryRoute(q);
        if (r == null) r = Cards.route(q);   // a project's and a video's video cards
        if (r == null) r = Variants.route(q);   // (2026-12-03) an image's variants
        if (r == null) r = Library.route(q);
        if (r == null) r = Videos.route(q);   // Catalog → Videos: rename, tags, delete
        if (r == null) r = AgentScripts.route(q);
        if (r == null) r = Templates.route(q);
        if (r == null) r = Instructions.route(q);   // the owner's own rules for AI agents (Concepts → User's instructions)
        if (r == null) r = Styles.route(q);   // User's instructions → Creation style
        if (r == null) r = Guides.route(q);   // User's instructions → Guides
        if (r == null) r = Movements.route(q);   // Catalog → Templates → Movements
        if (r == null) r = Aspects.route(q);   // Catalog → Templates → Movable aspects
        if (r == null) r = Bin.route(q);   // Settings → Recently deleted
        if (r == null) r = LocalModels.route(q);   // locally hosted tools and models (Connections → Locally hosted)
        if (r == null) r = Backup.route(q);
        return r;
    }

    // ------------------------------------------------------------ the user's own sites (built-in ones live in settings.txt)
    public static final List<String> PLANS = List.of("free", "free + paid", "paid");

    private static Resp sites(Req q) {
        Map<String, Object> body = q.body();
        if (q.is("POST", "sites")) {
            String name = U.str(body, "name").strip(), url = U.str(body, "url").strip();
            if (name.isEmpty() || !url.matches("^https?://[^\\s/]+\\.[^\\s]+$"))
                return Resp.err(400, "A site needs a name and an address starting with https://");
            String sid = U.truthy(body, "id") ? U.str(body, "id") : U.slug(name, "item");
            if (!Store.okId(sid)) return Resp.err(400, "A site's id is letters, digits, - and _ only.");   // (2026-12-02) it names its file
            if (Config.BUILTIN_SITES.containsKey(sid)) return Resp.err(400, "'" + name + "' is already in the built-in catalog. Pick another name.");
            if (!U.truthy(body, "id") && Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "You already have a site called '" + name + "'.");
            String plan = U.truthy(body, "plan") ? U.str(body, "plan") : "free + paid";
            if (!PLANS.contains(plan)) return Resp.err(400, "plan must be one of: " + String.join(", ", PLANS));
            String kind = Config.KINDS.contains(Config.normKind(U.str(body, "kind"))) ? Config.normKind(U.str(body, "kind")) : "video";
            Map<String, Object> site = U.obj("id", sid, "name", name, "url", url, "note", U.str(body, "note").strip(), "plan", plan,
                    "domains", U.splitDomains(U.str(body, "domains")), "kind", kind,
                    "type", "api".equals(U.str(body, "type")) ? "api" : "website");   // a website, or an open API (Connections → Open APIs)
            if (Config.BY_MEDIA.contains(kind) && body.containsKey("media")) {   // a scorer or remover: which media it works on
                List<Object> media = Config.mediaList(body.get("media"));
                if (media == null || media.isEmpty()) return Resp.err(400, "media must be image, video or audio (or a list of them).");
                site.put("media", media);
            }
            String test = U.str(body, "test").strip();   // an open API's Test address (empty = its address)
            if (!test.isEmpty() && !test.matches("^https?://[^\\s/]+\\.[^\\s]+$")) return Resp.err(400, "The Test address must start with https://");
            if (!test.isEmpty()) site.put("test", test);
            Store.writeJson(Store.customSitePath(sid), site);
            Map<String, Object> mem = new LinkedHashMap<>(site);
            mem.put("custom", true);
            Store.CUSTOM_SITES.put(sid, mem);
            return Resp.ok(mem);
        }
        // ---- where a site puts its watermark: {areas: [{label, x, y, w, h}]} in % of the picture, or {reset: true}
        if (q.method().equals("POST") && q.parts().size() == 3 && q.parts().get(0).equals("sites") && q.parts().get(2).equals("watermarks")) {
            String sid = q.parts().get(1);
            if (!Config.allSites().containsKey(sid)) return Resp.err(404, "No such site.");
            if (U.truthy(body, "reset")) {
                Store.SITE_MARKS.remove(sid);
                Store.SITE_TRIMS.remove(sid);
                Store.SITE_SHAPE_MARKS.remove(sid);
                try { Files.deleteIfExists(Store.siteMarksPath(sid)); } catch (IOException ignored) { /* already gone */ }
                Store.touch(Store.siteMarksPath(sid));
                return Resp.ok(U.obj("areas", U.list(U.map(Config.watermarkDefaults().get(sid)).get("areas")), "own", false));
            }
            if (body.containsKey("shape")) {   // its watermark in one shape of video only (else the areas above are used for it)
                String shape = U.str(body, "shape");
                if (!Config.SHAPES.contains(shape)) return Resp.err(400, "shape must be one of " + Config.SHAPES + ".");
                Map<String, Object> by = new LinkedHashMap<>(Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));
                if (U.truthy(body, "same")) by.remove(shape);
                else {
                    List<Object> got = new ArrayList<>();
                    String bad = cleanAreas(U.list(body.get("areas")), got);
                    if (bad != null) return Resp.err(400, bad);
                    by.put(shape, got);
                }
                if (by.isEmpty()) Store.SITE_SHAPE_MARKS.remove(sid); else Store.SITE_SHAPE_MARKS.put(sid, by);
                saveSiteMarks(sid);
                return Resp.ok(U.obj("by_shape", by, "areas", Config.siteAreas(sid)));
            }
            for (String k : List.of("trim_start", "trim_end"))
                if (body.get(k) != null && (!(body.get(k) instanceof Number) || U.num(body, k) < 0 || U.num(body, k) > 15))
                    return Resp.err(400, "Start and end marks are 0 to 15 seconds.");
            String badTimes = Config.timesError(body.get("times"));
            if (badTimes != null) return Resp.err(400, "Timed marks: " + badTimes);
            List<Object> areas = new ArrayList<>();
            if (!body.containsKey("areas"))   // only the start/end changed: keep the areas as they are
                areas.addAll(Store.SITE_MARKS.containsKey(sid) ? Store.SITE_MARKS.get(sid) : U.list(U.map(Config.watermarkDefaults().get(sid)).get("areas")));
            String badAreas = cleanAreas(U.list(body.get("areas")), areas);
            if (badAreas != null) return Resp.err(400, badAreas);
            Store.SITE_MARKS.put(sid, areas);
            List<Object> times;
            if (body.get("times") != null) times = cleanTimes(U.list(body.get("times")));
            else if (body.get("trim_start") != null || body.get("trim_end") != null) {   // the older form: the first / last seconds
                double[] tr = Config.siteTrim(sid);
                times = Config.timesFromTrim(body.get("trim_start") != null ? U.num(body, "trim_start") : tr[0], body.get("trim_end") != null ? U.num(body, "trim_end") : tr[1]);
            } else times = Config.siteTimes(sid);
            Store.SITE_TRIMS.put(sid, U.obj("times", times));
            saveSiteMarks(sid);
            double[] tr = Config.siteTrim(sid);
            return Resp.ok(U.obj("areas", areas, "own", true, "times", times, "trim_start", tr[0], "trim_end", tr[1]));
        }
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("sites")) {
            String sid = q.parts().get(1);
            if (!Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "Only your own sites can be removed here; built-in ones live in settings.txt.");
            for (Map<String, Object> p : Store.PROJECTS.values())
                if (U.str(p, "site").equals(sid)) return Resp.err(400, "A project uses this site. Change or delete that project first.");
            Store.CUSTOM_SITES.remove(sid);
            try { Files.deleteIfExists(Store.customSitePath(sid)); } catch (IOException ignored) { /* already gone */ }
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    /** Checks watermark areas [{label?, x, y, w, h}] (% of the picture) and adds the cleaned ones to out; the problem, or null. */
    static String cleanAreas(List<Object> in, List<Object> out) {
        for (Object o : in) {
            Map<String, Object> a = U.map(o);
            for (String k : List.of("x", "y", "w", "h"))
                if (!(a.get(k) instanceof Number) || U.num(a, k) < 0 || U.num(a, k) > 100) return "Watermark areas need x, y, w and h from 0 to 100 (%).";
            if (U.num(a, "x") + U.num(a, "w") > 100.01 || U.num(a, "y") + U.num(a, "h") > 100.01 || U.num(a, "w") < 1 || U.num(a, "h") < 1)
                return "A watermark area must lie inside the picture.";
            String label = U.str(a, "label").strip();
            if (label.length() > 30) return "Area names are at most 30 characters.";
            out.add(U.obj("label", label.isEmpty() ? "watermark" : label, "x", U.round2(U.num(a, "x")), "y", U.round2(U.num(a, "y")),
                    "w", U.round2(U.num(a, "w")), "h", U.round2(U.num(a, "h"))));
        }
        return out.size() > 6 ? "At most 6 areas per site." : null;
    }

    /** user-data/catalog/site-marks/&lt;site&gt;.json: its areas (all shapes), its areas per shape, its timed marks. */
    static void saveSiteMarks(String sid) {
        Map<String, Object> f = U.obj("site", sid);   // only what the owner set: the rest keeps following the defaults
        if (Store.SITE_MARKS.containsKey(sid)) f.put("areas", Store.SITE_MARKS.get(sid));
        if (Store.SITE_TRIMS.containsKey(sid)) f.put("times", Config.siteTimes(sid));
        if (Store.SITE_SHAPE_MARKS.containsKey(sid)) f.put("by_shape", Store.SITE_SHAPE_MARKS.get(sid));
        Store.writeJson(Store.siteMarksPath(sid), f);
    }

    // ------------------------------------------------------------ projects
    public static final List<String> PROJECT_FIELDS = List.of("name", "topic", "description", "folder", "site", "source_url", "credit", "clip_length", "format", "prompt_prefix", "prompt_suffix",
            "caption_template", "color", "crop", "crops", "brand", "yt_thumb_style", "trim", "times", "audio", "caption_site", "thumb_mode", "thumb_pool", "yt_title_template", "yt_description_template", "yt_tags", "yt_privacy",
            "yt_category", "yt_made_for_kids", "yt_synthetic", "accounts", "timing_model");
    static final List<String> PRIVACY = List.of("public", "unlisted", "private");
    /** A project's text settings: each text of at most MAX_PROJECT_TEXT characters (or null). */
    static final List<String> PROJECT_TEXT = List.of("topic", "description", "folder", "prompt_prefix", "prompt_suffix", "caption_template", "yt_title_template", "yt_description_template", "yt_tags", "source_url", "credit");
    static final int MAX_PROJECT_NAME = 80, MAX_PROJECT_TEXT = 5000, MAX_TITLE = 200, MAX_SCRIPT = 100_000;

    /** A project's name and text settings, as far as they're sent: the problem, or null. */
    static String projectError(Map<String, Object> body) {
        if (body.get("name") != null && (!(body.get("name") instanceof String s) || s.strip().length() > MAX_PROJECT_NAME)) return "Names are at most " + MAX_PROJECT_NAME + " characters";
        for (String k : PROJECT_TEXT) if (body.get(k) != null && (!(body.get(k) instanceof String v) || v.length() > MAX_PROJECT_TEXT)) return k + " must be text (at most 5,000 characters)";
        return null;
    }

    /** A video's title (1 to 200 characters; a new one's may be left blank: "Untitled reel") and script (at most 100,000), as far as they're sent: the problem, or null. */
    static String reelTextError(Map<String, Object> body, boolean isNew) {
        if (body.containsKey("title") && !(isNew && (body.get("title") == null || "".equals(U.str(body, "title").strip())))
                && (!(body.get("title") instanceof String t) || t.isBlank() || t.length() > MAX_TITLE)) return "The title must be text of 1 to 200 characters";
        if (body.get("script") != null && !(body.get("script") instanceof String)) return "The script must be text";
        if (U.str(body, "script").length() > MAX_SCRIPT) return "The script is over 100,000 characters";
        return null;
    }

    static List<Object> cleanTimes(List<Object> in) {
        List<Object> out = new ArrayList<>();
        for (Object o : in) { Map<String, Object> t = U.map(o); out.add(Config.time(U.round2(U.num(t, "from")), U.round2(U.num(t, "to")), U.truthy(t, "end"))); }
        return out;
    }

    /** Why a crop {top, bottom, left, right} (percent cut from each edge) can't be used, or null. */
    static String cropError(Map<String, Object> c) {
        for (String k : List.of("top", "bottom", "left", "right")) {
            Object x = c.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
            if (U.num(c, k) < 0 || U.num(c, k) > 90) return k + " must be 0 to 90 %";
        }
        if (U.num(c, "top") + U.num(c, "bottom") > 90 || U.num(c, "left") + U.num(c, "right") > 90) return "at least 10% of the picture must stay";
        return null;
    }

    /** Folder names in menu order: the saved list (empty folders too), then any other folder a project names, A to Z. */
    static List<Object> folders() {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(Store.LAYOUT.get("folders"))) { String f = String.valueOf(o).trim(); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        List<String> more = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) { String f = U.str(p, "folder").trim(); if (!f.isEmpty() && !out.contains(f) && !more.contains(f)) more.add(f); }
        more.sort(String.CASE_INSENSITIVE_ORDER);
        out.addAll(more);
        return out;
    }

    private static Resp projects(Req q) {
        Map<String, Object> body = q.body();
        // ---- the left menu's layout: {folders: [names in order], items: [{id, folder}] in order}. Moves projects between
        // folders, reorders them, and keeps empty folders. Folders are only names, so renaming one = sending its projects with the new name.
        if (q.is("POST", "projects", "layout")) {
            List<Object> names = new ArrayList<>();
            for (Object o : U.list(body.get("folders"))) {
                String f = String.valueOf(o).trim();   // a path: "Space/Rockets" is a folder inside "Space"
                if (f.isEmpty() || f.length() > 300 || java.util.Arrays.stream(f.split("/", -1)).anyMatch(b -> b.isBlank() || b.strip().length() > 60))
                    return Resp.err(400, "Folder names must be 1 to 60 characters (a folder inside another is written Parent/Child).");
                String[] bits = f.split("/");
                for (int k = 1; k <= bits.length; k++) { String path = String.join("/", java.util.Arrays.copyOf(bits, k)); if (!names.contains(path)) names.add(path); }   // its parents too
            }
            List<Object> order = new ArrayList<>();
            for (Object o : U.list(body.get("items"))) {
                Map<String, Object> it = U.map(o);
                Map<String, Object> p = Store.PROJECTS.get(U.str(it, "id"));
                if (p == null) return Resp.err(400, "Unknown project: " + U.str(it, "id"));
                String f = U.str(it, "folder").trim();
                if (!f.isEmpty() && !names.contains(f)) names.add(f);
                if (!f.equals(U.str(p, "folder").trim())) { p.put("folder", f); Store.saveProject(p); }
                if (!order.contains(U.str(p, "id"))) order.add(U.str(p, "id"));
            }
            for (String id : Store.PROJECTS.keySet()) if (!order.contains(id)) order.add(id);
            Store.LAYOUT.put("folders", names);
            Store.LAYOUT.put("order", order);
            Store.saveLayout();
            return Resp.ok(U.obj("folders", folders(), "order", order));
        }
        Resp pimp = ProjectImport.route(q);   // a whole new project from JSON (New project → Import from JSON)
        if (pimp != null) return pimp;
        Resp vimp = Import.videoRoute(q);   // a whole new video from JSON (New video → Import from JSON)
        if (vimp != null) return vimp;
        if (q.is("POST", "projects")) return saveProject(body);   // New project, Edit project
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("projects")) {
            String pid = q.parts().get(1);
            for (Map<String, Object> r : Store.REELS.values())
                if (U.str(r, "project").equals(pid)) return Resp.err(400, "Delete this project's reels first.");
            Map<String, Object> gone = Store.PROJECTS.remove(pid);
            if (gone != null) {
                List<Path> files = new ArrayList<>(java.util.Arrays.asList(Store.projectPath(pid), Bin.picture(U.str(gone, "picture"))));   // into Recently deleted
                for (Map<String, Object> x : U.maps(gone.get("images"))) files.add(Bin.picture(U.str(x, "image")));
                Bin.put("project", U.str(gone, "name"), files, U.obj("id", pid));
            }
            return Resp.ok(U.obj("ok", true));
        }
        // ---- a project's picture: POST raw image bytes (header X-Filename), DELETE to remove
        // ---- the template from a picture in Catalog → Images: POST {image}
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail-from") && q.method().equals("POST")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
            if (p == null || img == null) return Resp.err(404, "No such project or picture.");
            try {
                Map<String, Object> before = U.map(Json.parse(Json.write(p)));   // its existing videos keep the template they had
                Map<String, Object> tpl = U.map(p.get("yt_thumb"));
                String saved = Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(p, "name") + " template", 1920);
                if (!Model.hasVideos(p)) Images.delete(U.str(tpl, "image"));
                tpl.put("image", saved);
                if (!tpl.containsKey("auto")) tpl.put("auto", true);
                p.put("yt_thumb", tpl);
                Store.saveProject(p);
                Model.freezeForVideos(before, p);
                return Resp.ok(p);
            } catch (IOException e) { return Resp.err(500, "Couldn't use that picture: " + e.getMessage()); }
        }
        // ---- a project's YouTube thumbnail template (the video's title is written over it): POST raw picture, DELETE
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            if (p == null) return Resp.err(404, "No such project.");
            try { return Extras.projectThumb(q, p); } catch (IOException e) { return Resp.err(500, "Couldn't save the picture: " + e.getMessage()); }
        }
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("picture")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            if (p == null) return Resp.err(404, "Project not found");
            if (q.method().equals("POST")) {
                if (q.upload() == null) return Resp.err(400, "Send the picture's bytes.");
                String saved;
                try {
                    saved = Images.save(q.upload(), q.filename(), "projects", U.str(p, "id"), 320);
                } catch (IllegalArgumentException | IOException e) {
                    return Resp.err(400, e.getMessage());
                }
                Images.delete(U.str(p, "picture"));
                p.put("picture", saved);
                Store.saveProject(p);
                return Resp.ok(p);
            }
            if (q.method().equals("DELETE")) {
                Images.delete(U.str(p, "picture"));
                p.remove("picture");
                Store.saveProject(p);
                return Resp.ok(p);
            }
        }
        return null;
    }

    // ---- New project and Edit project: POST /projects {id?, settings…}

    /** New project (no id, or one there's no project with) or Edit project: the body checked (the first problem is
     *  the 400), a new project made from its site's catalog marks, the settings sent put in, and the project saved.
     *  Its existing videos keep the settings they had (Model.freezeForVideos); new ones get the new defaults. */
    private static Resp saveProject(Map<String, Object> body) {
        String bad = projectBodyError(body);
        if (bad != null) return Resp.err(400, bad);
        String pid = U.str(body, "id");
        Map<String, Object> p = pid.isEmpty() ? null : Store.PROJECTS.get(pid);
        if (p == null) {
            if (!U.truthy(body, "site")) return Resp.err(400, "Pick a site.");
            p = newProject(body, pid);
            pid = U.str(p, "id");
        }
        Map<String, Object> before = U.map(Json.parse(Json.write(p)));   // what its existing videos have been using
        applyProject(p, body);
        Store.PROJECTS.put(pid, p);
        Store.saveProject(p);
        int kept = before.containsKey("id") ? Model.freezeForVideos(before, p) : 0;   // existing videos keep their settings; new ones get the new defaults
        return Resp.ok(projectAnswer(p, kept));
    }

    /** Every check of a New/Edit project body, in this order (so the first problem found is the one reported): the
     *  whole 400 message, or null. On the way it puts the body's times, crop versions and accounts in their saved form. */
    static String projectBodyError(Map<String, Object> body) {
        if (U.truthy(body, "id") && !Store.okId(U.str(body, "id"))) return "A project's id is letters, digits, - and _ only.";   // (2026-12-02) it names its file
        String bad = projectSettingsError(body);
        if (bad == null) bad = cleanProjectCrops(body);
        if (bad == null && body.get("yt_privacy") != null && !PRIVACY.contains(U.str(body, "yt_privacy"))) bad = "yt_privacy must be public, unlisted or private";
        if (bad == null) bad = cleanProjectAccounts(body);
        return bad;
    }

    /** The checks of a project's name and texts, site, format, crop, watermark, sound, timed marks and trims, what its
     *  videos get by default, caption site and thumbnails (the 400 message, or null). The times are cleaned (or made
     *  from the older trim form). */
    static String projectSettingsError(Map<String, Object> body) {
        String badText = projectError(body);
        if (badText != null) return badText + ".";
        if (body.containsKey("site") && !Config.allSites().containsKey(U.str(body, "site"))) return "Unknown site '" + U.str(body, "site") + "'.";
        if (body.containsKey("site") && !List.of("video", "clipping", "render").contains(Config.siteKind(Config.allSites().get(U.str(body, "site")))))
            return "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video.";
        if (body.containsKey("format") && !Model.MAIN_FORMATS.contains(U.str(body, "format"))) return "format must be 'vertical' or 'landscape'";
        if (body.containsKey("crop")) {
            String bad = cropError(U.map(body.get("crop")));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get("brand"));
        if (badMark != null) return "Watermark: " + badMark;
        String badSound = Library.projectAudioError(body.get("audio"));
        if (badSound != null) return "Sound: " + badSound;
        String badTimes = Config.timesError(body.get("times"));
        if (badTimes != null) return "Timed marks: " + badTimes;
        if (body.get("times") != null) body.put("times", cleanTimes(U.list(body.get("times"))));
        else if (body.get("trim") instanceof Map<?, ?> tr)   // the older form: the first / last seconds
            body.put("times", Config.timesFromTrim(U.num(U.map(tr), "start"), U.num(U.map(tr), "end")));
        if (body.get("trim") != null) {
            Map<String, Object> t = U.map(body.get("trim"));
            if (U.num(t, "start") < 0 || U.num(t, "start") > 15 || U.num(t, "end") < 0 || U.num(t, "end") > 15) return "Trims are 0 to 15 seconds.";
        }
        String badScenes = Scenes.videoError(body);
        if (badScenes == null) badScenes = Voice.emotionsError(body.get("emotions"));   // its own emotion table (expressive voices)
        if (badScenes == null) badScenes = Templates.listsError(body, false);
        if (badScenes != null) return badScenes;
        if (U.truthy(body, "caption_site") && !U.str(body, "caption_site").equals("none") && !"captions".equals(Config.siteKind(Config.allSites().get(U.str(body, "caption_site")))))
            return "caption_site must be one of Connections → Captions, or \"none\" (no captions).";
        // (2026-12-02) which word-timing model times the voices for subtitles: "" the first one, "none" no timing (words spread
        // evenly), or a model's id (Connections → Audio based → Captions)
        if (U.truthy(body, "timing_model") && !U.str(body, "timing_model").equals("none")) {
            Map<String, Object> tm = LocalModels.entry(U.str(body, "timing_model"));
            if (tm == null || !U.str(tm, "role").equals("timing")) return "timing_model must be a word-timing model in Connections → Audio based → Captions, \"none\", or empty (the first one).";
        }
        if (body.get("thumb_mode") != null && !List.of("template", "pool", "none").contains(U.str(body, "thumb_mode")))
            return "thumb_mode must be template, pool or none.";
        for (Object id : U.list(body.get("thumb_pool"))) if (!Store.IMAGES.containsKey(String.valueOf(id))) return "There's no picture '" + id + "' in Catalog → Images.";
        return null;
    }

    /** Its extra crop versions (at most 4), each made from every clip alongside the main one: each checked and put in
     *  its saved form {id, name, shape, preset, lock, top, bottom, left, right, width?, height?}. The 400 message, or null. */
    static String cleanProjectCrops(Map<String, Object> body) {
        if (!body.containsKey("crops")) return null;
        List<Object> vs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Object o : U.list(body.get("crops"))) {
            Map<String, Object> v = U.map(o);
            String shape = U.str(v, "shape");
            boolean custom = shape.equals("custom");
            if (custom) {
                String bad = Model.sizeError(v.get("width"), v.get("height"));
                if (bad != null) return "Custom size: " + bad + ".";
            }
            if (!custom && !Model.SIZES.containsKey(shape)) return "A crop version's shape must be one of " + String.join(", ", new java.util.TreeSet<>(Model.SIZES.keySet())) + ".";
            String preset = U.str(v, "preset");   // which platform it's for ("ig-post-square"…): only a label for the page
            if (!preset.matches("[a-z0-9-]{0,40}")) return "Bad preset.";
            String name = U.str(v, "name").trim();
            if (name.isEmpty()) name = custom ? (long) U.num(v, "width") + "×" + (long) U.num(v, "height") : Model.SHAPE_NAMES.get(shape);
            if (name.length() > 40) return "Crop version names are at most 40 characters.";
            String bad = cropError(v);
            if (bad != null) return name + ": " + bad;
            String id = U.str(v, "id");
            if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("v");
            ids.add(id);
            Map<String, Object> out = U.obj("id", id, "name", name, "shape", shape, "preset", preset, "lock", U.truthy(v, "lock"),
                    "top", U.num(v, "top"), "bottom", U.num(v, "bottom"), "left", U.num(v, "left"), "right", U.num(v, "right"));
            if (custom) { out.put("width", (long) U.num(v, "width")); out.put("height", (long) U.num(v, "height")); }
            vs.add(out);
        }
        if (vs.size() > 4) return "At most 4 extra crop versions.";
        body.put("crops", vs);
        return null;
    }

    /** {"instagram": [ids], "youtube": [ids]}: where this project's videos may be published, each an account there
     *  is (once each). The 400 message, or null. */
    static String cleanProjectAccounts(Map<String, Object> body) {
        if (!body.containsKey("accounts")) return null;
        Map<String, Object> links = new LinkedHashMap<>();
        for (String pl : Store.PLATFORMS) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(U.map(body.get("accounts")).get(pl))) {
                if (Accounts.get(pl, String.valueOf(o)) == null) return "Unknown " + Connections.name(pl) + " account: " + o;
                if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            }
            links.put(pl, ids);
        }
        body.put("accounts", links);
        return null;
    }

    /** A new project (id pid, or one made from its name): it starts from its site's catalog marks, a crop that cuts
     *  its watermark areas away and its start/end trims. A crop sent that cuts nothing is dropped from the body (the
     *  site's is kept). */
    static Map<String, Object> newProject(Map<String, Object> body, String pid) {
        if (pid.isEmpty()) pid = U.slug(body.containsKey("name") ? U.str(body, "name") : "project", "item") + "-" + U.hex(2);
        String site0 = U.str(body, "site");
        double[] tr0 = Config.siteTrim(site0);
        Map<String, Object> p = U.obj("id", pid, "created", U.stamp(), "format", "vertical", "voice_style", "expressive",   // new projects speak expressively (2026-11-28); older ones keep theirs
                "crop", Config.cropFromAreas(Config.siteAreas(site0, U.str(body, "format").equals("landscape") ? "landscape" : "vertical")),
                "trim", U.obj("start", tr0[0], "end", tr0[1]), "times", Config.siteTimes(site0));
        Map<String, Object> bc = U.map(body.get("crop"));
        if (bc.isEmpty() || List.of("top", "bottom", "left", "right").stream().allMatch(k -> U.num(bc, k) == 0)) body.remove("crop");
        return p;
    }

    /** The checked body's settings put into the project: its fields, what its videos get by default, its emotion
     *  table, lists (templates, voices, styles, audios, videos), thumbnails and folder. */
    static void applyProject(Map<String, Object> p, Map<String, Object> body) {
        for (String k : PROJECT_FIELDS) if (body.containsKey(k)) p.put(k, body.get(k));
        Scenes.applyVideo(p, body);   // what its videos get by default: language, voice, subtitles, template, music mood, maker, camera, voice style and model
        if (body.containsKey("emotions")) { if (body.get("emotions") == null || U.map(body.get("emotions")).isEmpty()) p.remove("emotions"); else p.put("emotions", Voice.cleanEmotions(body.get("emotions"))); }
        Templates.applyLists(p, body, false);   // the templates it uses (its default among them)
        if (U.truthy(p, "template") && !U.list(p.get("templates")).contains(U.str(p, "template"))) {
            List<Object> ts = new ArrayList<>(U.list(p.get("templates"))); ts.add(0, U.str(p, "template")); p.put("templates", ts);
        }
        applyProjectThumbnails(p, body);
        rememberFolder(p);
    }

    /** Its YouTube thumbnails: how the title is written on the template ({color, place: top|middle|bottom, auto}), and
     *  the mode (thumb_mode alone decides, Extras.thumbMode; the old box yt_thumb.auto follows it, and an old client
     *  turning that box off while on the template means "none"). */
    static void applyProjectThumbnails(Map<String, Object> p, Map<String, Object> body) {
        if (body.get("yt_thumb_style") instanceof Map<?, ?> ts) {
            Map<String, Object> tpl = U.map(p.get("yt_thumb"));
            Map<String, Object> st = U.map(ts);
            if (st.containsKey("color") && U.str(st, "color").matches("#[0-9a-fA-F]{6}")) tpl.put("color", U.str(st, "color"));
            if (List.of("top", "middle", "bottom").contains(U.str(st, "place"))) tpl.put("place", U.str(st, "place"));
            if (st.containsKey("auto")) tpl.put("auto", U.truthy(st, "auto"));
            p.put("yt_thumb", tpl);
            p.remove("yt_thumb_style");
        }
        String mode = body.get("thumb_mode") != null ? U.str(body, "thumb_mode") : Extras.thumbMode(p);
        if (!mode.equals(U.str(p, "thumb_mode").isEmpty() ? "template" : U.str(p, "thumb_mode"))) p.put("thumb_mode", mode);
        Map<String, Object> tpl = U.map(p.get("yt_thumb"));
        if (tpl.containsKey("auto") && U.truthy(tpl, "auto") != mode.equals("template")) tpl.put("auto", mode.equals("template"));
    }

    /** A new folder typed in Edit project joins the left menu's folders. */
    static void rememberFolder(Map<String, Object> p) {
        if (p.get("folder") instanceof String f && !f.trim().isEmpty() && !U.list(Store.LAYOUT.get("folders")).contains(f.trim())) {
            List<Object> names = new ArrayList<>(U.list(Store.LAYOUT.get("folders")));
            names.add(f.trim());
            Store.LAYOUT.put("folders", names);
            Store.saveLayout();
        }
    }

    /** The answer to New/Edit project: the project, with recropping false (nothing already made changes: its videos
     *  kept the shape, crop and watermark they had) and videos_kept (how many existing videos kept their settings). */
    static Map<String, Object> projectAnswer(Map<String, Object> p, int kept) {
        Map<String, Object> out = new LinkedHashMap<>(p);
        out.put("recropping", false);
        out.put("videos_kept", kept);
        return out;
    }

    // ------------------------------------------------------------ videos (reels) and their clips
    static Map<String, Object> newClip(String prompt) {
        return U.obj("id", U.newId("c"), "prompt", prompt, "status", "new", "original", "", "error", "");
    }

    private static Resp reels(Req q) throws IOException {
        Map<String, Object> body = q.body();
        List<String> parts = q.parts();
        if (q.is("POST", "reels")) {
            Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
            if (project == null) return Resp.err(400, "Unknown project_id");
            String badText = reelTextError(body, true);
            if (badText != null) return Resp.err(400, badText + ".");
            String title = U.str(body, "title").strip();
            if (title.isEmpty()) title = "Untitled reel";
            String stage = body.containsKey("stage") ? U.str(body, "stage") : "making";
            if (!List.of("script", "making").contains(stage)) return Resp.err(400, "stage must be 'script' or 'making'");
            List<Object> scenes = U.list(body.get(body.containsKey("scenes") ? "scenes" : "prompts"));
            String badScene = Scenes.scenesError(scenes, body.get("images"));
            if (badScene == null) badScene = Scenes.videoError(body);
            if (badScene == null) badScene = Templates.listsError(body, true);
            if (badScene != null) return Resp.err(400, badScene);
            String rid = U.newId("r");
            Map<String, Object> publish = new LinkedHashMap<>();
            for (String p : Store.PLATFORMS) publish.put(p, new LinkedHashMap<>());
            List<Object> clips = new ArrayList<>();
            for (Object prompt : scenes) clips.add(Scenes.clipFrom(prompt));
            Map<String, Object> reel = U.obj("id", rid, "folder", U.slug(title, "reel") + "--" + rid.substring(2), "project", project.get("id"),
                    "title", title, "stage", stage, "created", U.stamp(), "clips", clips, "final", "",
                    "script", body.get("script") == null ? "" : U.str(body, "script"), "publish", publish);
            for (String k : List.of("source_url", "credit")) if (body.containsKey(k)) reel.put(k, U.str(body, k).strip());   // clipping projects
            Scenes.applyVideo(reel, body);   // language, voice, subtitles, template, music mood, scene maker and camera
            Templates.applyLists(reel, body, true);
            Scenes.linkStory(reel, body.get("images"));   // its characters, places and things, matched to each scene
            Library.assignPicks(project, reel);   // the next music and thumbnail picture from the project's pools
            Store.REELS.put(rid, reel);
            for (Map<String, Object> c : U.maps(clips)) Store.saveClip(reel, c);
            Store.saveReel(reel);
            Store.saveScript(reel);
            return Resp.ok(Model.reelOut(reel));
        }
        if (parts.size() < 2 || !parts.get(0).equals("reels")) return null;
        Map<String, Object> reel = Store.REELS.get(parts.get(1));
        if (reel == null) return Resp.err(404, "Reel not found");
        List<String> sub = parts.subList(2, parts.size());
        Resp thumb = Extras.thumbRoute(q, reel, sub);
        if (thumb == null) thumb = Library.captionRoute(q, reel, sub);
        if (thumb == null) thumb = Story.route(q, reel, sub);
        if (thumb == null) thumb = Import.route(q, reel, sub);   // the whole video as one JSON document (⤓ Import, ⤒ Export)
        if (thumb != null) return thumb;
        if (sub.isEmpty() && q.method().equals("POST")) {
            String badText = reelTextError(body, false);
            if (badText != null) return Resp.err(400, badText + ".");
            if (body.get("stage") != null && !List.of("script", "making").contains(U.str(body, "stage")))
                return Resp.err(400, "stage must be 'script' or 'making'");
            if (body.get("crop") != null) {   // one crop for every clip of this video ("the same size"), null = the project's
                String bad = cropError(U.map(body.get("crop")));
                if (bad != null) return Resp.err(400, "Crop: " + bad);
            }
            String badMark = Brand.error(body.get("brand"));
            if (badMark != null) return Resp.err(400, "Watermark: " + badMark);
            String badAudio = Library.audioError(body.get("audio"));
            if (badAudio != null) return Resp.err(400, "Audio: " + badAudio);
            String badBg = Library.backgroundError(body.get("background_music"));
            if (badBg != null) return Resp.err(400, "Background music: " + badBg);
            String badVideo = Scenes.videoError(body);
            if (badVideo == null) badVideo = Templates.listsError(body, true);
            if (badVideo != null) return Resp.err(400, badVideo);
            Map<String, Object> soundWas = Scenes.effective(Model.project(reel), reel);
            Scenes.applyVideo(reel, body);
            Map<String, Object> soundNow = Scenes.effective(Model.project(reel), reel);   // (2026-12-02) a louder or levelled voice: build again
            if (U.truthy(reel, "final") && (!String.valueOf(soundWas.get("voice_volume")).equals(String.valueOf(soundNow.get("voice_volume"))) || !String.valueOf(soundWas.get("loudness")).equals(String.valueOf(soundNow.get("loudness"))))) reel.put("final_stale", true);
            Templates.applyLists(reel, body, true);   // more templates for this video, and its own sound
            if (body.containsKey("captions") && body.get("captions") != null && !List.of("none", "site").contains(U.str(body, "captions")))
                return Resp.err(400, "captions must be \"none\", \"site\" or null (the project's choice)");
            if (body.containsKey("captions")) { if (body.get("captions") == null) reel.remove("captions"); else reel.put("captions", body.get("captions")); }
            if (body.containsKey("posted")) {   // posted somewhere by hand (another app or account): {where?, url?} or null
                Object pv = body.get("posted");
                if (pv == null) reel.remove("posted");
                else {
                    Map<String, Object> pm = U.map(pv);
                    String where = U.str(pm, "where").strip(), url = U.str(pm, "url").strip();
                    if (!(pv instanceof Map) || where.length() > 60 || (!url.isEmpty() && !url.matches("https?://\\S{3,500}"))) return Resp.err(400, "posted is {where?: at most 60 characters, url?: https://…} or null");
                    Map<String, Object> was = U.map(reel.get("posted"));
                    reel.put("posted", U.obj("at", U.truthy(was, "at") ? U.str(was, "at") : U.stamp(), "where", where, "url", url));
                }
            }
            for (String k : List.of("title", "stage", "source_url", "credit")) if (body.containsKey(k)) reel.put(k, body.get(k));
            for (String k : List.of("crop", "brand", "audio", "background_music")) if (body.containsKey(k)) {
                if (body.get(k) == null) reel.remove(k); else reel.put(k, body.get(k));
                if (U.truthy(reel, "final")) reel.put("final_stale", true);
            }
            Store.saveReel(reel);
            if (body.containsKey("script")) {
                reel.put("script", body.get("script") == null ? "" : U.str(body, "script"));
                Store.saveScript(reel);
            }
            return Resp.ok(Model.reelOut(reel));
        }
        if (sub.isEmpty() && q.method().equals("DELETE")) {
            Store.REELS.remove(U.str(reel, "id"));
            List<Path> files = new ArrayList<>(List.of(Store.reelDir(reel))), siteDirs = new ArrayList<>();
            try (var sites = Files.newDirectoryStream(Config.UD.resolve("downloads"), Files::isDirectory)) {
                for (Path siteDir : sites) {   // its originals, under whichever site
                    Path d = siteDir.resolve(U.str(reel, "folder"));
                    if (Files.isDirectory(d)) { files.add(d); siteDirs.add(siteDir); }
                }
            } catch (IOException ignored) { /* nothing downloaded */ }
            Bin.put("video", U.str(reel, "title"), files, U.obj("id", U.str(reel, "id"), "folder", U.str(reel, "folder"), "project", U.str(reel, "project")));   // into Recently deleted
            for (Path siteDir : siteDirs)
                try (var rest = Files.list(siteDir)) { if (rest.findAny().isEmpty()) Files.deleteIfExists(siteDir); } catch (IOException ignored) { /* stays */ }   // that site has no reels left
            return Resp.ok(U.obj("ok", true));
        }
        return Clips.route(q, reel, sub);
    }
}
