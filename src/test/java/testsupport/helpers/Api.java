package testsupport.helpers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The studio actions many groups need. */
public final class Api {
    private Api() {}

    /** POST with a JSON body; the call must succeed. Returns its JSON. */
    public static J ok(String path, Object body) { return ok("POST", path, body); }
    /** POST with no body. */
    public static J ok(String path) { return ok("POST", path, null); }
    public static J get(String path) { return ok("GET", path, null); }
    public static J delete(String path) { return ok("DELETE", path, null); }

    public static J ok(String method, String path, Object body) {
        Http.Res r = Http.call(method, path, body);
        if (r.status() != 200) throw new AssertionError(method + " " + path + " -> " + r);
        return r.json();
    }

    /** Upload a file; must succeed. */
    public static J okRaw(String path, Path f) {
        Http.Res r = Http.upload(path, f);
        if (r.status() != 200) throw new AssertionError(path + " -> " + r);
        return r.json();
    }

    public static J state() { return get("/api/state"); }
    public static J reel(String rid) { return state().get("reels").byId(rid); }
    public static J project(String pid) { return state().get("projects").byId(pid); }

    public static J newReel(String project, String title) { return newReel(project, title, List.of("a")); }
    public static J newReel(String project, String title, List<String> prompts) { return newReel(project, title, prompts, J.obj()); }
    public static J newReel(String project, String title, List<String> prompts, J extra) {
        J b = J.obj("project_id", project, "title", title, "prompts", prompts);
        for (String k : extra.keys()) b.put(k, extra.get(k));
        return ok("/api/reels", b);
    }

    /** Ask again every half second until the answer is truthy (not null, false, 0 or empty); fail after the time. */
    public static <T> T waitFor(Supplier<T> fn, String what) { return waitFor(fn, what, 40); }

    public static <T> T waitFor(Supplier<T> fn, String what, double seconds) {
        long end = System.currentTimeMillis() + (long) (seconds * 1000);
        while (System.currentTimeMillis() < end) {
            T v = fn.get();
            if (v != null && !Boolean.FALSE.equals(v) && !(v instanceof J j && !j.truthy())
                    && !(v instanceof java.util.Collection<?> c && c.isEmpty()) && !"".equals(v)) return v;
            sleep(0.5);
        }
        throw new AssertionError("timed out waiting for " + what);
    }

    public static void sleep(double seconds) {
        try {
            Thread.sleep((long) (seconds * 1000));
        } catch (InterruptedException e) {
            throw new AssertionError("interrupted");
        }
    }

    public static J clip(String rid, String cid) { return reel(rid).get("clips").byId(cid); }

    public static J importAndWait(J reel, int clipIndex, Path video) {
        String rid = reel.str("id"), cid = reel.get("clips").get(clipIndex).str("id");
        ok("/api/reels/" + rid + "/clips/" + cid + "/import", J.obj("path", video));
        waitFor(() -> List.of("ready", "error").contains(clip(rid, cid).str("status")), "clip crop");
        J c = clip(rid, cid);
        Check.eq(c.str("status"), "ready", c);
        return c;
    }

    public static J built(J reel) { return ok("/api/reels/" + reel.str("id") + "/build?wait=1"); }

    public static J outline() { return get("/api/outline"); }
    public static J outline(Object since) { return get("/api/outline?since=" + since); }

    /**
     * (2026-12-01) A scene only uses the video's or its project's own pictures and ready background elements: these
     * Catalog pictures become cards of the video, and these elements its Components → Elements (added to what it has).
     */
    public static void ownFor(String base, List<?> pics, List<?> els) {
        String rid = base.split("/")[3];
        for (Object p : pics) {
            String i = String.valueOf(J.plain(p));
            if (!i.startsWith("img-")) continue;
            J c = ok("/api/reels/" + rid + "/images", J.obj("kind", "thing", "name", "own " + i));
            ok("/api/reels/" + rid + "/images/" + c.str("id") + "/image?from_image=" + i, J.obj());
        }
        if (!els.isEmpty()) {
            J have = reel(rid).opt("elements");
            J all = have.truthy() ? have.copy() : J.arr();
            int n = all.size(), k = 0;
            for (Object o : els) {
                J e = J.of(o), one = J.obj("name", "own " + (n + k++));
                for (String a : List.of("element", "image")) if (e.has(a)) one.put(a, e.get(a));
                all.add(one);
            }
            ok("/api/reels/" + rid, J.obj("elements", all));
        }
    }

