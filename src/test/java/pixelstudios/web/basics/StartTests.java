package pixelstudios.web.basics;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: basics, security, settings, migration. */
final class StartTests {
    private StartTests() {}

    static void basics(TestContext ctx) {
        JsonValue s = state();
        JsonValue sites = s.get("sites");
        check(sites.filter(x -> x.str("kind").equals("video") && !x.opt("type").is("api") && !x.truthy("local")).size() == 17, "video sites", sites);
        eq(sites.filter(x -> x.str("kind").equals("video") && x.opt("type").is("api")).stream().map(x -> x.str("name")).toList(), List.of("NASA videos", "Wikimedia Commons videos"));
        eq(sites.filter(x -> x.str("kind").equals("clipping")).size(), 6);
        check(sites.strs("id").containsAll(Set.of("kling", "pixverse", "seedance-dreamina", "opusclip", "vizard")), sites.strs("id"));
        eq(s.get("projects").strs("id").stream().sorted().toList(), List.of("anime-shorts", "cinematic-nature", "funny-animals"));
        eq(s.get("accounts").keys().stream().sorted().toList(), List.of("instagram", "youtube"));
        check(s.get("youtube_client").has("redirect_uri"));
        String all = s.toString();
        check(!all.contains("access_token") && !all.contains("refresh_token") && !all.contains("client_secret"), "a secret in the state");
        check(s.get("config").str("inbox").endsWith("downloads"));
        eq(s.get("config").str("user_data"), ctx.data.toString());
        JsonValue kling = sites.byId("kling");
        eq(kling.get("match_domains"), List.of("klingai.com"));
        eq(kling.str("plan"), "free + paid");
        check(kling.get("custom").isFalse());
        Http.Res html = Http.call("GET", "/");
        check(html.status() == 200 && html.has("Pixel Studios"));
        List<Http.Res> scripts = Api.pageScripts().stream().map(p -> Http.call("GET", p)).toList();
        check(!scripts.isEmpty() && scripts.stream().allMatch(r -> r.status() == 200) && scripts.stream().anyMatch(r -> r.has("function render")));
        check(Files.exists(ctx.data.resolve("work/projects/cinematic-nature.json")) && Files.exists(ctx.data.resolve("settings/settings.json")));
        JsonValue f = Text.json(ctx.data.resolve("settings/settings.json"));
        eq(f.num("_v"), 1);
        check(f.has("_at"));
        eq(f.get("watch_folders"), List.of());
        eq(s.get("projects").byId("cinematic-nature").str("format"), "vertical");
    }

