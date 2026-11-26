package reelstudio;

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

    /** One request. body = parsed JSON (or empty), raw = the bytes, upload = a streamed file for clip uploads. */
    public record Req(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename) {
        boolean is(String m, String... p) { return method.equals(m) && parts.equals(List.of(p)); }
    }

    public static Resp handle(Req q) throws IOException {
        Resp r;
        synchronized (Store.LOCK) { r = locked(q); }
        if (r != null) return r;
        r = network(q);
        if (r != null) return r;
        return Resp.err(404, "No route " + q.method() + " /api/" + String.join("/", q.parts()));
    }

    /** Calls that go over the network: outside the lock, so the page stays responsive. */
    private static Resp network(Req q) {
        List<String> p = q.parts();
        if (q.method().equals("POST") && p.size() == 3 && p.get(0).equals("publish") && Store.PLATFORMS.contains(p.get(1)) && p.get(2).equals("stats")) {
            List<String> ids = null;
            if (q.body().get("reel_ids") instanceof List<?> l) { ids = new ArrayList<>(); for (Object o : l) ids.add(String.valueOf(o)); }
            return Publish.refreshStats(p.get(1), ids);
        }
        if (q.method().equals("POST") && p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("publish")
                && Store.PLATFORMS.contains(p.get(3)) && p.get(4).equals("stats"))
            return Publish.refreshStats(p.get(3), List.of(p.get(1)));
        if (q.is("POST", "connections", "check")) {
            Map<String, Object> result = Connections.checkAll();
            return Resp.ok(U.obj("result", result, "connections", connectionsOut()));
        }
        String platform = p.size() == 2 && Store.PLATFORMS.contains(p.get(0)) ? p.get(0) : null;
        try {
            if (q.is("POST", "youtube", "test")) return Resp.ok(YouTube.channel());
            if (q.is("POST", "youtube", "disconnect")) {
                YouTube.disconnect();
                return Resp.ok(U.obj("ok", true));
            }
            if (q.is("POST", "instagram", "test")) return Resp.ok(Instagram.test());
            if (q.is("POST", "instagram", "connect")) {
                synchronized (Store.LOCK) {
                    Map<String, Object> ig = Store.loadConnection("instagram");
                    ig.put("ig_user_id", (q.body().containsKey("ig_user_id") ? U.str(q.body(), "ig_user_id") : U.str(ig, "ig_user_id")).strip());
                    if (U.truthy(q.body(), "access_token")) {
                        String tok = U.str(q.body(), "access_token").strip();
                        if (!tok.equals(U.str(ig, "access_token"))) ig.put("token_saved", U.stamp());   // for the "expires soon" warning
                        ig.put("access_token", tok);
                    }
                    Store.saveConnection("instagram", ig);
                }
                return Resp.ok(Instagram.test());
            }
        } catch (Net.PubError e) {
            if (platform != null) Connections.problem(platform, e);
            return Resp.err(400, e.getMessage());
        }
        return null;
    }

    // ------------------------------------------------------------ state
    public static Map<String, Object> publicState() {
        Map<String, Object> s = Store.loadSettings();
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : Config.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("match_domains", Config.sortedDomains(x));
            sites.add(o);
        }
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        projects.sort(Comparator.comparing(p -> U.str(p, "created")));
        List<Map<String, Object>> reels = new ArrayList<>(Store.REELS.values());
        reels.sort(Comparator.comparing((Map<String, Object> x) -> U.str(x, "created")).reversed());
        List<Object> reelsOut = new ArrayList<>();
        for (Map<String, Object> r : reels) reelsOut.add(Model.reelOut(r));
        return U.obj("sites", sites, "projects", projects, "reels", reelsOut, "ideas", Ideas.list(), "connections", connectionsOut(),
                "config", U.obj("watch_folders", s.get("watch_folders"), "ffmpeg_threads", s.get("ffmpeg_threads"),
                        "accept_unknown_source", s.getOrDefault("accept_unknown_source", true),
                        "inbox", Store.downloadsDir(null).toString(), "user_data", Config.UD.toString(), "app_dir", Config.APP.toString()));
    }

    public static Map<String, Object> connectionsOut() {
        Map<String, Object> ig = Store.loadConnection("instagram"), yt = Store.loadConnection("youtube");
        return U.obj(
                "instagram", U.obj("connected", U.truthy(ig, "ig_user_id") && U.truthy(ig, "access_token"),
                        "ig_user_id", U.str(ig, "ig_user_id"), "username", U.str(ig, "username"), "checked", U.str(ig, "checked"),
                        "problem", ig.get("problem"), "token_saved", U.str(ig, "token_saved"),
                        "token_age_days", Connections.tokenAgeDays(ig), "token_lifetime_days", (long) Connections.IG_LIFETIME_DAYS,
                        "expires_soon", U.truthy(ig, "access_token") && Connections.tokenAgeDays(ig) >= Connections.IG_WARN_DAYS),
                "youtube", U.obj("has_client", U.truthy(yt, "client_id"), "client_id", U.str(yt, "client_id"),
                        "connected", U.truthy(yt, "refresh_token"), "channel_title", U.str(yt, "channel_title"),
                        "channel_id", U.str(yt, "channel_id"), "checked", U.str(yt, "checked"), "redirect_uri", Config.redirectUri(),
                        "problem", yt.get("problem")));
    }

    /** For code already holding Store.LOCK (the Idea Board making a video). */
    static Resp handleLocked(Req q) throws IOException { return locked(q); }

    // ------------------------------------------------------------ routes that need no network
    private static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(publicState());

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
            Store.writeJson(Store.settingsPath(), s);
            return Resp.ok(U.map(publicState().get("config")));
        }
        if (q.is("POST", "youtube", "client")) {
            String cid = U.str(body, "client_id").strip(), secret = U.str(body, "client_secret").strip();
            if (!cid.endsWith(".apps.googleusercontent.com"))
                return Resp.err(400, "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com).");
            Map<String, Object> yt = Store.loadConnection("youtube");
            if (!U.str(yt, "client_id").equals(cid)) yt = new LinkedHashMap<>();   // a different app: forget the old sign-in
            yt.put("client_id", cid);
            if (!secret.isEmpty()) yt.put("client_secret", secret);
            Store.saveConnection("youtube", yt);
            try { return Resp.ok(U.obj("auth_url", YouTube.authUrl())); } catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
        }
        if (q.is("POST", "youtube", "connect")) {
            try { return Resp.ok(U.obj("auth_url", YouTube.authUrl())); } catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
        }
        if (q.is("POST", "instagram", "disconnect")) {
            Map<String, Object> ig = Store.loadConnection("instagram");
            for (String k : List.of("access_token", "username", "checked", "problem", "token_saved")) ig.remove(k);
            Store.saveConnection("instagram", ig);
            return Resp.ok(U.obj("ok", true));
        }
        if (q.is("POST", "reveal-data")) {
            U.run("open", Config.UD.toString());
            return Resp.ok(U.obj("ok", true));
        }

        Resp r = sites(q);
        if (r == null) r = projects(q);
        if (r == null) r = reels(q);
        if (r == null) r = Ideas.route(q);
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
            "yt_category", "yt_made_for_kids", "yt_synthetic");
    static final List<String> PRIVACY = List.of("public", "unlisted", "private");

    private static Resp projects(Req q) {
        Map<String, Object> body = q.body();
        if (q.is("POST", "projects")) {
            if (body.containsKey("site") && !Config.allSites().containsKey(U.str(body, "site"))) return Resp.err(400, "Unknown site '" + U.str(body, "site") + "'.");
            if (body.containsKey("format") && !Model.SIZES.containsKey(U.str(body, "format"))) return Resp.err(400, "format must be 'vertical' or 'landscape'");
            if (body.get("yt_privacy") != null && !PRIVACY.contains(U.str(body, "yt_privacy"))) return Resp.err(400, "yt_privacy must be public, unlisted or private");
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