    // ---------- accounts ----------

    public static J igAccount(String name, String uid) { return igAccount(name, uid, "IGTOKEN"); }
    public static J igAccount(String name, String uid, String token) {
        return ok("/api/accounts/instagram", J.obj("name", name, "ig_user_id", uid, "access_token", token)).get("account");
    }

    public static J account(String platform, String aid) { return state().get("accounts").get(platform).byId(aid); }

    /** The page a sign-in came back to, and what the studio asked Google for. */
    public record SignIn(Http.Res page, Map<String, String> asked) {}

    public static SignIn ytSignin() { return ytSignin("GOODCODE", null, ""); }
    /** Sign a YouTube channel in through the stand-in Google, as the browser would. */
    public static SignIn ytSignin(String code, String account, String name) {
        ok("/api/youtube/client", J.obj("client_id", "123-abc.apps.googleusercontent.com", "client_secret", "SECRET"));
        J d = ok(account != null ? "/api/accounts/youtube/" + account + "/signin" : "/api/accounts/youtube", J.obj("name", name));
        Map<String, String> q = Text.query(java.net.URI.create(d.str("auth_url")).getRawQuery());
        testsupport.helpers.standins.Mock.tokens.put("challenge", q.get("code_challenge"));
        return new SignIn(Http.call("GET", "/?state=" + Text.quote(q.get("state")) + "&code=" + code), q);
    }

    /** Set which accounts a project posts to (null: leave that platform's as they are). */
    public static J link(String project, List<?> instagram, List<?> youtube) {
        J have = project(project).opt("accounts");
        Object ig = instagram != null ? instagram : have.opt("instagram").isNull() ? List.of() : have.get("instagram");
        Object yt = youtube != null ? youtube : have.opt("youtube").isNull() ? List.of() : have.get("youtube");
        return ok("/api/projects", J.obj("id", project, "accounts", J.obj("instagram", ig, "youtube", yt)));
    }

    public static J posted(String rid, String platform, String aid) { return posted(rid, platform, aid, 60); }
    public static J posted(String rid, String platform, String aid, int seconds) {
        return waitFor(() -> {
            J x = reel(rid).get("publish").get(platform).get(aid);
            return List.of("posted", "failed").contains(x.str("state")) ? x : null;
        }, platform + " upload", seconds);
    }

    // ---------- the page and the add-ons ----------

    /** The studio page's own scripts, in the order static/index.html loads them. */
    public static List<String> pageScripts() {
        return Text.findAll("<script src=\"(/[^\"]+\\.js)\"></script>", Text.read(Env.ROOT.resolve("static/index.html")));
    }

    public static String pageSource() {
        return String.join("\n", pageScripts().stream().map(p -> Text.read(Env.ROOT.resolve("static" + p))).toList());
    }

    /** An add-on's page code: the scripts its addon.json lists, in order. */
    public static String addonSource(String folder) {
        Path f = Env.ROOT.resolve("user-additional-features").resolve(folder);
        J meta = J.parse(Text.read(f.resolve("addon.json")));
        return String.join("\n", meta.get("scripts").map(p -> Text.read(f.resolve(p.str()))));
    }

    public static boolean addonThere(String id) {
        boolean there = state().get("addons").any(a -> a.str("id").equals(id) && !a.truthy("problem"));
        if (!there) Env.skip("the " + id + " add-on's checks (it isn't installed)");
        return there;
    }

    /** A call to another studio: status 0 when nothing answers there. */
    public record Other(int status, J json, String text) {}

    public static Other callOn(int port, String method, String path, Object body) {
        try {
            Http.Res r = Http.trySend("http://127.0.0.1:" + port + path, method,
                    body == null ? null : J.of(body).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    Map.of("Content-Type", "application/json"), 5);
            if (r.status() >= 400) return new Other(r.status(), J.NULL, r.text().length() > 300 ? r.text().substring(0, 300) : r.text());
            return new Other(r.status(), r.text().isEmpty() ? J.NULL : r.json(), r.text());
        } catch (IOException e) {
            return new Other(0, J.NULL, "");
        }
    }

    public static boolean isFile(Path p) { return Files.isRegularFile(p); }
}
