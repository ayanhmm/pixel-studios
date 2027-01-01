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
    public static JsonValue ok(String path, Object body) { return ok("POST", path, body); }
    /** POST with no body. */
    public static JsonValue ok(String path) { return ok("POST", path, null); }
    public static JsonValue get(String path) { return ok("GET", path, null); }
    public static JsonValue delete(String path) { return ok("DELETE", path, null); }

    public static JsonValue ok(String method, String path, Object body) {
        Http.Res r = Http.call(method, path, body);
        if (r.status() != 200) throw new AssertionError(method + " " + path + " -> " + r);
        return r.json();
    }

    /** Upload a file; must succeed. */
    public static JsonValue okRaw(String path, Path f) {
        Http.Res r = Http.upload(path, f);
        if (r.status() != 200) throw new AssertionError(path + " -> " + r);
        return r.json();
    }

    public static JsonValue state() { return get("/api/state"); }
    public static JsonValue reel(String rid) { return state().get("reels").byId(rid); }
    public static JsonValue project(String pid) { return state().get("projects").byId(pid); }

    public static JsonValue newReel(String project, String title) { return newReel(project, title, List.of("a")); }
    public static JsonValue newReel(String project, String title, List<String> prompts) { return newReel(project, title, prompts, JsonValue.obj()); }
    public static JsonValue newReel(String project, String title, List<String> prompts, JsonValue extra) {
        JsonValue b = JsonValue.obj("project_id", project, "title", title, "prompts", prompts);
        for (String k : extra.keys()) b.put(k, extra.get(k));
        return ok("/api/reels", b);
    }

    /** Ask again every half second until the answer is truthy (not null, false, 0 or empty); fail after the time. */
    public static <T> T waitFor(Supplier<T> fn, String what) { return waitFor(fn, what, 40); }

    public static <T> T waitFor(Supplier<T> fn, String what, double seconds) {
        long end = System.currentTimeMillis() + (long) (seconds * 1000);
        while (System.currentTimeMillis() < end) {
            T v = fn.get();
            if (v != null && !Boolean.FALSE.equals(v) && !(v instanceof JsonValue j && !j.truthy())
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

    public static JsonValue clip(String rid, String cid) { return reel(rid).get("clips").byId(cid); }

    public static JsonValue importAndWait(JsonValue reel, int clipIndex, Path video) {
        String rid = reel.str("id"), cid = reel.get("clips").get(clipIndex).str("id");
        ok("/api/reels/" + rid + "/clips/" + cid + "/import", JsonValue.obj("path", video));
        waitFor(() -> List.of("ready", "error").contains(clip(rid, cid).str("status")), "clip crop");
        JsonValue c = clip(rid, cid);
        Check.eq(c.str("status"), "ready", c);
        return c;
    }

    public static JsonValue built(JsonValue reel) { return ok("/api/reels/" + reel.str("id") + "/build?wait=1"); }

    public static JsonValue outline() { return get("/api/outline"); }
    public static JsonValue outline(Object since) { return get("/api/outline?since=" + since); }

    /**
     * (2026-12-01) A scene only uses the video's or its project's own pictures and ready background elements: these
     * Catalog pictures become cards of the video, and these elements its Components → Elements (added to what it has).
     */
    public static void ownFor(String base, List<?> pics, List<?> els) {
        String rid = base.split("/")[3];
        for (Object p : pics) {
            String i = String.valueOf(JsonValue.plain(p));
            if (!i.startsWith("img-")) continue;
            JsonValue c = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "thing", "name", "own " + i));
            ok("/api/reels/" + rid + "/images/" + c.str("id") + "/image?from_image=" + i, JsonValue.obj());
        }
        if (!els.isEmpty()) {
            JsonValue have = reel(rid).opt("elements");
            JsonValue all = have.truthy() ? have.copy() : JsonValue.arr();
            int n = all.size(), k = 0;
            for (Object o : els) {
                JsonValue e = JsonValue.of(o), one = JsonValue.obj("name", "own " + (n + k++));
                for (String a : List.of("element", "image")) if (e.has(a)) one.put(a, e.get(a));
                all.add(one);
            }
            ok("/api/reels/" + rid, JsonValue.obj("elements", all));
        }
    }

    // ---------- accounts ----------

    public static JsonValue igAccount(String name, String uid) { return igAccount(name, uid, "IGTOKEN"); }
    public static JsonValue igAccount(String name, String uid, String token) {
        return ok("/api/accounts/instagram", JsonValue.obj("name", name, "ig_user_id", uid, "access_token", token)).get("account");
    }

    public static JsonValue account(String platform, String aid) { return state().get("accounts").get(platform).byId(aid); }

    /** The page a sign-in came back to, and what the studio asked Google for. */
    public record SignIn(Http.Res page, Map<String, String> asked) {}

    public static SignIn ytSignin() { return ytSignin("GOODCODE", null, ""); }
    /** Sign a YouTube channel in through the stand-in Google, as the browser would. */
    public static SignIn ytSignin(String code, String account, String name) {
        ok("/api/youtube/client", JsonValue.obj("client_id", "123-abc.apps.googleusercontent.com", "client_secret", "SECRET"));
        JsonValue d = ok(account != null ? "/api/accounts/youtube/" + account + "/signin" : "/api/accounts/youtube", JsonValue.obj("name", name));
        Map<String, String> q = Text.query(java.net.URI.create(d.str("auth_url")).getRawQuery());
        testsupport.helpers.standins.Mock.tokens.put("challenge", q.get("code_challenge"));
        return new SignIn(Http.call("GET", "/?state=" + Text.quote(q.get("state")) + "&code=" + code), q);
    }

    /** Set which accounts a project posts to (null: leave that platform's as they are). */
    public static JsonValue link(String project, List<?> instagram, List<?> youtube) {
        JsonValue have = project(project).opt("accounts");
        Object ig = instagram != null ? instagram : have.opt("instagram").isNull() ? List.of() : have.get("instagram");
        Object yt = youtube != null ? youtube : have.opt("youtube").isNull() ? List.of() : have.get("youtube");
        return ok("/api/projects", JsonValue.obj("id", project, "accounts", JsonValue.obj("instagram", ig, "youtube", yt)));
    }

    public static JsonValue posted(String rid, String platform, String aid) { return posted(rid, platform, aid, 60); }
    public static JsonValue posted(String rid, String platform, String aid, int seconds) {
        return waitFor(() -> {
            JsonValue x = reel(rid).get("publish").get(platform).get(aid);
            return List.of("posted", "failed").contains(x.str("state")) ? x : null;
        }, platform + " upload", seconds);
    }

    // ---------- the page and the add-ons ----------

    /** The studio page's own scripts, in the order static/index.html loads them. */
    public static List<String> pageScripts() {
        return Text.findAll("<script src=\"(/[^\"]+\\.js)\"></script>", Text.read(TestEnvironment.ROOT.resolve("static/index.html")));
    }

    public static String pageSource() {
        // (2026-12-31) /help-texts.js is made by the studio from static/help-texts/, not a file. The "?" words that were in
        // the page code are in those files now, so they come with it (a check that looks for a sentence still finds it).
        List<String> parts = new java.util.ArrayList<>(pageScripts().stream().filter(p -> !p.equals("/help-texts.js") && !p.equals("/lists.js")).map(p -> Text.read(TestEnvironment.ROOT.resolve("static" + p))).toList());
        try (java.util.stream.Stream<Path> s = java.nio.file.Files.list(TestEnvironment.ROOT.resolve("static/help-texts"))) {
            s.filter(p -> p.toString().endsWith(".json")).sorted().forEach(p -> parts.add(Text.read(p)));
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        // (2027-01-01) and /lists.js, made from src/main/resources/configs/lists/: the warnings' words moved there from the page code
        try (java.util.stream.Stream<Path> s = java.nio.file.Files.list(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists"))) {
            s.filter(p -> p.toString().endsWith(".json")).sorted().forEach(p -> parts.add(Text.read(p)));
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        return String.join("\n", parts);
    }

    /** An add-on's page code: the scripts its addon.json lists, in order, then its "?" words (its help_texts file). */
    public static String addonSource(String folder) {
        Path f = TestEnvironment.ROOT.resolve("user-additional-features").resolve(folder);
        JsonValue meta = JsonValue.parse(Text.read(f.resolve("addon.json")));
        String code = String.join("\n", meta.get("scripts").map(p -> Text.read(f.resolve(p.str()))));
        return meta.opt("help_texts").isString() ? code + "\n" + Text.read(f.resolve(meta.str("help_texts"))) : code;
    }

    public static boolean addonThere(String id) {
        boolean there = state().get("addons").any(a -> a.str("id").equals(id) && !a.truthy("problem"));
        if (!there) TestEnvironment.skip("the " + id + " add-on's checks (it isn't installed)");
        return there;
    }

    /** A call to another studio: status 0 when nothing answers there. */
    public record Other(int status, JsonValue json, String text) {}

    public static Other callOn(int port, String method, String path, Object body) { return callOn(port, method, path, body, 5); }

    /** The same, waiting this many seconds for the answer (an export makes a video before it answers). */
    public static Other callOn(int port, String method, String path, Object body, int seconds) {
        try {
            Http.Res r = Http.trySend("http://127.0.0.1:" + port + path, method,
                    body == null ? null : JsonValue.of(body).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    Map.of("Content-Type", "application/json"), seconds);
            if (r.status() >= 400) return new Other(r.status(), JsonValue.NULL, r.text().length() > 300 ? r.text().substring(0, 300) : r.text());
            return new Other(r.status(), r.text().isEmpty() ? JsonValue.NULL : r.json(), r.text());
        } catch (IOException e) {
            return new Other(0, JsonValue.NULL, "");
        }
    }

    public static boolean isFile(Path p) { return Files.isRegularFile(p); }
}
