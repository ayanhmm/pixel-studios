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
                    if (q.body().containsKey("ig_user_id")) ig.put("ig_user_id", U.str(q.body(), "ig_user_id").strip());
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

    /** Sites, projects, accounts and settings: small, so always sent whole. */
    private static Map<String, Object> baseState() {
        Map<String, Object> s = Store.loadSettings();
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : Config.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("match_domains", Config.sortedDomains(x));
            sites.add(o);
        }
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        projects.sort(Comparator.comparing(p -> U.str(p, "created")));
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("sites", sites);
        st.put("projects", projects);
        st.put("accounts", Accounts.allOut());
        st.put("youtube_client", U.obj("has_client", U.truthy(Accounts.client(), "client_id"), "client_id", U.str(Accounts.client(), "client_id"),
                "redirect_uri", Config.redirectUri()));
        st.put("config", U.obj("watch_folders", s.get("watch_folders"), "ffmpeg_threads", s.get("ffmpeg_threads"),
                "accept_unknown_source", s.getOrDefault("accept_unknown_source", true), "autosave", s.get("autosave"),
                "unsaved", (long) Store.unsaved(), "saved_at", Store.savedAt(), "agent_scripts", (long) AgentScripts.count(),
                "inbox", Store.downloadsDir(null).toString(), "user_data", Config.UD.toString(), "app_dir", Config.APP.toString()));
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

    // ------------------------------------------------------------ routes that need no network
    private static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(publicState());
        if (q.is("GET", "outline")) return Resp.ok(outline(q.query().get("since")));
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
            String name = switch (q.parts().get(1)) { case "human" -> "README.md"; case "agents" -> "AGENTS.md"; default -> null; };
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

        Resp r = sites(q);
        if (r == null) r = projects(q);
        if (r == null) r = reels(q);
        if (r == null) r = Ideas.route(q);
        if (r == null) r = AgentScripts.route(q);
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
            if (Config.BUILTIN_SITES.containsKey(sid)) return Resp.err(400, "'" + name + "' is already in the built-in catalog. Pick another name.");
            if (!U.truthy(body, "id") && Store.CUSTOM_SITES.containsKey(sid)) return Resp.err(400, "You already have a site called '" + name + "'.");
            String plan = U.truthy(body, "plan") ? U.str(body, "plan") : "free + paid";
            if (!PLANS.contains(plan)) return Resp.err(400, "plan must be one of: " + String.join(", ", PLANS));
            Map<String, Object> site = U.obj("id", sid, "name", name, "url", url, "note", U.str(body, "note").strip(), "plan", plan,
                    "domains", U.splitDomains(U.str(body, "domains")));
            Store.writeJson(Store.customSitePath(sid), site);
            Map<String, Object> mem = new LinkedHashMap<>(site);
            mem.put("custom", true);
            Store.CUSTOM_SITES.put(sid, mem);
            return Resp.ok(mem);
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

    // ------------------------------------------------------------ projects
    public static final List<String> PROJECT_FIELDS = List.of("name", "topic", "site", "format", "prompt_prefix", "prompt_suffix",
            "caption_template", "color", "crop", "yt_title_template", "yt_description_template", "yt_tags", "yt_privacy",
            "yt_category", "yt_made_for_kids", "yt_synthetic", "accounts");
    static final List<String> PRIVACY = List.of("public", "unlisted", "private");

    private static Resp projects(Req q) {
        Map<String, Object> body = q.body();
        if (q.is("POST", "projects")) {
            if (body.containsKey("site") && !Config.allSites().containsKey(U.str(body, "site"))) return Resp.err(400, "Unknown site '" + U.str(body, "site") + "'.");
            if (body.containsKey("format") && !Model.SIZES.containsKey(U.str(body, "format"))) return Resp.err(400, "format must be 'vertical' or 'landscape'");
            if (body.get("yt_privacy") != null && !PRIVACY.contains(U.str(body, "yt_privacy"))) return Resp.err(400, "yt_privacy must be public, unlisted or private");
            if (body.containsKey("accounts")) {   // {"instagram": [ids], "youtube": [ids]}: where this project's videos may be published
                Map<String, Object> links = new LinkedHashMap<>();
                for (String pl : Store.PLATFORMS) {
                    List<Object> ids = new ArrayList<>();
                    for (Object o : U.list(U.map(body.get("accounts")).get(pl))) {
                        if (Accounts.get(pl, String.valueOf(o)) == null) return Resp.err(400, "Unknown " + Connections.name(pl) + " account: " + o);
                        if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
                    }
                    links.put(pl, ids);
                }
                body.put("accounts", links);
            }
            String pid = U.str(body, "id");
            Map<String, Object> p = pid.isEmpty() ? null : Store.PROJECTS.get(pid);
            if (p == null) {
                if (!U.truthy(body, "site")) return Resp.err(400, "Pick a site.");
                if (pid.isEmpty()) pid = U.slug(body.containsKey("name") ? U.str(body, "name") : "project", "item") + "-" + U.hex(2);
                p = U.obj("id", pid, "created", U.stamp(), "format", "vertical", "crop", U.obj("top", 0L, "bottom", 0L, "left", 0L, "right", 0L));
            }
            String oldFmt = Model.projectFormat(p);
            String oldCrop = Json.write(p.get("crop"));
            for (String k : PROJECT_FIELDS) if (body.containsKey(k)) p.put(k, body.get(k));
            Store.PROJECTS.put(pid, p);
            Store.saveProject(p);
            boolean recrop = !Model.projectFormat(p).equals(oldFmt);
            if (recrop) Media.recropProject(pid);   // the shape changed: every clip must be cropped again
            Map<String, Object> out = new LinkedHashMap<>(p);
            out.put("recropping", recrop);
            out.put("crop_changed", !Json.write(p.get("crop")).equals(oldCrop));
            return Resp.ok(out);
        }
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("projects")) {
            String pid = q.parts().get(1);
            for (Map<String, Object> r : Store.REELS.values())
                if (U.str(r, "project").equals(pid)) return Resp.err(400, "Delete this project's reels first.");
            Map<String, Object> gone = Store.PROJECTS.remove(pid);
            if (gone != null) {
                Images.delete(U.str(gone, "picture"));
                try { Files.deleteIfExists(Store.projectPath(pid)); } catch (IOException ignored) { /* already gone */ }
            }
            return Resp.ok(U.obj("ok", true));
        }
        // ---- a project's picture: POST raw image bytes (header X-Filename), DELETE to remove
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

    // ------------------------------------------------------------ videos (reels) and their clips
    static Map<String, Object> newClip(String prompt) {
        return U.obj("id", U.newId("c"), "prompt", prompt, "status", "new", "original", "", "cropped", "", "error", "");
    }

    private static Resp reels(Req q) throws IOException {
        Map<String, Object> body = q.body();
        List<String> parts = q.parts();
        if (q.is("POST", "reels")) {
            Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
            if (project == null) return Resp.err(400, "Unknown project_id");
            String title = U.str(body, "title").strip();
            if (title.isEmpty()) title = "Untitled reel";
            String stage = body.containsKey("stage") ? U.str(body, "stage") : "making";
            if (!List.of("script", "making").contains(stage)) return Resp.err(400, "stage must be 'script' or 'making'");
            String rid = U.newId("r");
            Map<String, Object> publish = new LinkedHashMap<>();
            for (String p : Store.PLATFORMS) publish.put(p, new LinkedHashMap<>());
            List<Object> clips = new ArrayList<>();
            for (Object prompt : U.list(body.get("prompts"))) clips.add(newClip(String.valueOf(prompt)));
            Map<String, Object> reel = U.obj("id", rid, "folder", U.slug(title, "reel") + "--" + rid.substring(2), "project", project.get("id"),
                    "title", title, "stage", stage, "created", U.stamp(), "clips", clips, "final", "",
                    "script", body.get("script") == null ? "" : U.str(body, "script"), "publish", publish);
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
        if (sub.isEmpty() && q.method().equals("POST")) {
            if (body.get("stage") != null && !List.of("script", "making").contains(U.str(body, "stage")))
                return Resp.err(400, "stage must be 'script' or 'making'");
            for (String k : List.of("title", "stage")) if (body.containsKey(k)) reel.put(k, body.get(k));
            Store.saveReel(reel);
            if (body.containsKey("script")) {
                reel.put("script", body.get("script") == null ? "" : U.str(body, "script"));
                Store.saveScript(reel);
            }
            return Resp.ok(Model.reelOut(reel));
        }
        if (sub.isEmpty() && q.method().equals("DELETE")) {
            Store.REELS.remove(U.str(reel, "id"));
            Store.deleteTree(Store.reelDir(reel));
            try (var sites = Files.newDirectoryStream(Config.UD.resolve("downloads"), Files::isDirectory)) {
                for (Path siteDir : sites) {   // its originals, under whichever site
                    Path d = siteDir.resolve(U.str(reel, "folder"));
                    if (!Files.isDirectory(d)) continue;
                    Store.deleteTree(d);
                    try (var rest = Files.list(siteDir)) { if (rest.findAny().isEmpty()) Files.deleteIfExists(siteDir); }   // that site has no reels left
                }
            } catch (IOException ignored) { /* nothing downloaded */ }
            return Resp.ok(U.obj("ok", true));
        }
        return Clips.route(q, reel, sub);
    }
}