    static void security(TestContext ctx) {
        serverConfigsStayOff();
        // other websites can't use the API (DNS rebinding / CSRF)
        eq(Http.call("GET", "/api/state", null, Map.of("Host", "evil.example")).status(), 403, "evil host allowed");
        eq(Http.call("POST", "/api/settings", JsonValue.obj("watch_folders", JsonValue.arr()), Map.of("Origin", "https://evil.example")).status(), 403);
        // files: only videos inside reels/ and downloads/, nothing else, no escaping the folders
        for (String path : List.of("/user-data/settings/settings.json", "/user-data/settings.json", "/user-data/instagram.json", "/../src/main/resources/configs/server/server.json", "/%2e%2e/server.py",
                "/user-data/../src/main/resources/configs/server/server.json")) {
            String out = Programs.run("curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", TestEnvironment.B + path).stdout();
            check(out.equals("403") || out.equals("404"), path, out);
        }
        // a body over maxBodyBytes is refused before it is read (curl: the Java client sets Content-Length itself)
        String tooBig = Programs.run("sh", "-c", "head -c 34000000 /dev/zero | tr '\\0' 'a' | curl -s -w '\\n%{http_code}' -X POST "
                + "-H 'Content-Type: application/json' --data-binary @- " + TestEnvironment.B + "/api/settings").stdout().strip();
        check(tooBig.endsWith("413"), "a body over the limit should be refused with 413", tooBig);
        // (2026-12-24) ...and asked about, not just refused: the answer says what the page needs for its pop-up
        check(tooBig.contains("\"ask\":\"big\"") && tooBig.contains("\"room\""), "the refusal should carry what the pop-up needs", tooBig);
        // with the person's yes (X-Allow-Big) the same body is read: here it isn't JSON, so it ends as a bad request, not a 413
        String allowed = Programs.run("sh", "-c", "head -c 34000000 /dev/zero | tr '\\0' 'a' | curl -s -o /dev/null -w '%{http_code}' -X POST "
                + "-H 'Content-Type: application/json' -H 'X-Allow-Big: 1' --data-binary @- " + TestEnvironment.B + "/api/settings").stdout().strip();
        check(allowed.equals("400"), "with the yes the body is read (and here found not to be JSON)", allowed);
        eq(Http.call("GET", "/api/state").status(), 200, "the studio stopped answering after an oversized body");

        Http.Res nope = Http.call("GET", "/api/nope");
        check(nope.status() == 404 && nope.json().has("error"), nope);
        // the studio's own names work (pixelstudios.localhost too), and pages have clean addresses
        Http.Res page = Http.call("GET", "/inbox", null, Map.of("Host", "pixelstudios.localhost:" + TestEnvironment.PORT));
        check(page.status() == 200 && page.has("<title>Pixel Studios</title>"), page);
        for (String path : List.of("/home", "/cinematic-nature/r-123456", "/help-instagram")) {
            Http.Res p = Http.call("GET", path);
            check(p.status() == 200 && Api.pageScripts().stream().allMatch(src -> p.has("src=\"" + src + "\"")), path);
        }
        Http.Res intro = Http.call("GET", "/intro");
        check(intro.status() == 200 && intro.has("Start creating"));
        for (String[] moved : new String[][] {{"/intro.html", "/intro"}, {"/index.html", "/"}}) {
            String out = Programs.run("curl", "-s", "-o", "/dev/null", "-w", "%{http_code} %{redirect_url}", TestEnvironment.B + moved[0]).stdout();
            check(out.startsWith("301") && out.endsWith(moved[1]), moved[0], out);
        }
        eq(Http.call("GET", "/nope.css").status(), 404);
        // byte ranges: one range is served; a start past the end or a backwards or broken range gets 416 with the size; a
        // unit that isn't bytes, or several ranges, is ignored and the whole file sent (RFC 9110 14.2)
        String script = Api.pageScripts().get(0);
        long full = Http.call("GET", script).bytes().length;
        Http.Res part = Http.call("GET", script, null, Map.of("Range", "bytes=0-9"));
        check(part.status() == 206 && part.bytes().length == 10 && ("bytes 0-9/" + full).equals(part.header("Content-Range")), part.status(), part.header("Content-Range"));
        Http.Res tail = Http.call("GET", script, null, Map.of("Range", "bytes=-5"));
        check(tail.status() == 206 && tail.bytes().length == 5, tail.status());
        for (String bad : List.of("bytes=" + full + "-", "bytes=" + (full + 10) + "-" + (full + 20), "bytes=9-3", "bytes=abc-", "bytes=-0")) {
            Http.Res r = Http.call("GET", script, null, Map.of("Range", bad));
            check(r.status() == 416 && ("bytes */" + full).equals(r.header("Content-Range")), bad, r.status(), r.header("Content-Range"));
        }
        for (String ignored : List.of("items=0-9", "bytes=0-1,5-6")) {
            Http.Res r = Http.call("GET", script, null, Map.of("Range", ignored));
            check(r.status() == 200 && r.bytes().length == full && r.header("Content-Range").isEmpty(), ignored, r.status(), r.header("Content-Range"));
        }
        eq(Http.call("GET", "/home", null, Map.of("Host", "evil.example")).status(), 403, "evil host got a page");
        eq(Http.raw("POST", "/api/settings", "{bad".getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json")).status(), 400);
    }

    static void settings(TestContext ctx) throws java.io.IOException {
        JsonValue c = ok("/api/settings", JsonValue.obj("watch_folders", JsonValue.arr(ctx.extraWatch, " "), "accept_unknown_source", false, "ffmpeg_threads", 99));
        eq(c.get("watch_folders"), JsonValue.arr(ctx.extraWatch));
        check(c.get("accept_unknown_source").isFalse());
        eq(c.num("ffmpeg_threads"), 8);
        ok("/api/settings", JsonValue.obj("watch_folders", JsonValue.arr(), "accept_unknown_source", true, "ffmpeg_threads", 2));
        String[][] docs = {{"human", "# Pixel Studios"}, {"agents", "guide for AI agents"}, {"instagram", "instagram_business_account"}};
        for (String[] doc : docs) {
            JsonValue d = Api.get("/api/docs/" + doc[0]);
            check(d.str("text").contains(doc[1]) && d.str("name").endsWith(".md") && d.truthy("updated"), doc[0]);
        }
        String guide = Api.get("/api/docs/human").str("text");   // README.md's opening, then docs/guide/ in order, without their own titles
        check(guide.startsWith("# Pixel Studios") && guide.contains("\n## Start it") && guide.contains("\n## Connect YouTube") && guide.contains("\n## Add-ons")
                && guide.indexOf("\n## Start it") < guide.indexOf("\n## Add-ons") && !guide.contains("\n## Install and run") && !guide.contains("\n# Basics"), "the joined guide");
        GuideChecks.run(guide);   // the parts guides.js names, and every link and picture of the guide files
        eq(Http.call("GET", "/api/docs/secret").status(), 404);
    }

    /** Older data: one Instagram/YouTube connection each, and one publish record per platform, become accounts. */
    static void migration(TestContext ctx) {
        JsonValue s = state();
        JsonValue igs = s.get("accounts").get("instagram");
        // (2026-12-27) the publishing add-on checks each account 20 s after start and then keeps the name Instagram gives
        // (the stand-in's test_account); a slow run (the traced map run) can get here after that check, so the old name
        // is only expected before it. The id and the token can only have come from the old file.
        JsonValue ig0 = igs.get(0);
        check(igs.size() == 1 && ig0.truthy("connected") && ig0.str("ig_user_id").equals("999")
                && ig0.str("username").equals(ig0.truthy("checked") ? "test_account" : "old_user"), igs);
        String ig = igs.get(0).str("id");
        check(s.get("youtube_client").truthy("has_client") && s.get("youtube_client").str("client_id").startsWith("123-"));
        JsonValue yts = s.get("accounts").get("youtube");
        check(yts.size() == 1 && yts.get(0).str("name").equals("Earlier posts") && !yts.get(0).truthy("connected"), yts);
        for (JsonValue p : s.get("projects"))   // the old single connection applied to every project
            eq(p.get("accounts").get("instagram"), List.of(ig), p);
        JsonValue r = s.get("reels").byId("r-aaaaaa");
        JsonValue x = r.get("publish").get("instagram").get(ig);
        check(x.str("state").equals("posted") && x.str("media_id").equals("MEDIA9") && x.get("details").str("caption").equals("Old caption")
                && x.get("stats").num("likes") == 3, x);
        JsonValue r2 = s.get("reels").byId("r-bbbbbb");
        JsonValue y = r2.get("publish").get("youtube").get(yts.get(0).str("id"));
        check(y.str("state").equals("posted") && y.str("video_id").equals("VIDOLD") && y.get("linked").isFalse(), y);
        Path d = ctx.data;
        // (2027-01-01) the keys each add-on kept are in the one keys file, owner-only, and the old files are gone
        JsonValue keys = Text.json(d.resolve("keys/keys.json"));
        check(keys.is("online-models/old-model", "TEST-old-online-key") && keys.get("autopilot/p-old").is(JsonValue.arr("TEST-old-ap-1", "TEST-old-ap-2")), "the old keys were moved");
        check(testsupport.helpers.FileModes.ownerOnly(d.resolve("keys/keys.json")) && !Files.exists(d.resolve("online-models/keys.json")) && !Files.exists(d.resolve("autopilot/keys.json")), "the old keys' files are gone");
        check(!state().toString().contains("TEST-old-"), "a key reached the page");
        for (String gone : List.of("instagram.json", "youtube.json", "work/reels/old-one--aaaaaa/publish/instagram.json", "work/reels/old-one--aaaaaa/stats.json",
                "work/reels/old-two--bbbbbb/publish/youtube.json"))
            check(!Files.exists(d.resolve(gone)), gone);
        check(Files.exists(d.resolve("work/reels/old-one--aaaaaa/publish/instagram/" + ig + ".json")));
        check(!Text.json(d.resolve("work/reels/old-one--aaaaaa/reel.json")).has("post_status"));
        check(Files.exists(d.resolve("work/projects")) && !Files.exists(d.resolve("styles")) && !Files.exists(d.resolve("projects")));
        // the older flat user-data/ moved into folders, and the paths stored in its files with it (only real paths)
        for (String old : List.of("reels", "ideas", "images", "settings.json")) check(!Files.exists(d.resolve(old)), old);
        JsonValue idea = Text.json(d.resolve("work/ideas/i-oldidea.json"));
        String file = idea.get("images").get(0).str("file");
        check(file.equals("media/images/ideas/old.jpg") && Files.exists(d.resolve(file)), idea);
        check(idea.str("mime").equals("audio/wav") && idea.str("kind_test").equals("audio") && idea.str("gone").equals("images/ideas/missing.jpg"), idea);
        check(Files.exists(d.resolve("versions/work/reels")) || !Files.exists(d.resolve("versions/reels")));
        // layout 3: folders and fields named as the screen names them; files keep their names, records point to them
        check(!r2.has("story"), r2);
        String hero = r2.get("images").get(0).str("image");
        check(hero.equals("work/reels/old-two--bbbbbb/images/hero.png") && Files.exists(d.resolve(hero)), r2);
        JsonValue c1 = r2.get("clips").get(0);
        check(!c1.has("image_refs") && c1.get("images").is(JsonValue.obj("thing_sizes", JsonValue.arr(120), "characters", JsonValue.arr("s-aaa"))) && !c1.has("pictures") && !c1.has("story_refs"), c1);
        JsonValue onDisk = Text.json(d.resolve("work/reels/old-two--bbbbbb/clips/c-old1.json"));
        check(onDisk.has("images") && !onDisk.has("pictures"), onDisk);
        check(Files.exists(d.resolve("catalog/tags.json")) && !Files.exists(d.resolve("templates")) && Files.exists(d.resolve("connections/sites/old-pics.json")));
        eq(s.get("sites").byId("old-pics").str("kind"), "images");
        eq(Text.json(d.resolve("connections/sites/old-pics.json")).str("kind"), "images");
        eq(Text.json(d.resolve("settings/layout.json")).num("layout"), 3);
    }

    /** (2027-01-02) Nothing in a config entry marked SERVER (ConfigKinds) reaches the page: no web address from one is in
     *  /api/state. The shipped files are read here as they are, the studio's and each add-on's. */
    private static void serverConfigsStayOff() {
        String all = state().toString();
        List<Path> roots = new java.util.ArrayList<>(List.of(Path.of("src/main/resources/configs")));
        try (var s = Files.list(Path.of("user-additional-features"))) {
            s.map(d -> d.resolve("resources/configs")).filter(Files::isDirectory).forEach(roots::add);
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        int checked = 0;
        List<String> seen = new java.util.ArrayList<>();
        for (Path root : roots) {
            try (var files = Files.walk(root)) {
                for (Path f : files.filter(x -> x.toString().endsWith(".json")).toList()) {
                    String name = root.relativize(f).toString().replace('\\', '/').replaceAll("\\.json$", "");
                    if (pixelstudios.config.ConfigKinds.seen(name) != pixelstudios.config.ConfigKinds.Seen.SERVER) continue;
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(https?://[^\"\\s]{8,})\"").matcher(Files.readString(f));
                    while (m.find()) { if (all.contains(m.group(1))) seen.add(name + ": " + m.group(1)); checked++; }
                }
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        check(seen.isEmpty(), "a SERVER config's address is in /api/state", seen);
        check(checked > 0, "no SERVER config addresses were found to check");
        eq(pixelstudios.config.ConfigKinds.seen("sites/video/kling"), pixelstudios.config.ConfigKinds.Seen.PAGE);
        eq(pixelstudios.config.ConfigKinds.seen("catalog/sound-cues/conch"), pixelstudios.config.ConfigKinds.Seen.SERVER);
        eq(pixelstudios.config.ConfigKinds.seen("a-new-kind/x"), pixelstudios.config.ConfigKinds.Seen.SERVER);
    }
}
