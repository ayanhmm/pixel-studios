package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** What publishing_addon looks at in a studio with no publishing, or with one platform only. */
final class PublishingChecks {
    static final String NO_PUBLISH = "Publishing cannot connect. Ask the administrator.";

    private final String ig, yt, rid, rid2, pid, folder, folder2;
    private final Map<Path, byte[]> signins;

    PublishingChecks(String ig, String yt, String rid, String rid2, String pid, String folder, String folder2, Map<Path, byte[]> signins) {
        this.ig = ig;
        this.yt = yt;
        this.rid = rid;
        this.rid2 = rid2;
        this.pid = pid;
        this.folder = folder;
        this.folder2 = folder2;
        this.signins = signins;
    }

    private record Route(String method, String path, JsonValue body) {}

    private static Route post(String path, Object... body) { return new Route("POST", path, JsonValue.obj(body)); }

    private static void gone(int port, List<Route> routes) {
        for (Route x : routes) {
            Variants.Answer a = Variants.call(port, x.method(), x.path(), x.body());
            check(a.status() == 404 && a.body().is(JsonValue.obj("error", NO_PUBLISH)), x.method(), x.path(), a);
        }
    }

    private static List<Route> routes(String pl, String aid, String video) {
        String base = "/api/reels/" + video + "/publish/" + pl + "/" + aid;
        List<Route> out = new ArrayList<>(List.of(post(base, "caption", "x"), post(base + "/upload"), post(base + "/schedule", "at", "2027-01-01T10:00:00+05:30"),
                post(base + "/forget"), post(base + "/stats"), post("/api/publish/" + pl + "/stats"),
                post("/api/publish/" + pl + "/" + aid + "/stats"), post("/api/accounts/" + pl, "name", "x"),
                post("/api/accounts/" + pl + "/" + aid, "name", "x"), post("/api/accounts/" + pl + "/" + aid + "/test"),
                new Route("DELETE", "/api/accounts/" + pl + "/" + aid, null)));
        if (pl.equals("youtube")) {
            out.add(post("/api/youtube/client", "client_id", "x"));
            out.add(post("/api/accounts/youtube/" + aid + "/signin"));
        } else {
            out.add(new Route("GET", "/api/docs/instagram", null));
        }
        return out;
    }

    private static JsonValue record(int port, String video, String pl, String aid) {
        return Variants.call(port, "GET", "/api/reels/" + video, null).body().get("publish").get(pl).get(aid);
    }

    private static void cameDue(int port, String video, String pl, String aid, String words) {
        JsonValue x = Api.waitFor(() -> {
            JsonValue now = record(port, video, pl, aid);
            return now.truthy("schedule") ? null : now;
        }, "the overdue schedule", 30);
        check(x.get("state").is("failed") && x.str("error").contains(words) && x.str("error").startsWith("Scheduled for "), x);
    }

    /** The platform whose files must be as they were; "" = every sign-in. */
    private void unchanged(Path data, String platform) {
        signins.forEach((rel, bytes) -> {
            if (rel.toString().contains(platform))
                check(java.util.Arrays.equals(Text.bytes(data.resolve(rel)), bytes), "a sign-in file changed: " + rel.getName(0));
        });
    }

    private void historyAndMarking(int port, Path data, JsonValue s) {
        JsonValue x = record(port, rid, "instagram", ig);
        check(x.get("state").is("posted") && x.get("media_id").is("MEDIA42") && x.get("sent").get("caption").is("Addon video #addon"), x);
        eq(s.get("accounts").get("instagram").byId(ig).get("label"), "Addon page");
        String base = "/api/reels/" + rid + "/publish/youtube/" + yt + "/mark";
        Variants.Answer a = Variants.call(port, "POST", base, JsonValue.obj("posted", true, "url", "https://www.youtube.com/watch?v=BYHAND"));
        check(a.status() == 200 && a.body().get("publish").get("youtube").get(yt).get("state").is("posted")
                && a.body().get("publish").get("youtube").get(yt).get("manual").isTrue(), a);
        check(!a.body().get("publish").get("youtube").get(yt).has("error"), a);
        a = Variants.call(port, "POST", base, JsonValue.obj("posted", false));
        check(a.status() == 200 && a.body().get("publish").get("youtube").get(yt).get("state").is("ready"), a);
        a = Variants.call(port, "POST", "/api/reels/" + rid, JsonValue.obj("posted", JsonValue.obj("where", "elsewhere")));
        check(a.status() == 200 && a.body().get("posted").get("where").is("elsewhere"), a);
        a = Variants.call(port, "POST", "/api/reels/" + rid + "/thumbnail", JsonValue.obj("frame", 0.5));
        check(a.status() == 200 && Files.exists(data.resolve(a.body().get("thumb").str("file"))), a);
    }

    void absent(int port, Path data, JsonValue s) {
        check(s.get("addons").strs("id").stream().filter(a -> !a.startsWith("autopilot-")).toList().equals(List.of("agent-autopilot"))
                && !s.has("youtube_client"), s.get("addons"));
        cameDue(port, rid, "youtube", yt, NO_PUBLISH);
        cameDue(port, rid2, "instagram", ig, NO_PUBLISH);
        JsonValue onDisk = Text.json(data.resolve("work/reels/" + folder + "/publish/youtube/" + yt + ".json"));
        check(onDisk.get("status").is("error") && onDisk.str("error").contains(NO_PUBLISH) && !onDisk.has("schedule"), onDisk);
        JsonValue v = Variants.call(port, "GET", "/api/reels/" + rid, null).body();
        check(!v.has("youtube_kind") && !v.get("publish").get("instagram").get(ig).has("details"), v.get("publish"));
        eq(Api.callOn(port, "GET", "/api/outline", null).status(), 200);
        List<Route> all = new ArrayList<>(routes("instagram", ig, rid));
        all.addAll(routes("youtube", yt, rid));
        all.add(post("/api/connections/check"));
        gone(port, all);
        Api.Other page = Api.callOn(port, "GET", "/?state=x&code=y", null);
        check(page.status() == 404 && page.text().contains(NO_PUBLISH), page.status(), page.text());
        eq(Api.callOn(port, "GET", "/addons/publishing/page/publishing.js", null).status(), 404);
        historyAndMarking(port, data, s);
        // a project saved meanwhile keeps its publishing settings and accounts
        Variants.Answer a = Variants.call(port, "POST", "/api/projects", JsonValue.obj("id", pid, "name", "Renamed", "yt_privacy", "nonsense"));
        JsonValue d = a.body();
        check(a.status() == 200 && d.get("yt_privacy").is("unlisted") && d.get("caption_template").is("{title} #addon")
                && d.get("accounts").is(JsonValue.obj("instagram", JsonValue.arr(ig), "youtube", JsonValue.arr(yt))), a);
        // an agent's script still makes its video, and its captions wait in the records
        a = Variants.call(port, "POST", "/api/agent-scripts", JsonValue.obj("title", "Addon script", "project", pid, "caption", "kept caption", "youtube_title", "Kept title"));
        eq(a.status(), 200, a);
        Variants.Answer made = Variants.call(port, "POST", "/api/agent-scripts/" + a.body().str("name") + "/create", JsonValue.obj());
        eq(made.status(), 200, made);
        Path kept = data.resolve("work/reels/" + made.body().str("folder") + "/publish");
        eq(Text.json(kept.resolve("instagram/" + ig + ".json")).get("caption"), "kept caption");
        eq(Text.json(kept.resolve("youtube/" + yt + ".json")).get("title"), "Kept title");
        // the dashboards stay in reach: the top bar's Dashboards tab on every page, and that page's Instagram and YouTube cards
        // (the left menu listed them until the 2026-12-17 top bar)
        for (String path : List.of("/dash-instagram", "/dash-youtube", "/help-instagram")) {
            String html = Variants.pageText(port, path);
            if (html != null)
                check(html.contains(NO_PUBLISH) && html.contains("Publishing sends your finished videos")
                        && html.contains("data-nav=\"dashboards\""), path);
        }
        String dashboards = Variants.pageText(port, "/dashboards");
        if (dashboards != null)
            check(dashboards.contains("data-nav=\"dash-instagram\"") && dashboards.contains("data-nav=\"dash-youtube\""), "/dashboards");
        unchanged(data, "");
    }

    Variants.Look only(String here, String there, String hereId, String thereId, String hereRid, String thereRid) {
        return (port, data, s) -> {
            Set<String> on = s.get("addons").filter(a -> !a.truthy("problem")).stream().map(a -> a.str("id")).collect(Collectors.toSet());
            eq(on.stream().filter(x -> !x.startsWith("autopilot-")).collect(Collectors.toSet()).equals(Set.of("agent-autopilot", "publishing", "publishing-" + here)), true, on);
            eq(s.has("youtube_client"), here.equals("youtube"));
            check(s.get("accounts").get(here).byId(hereId).has("connected"), s.get("accounts"));
            check(!s.get("accounts").get(there).byId(thereId).has("connected"), s.get("accounts"));
            cameDue(port, thereRid, there, thereId, NO_PUBLISH);
            cameDue(port, hereRid, here, hereId, "wasn't running");
            gone(port, routes(there, thereId, rid));
            Variants.Answer a = Variants.call(port, "POST", "/api/accounts/" + here + "/" + hereId + "/test", JsonValue.obj());
            eq(a.status(), 200, a);
            a = Variants.call(port, "POST", "/api/connections/check", JsonValue.obj());
            check(a.status() == 200 && a.body().get("result").has(hereId) && !a.body().get("result").has(thereId), a);
            a = Variants.call(port, "POST", "/api/reels/" + hereRid + "/publish/" + here + "/" + hereId, JsonValue.obj("reset", true));
            check(a.status() == 200 && a.body().get("publish").get(here).get(hereId).truthy("details"), a);
            if (here.equals("instagram")) {
                a = Variants.call(port, "GET", "/api/docs/instagram", null);
                check(a.status() == 200 && a.body().str("text").contains("instagram_business_account"), a.status());
            }
            historyAndMarking(port, data, s);
            String shown = Variants.pageText(port, "/dash-" + here), hidden = Variants.pageText(port, "/dash-" + there);
            if (shown != null) {
                String main = shown.split("<main id=\"main\"[^>]*>", -1)[1].split("</main>", -1)[0];   // the tag may carry more attributes (tabindex)
                check(!main.contains(NO_PUBLISH) && shown.contains("id=\"acct-add\""), here);
                check(hidden.contains(NO_PUBLISH) && !hidden.contains("id=\"acct-add\""), there);
            }
            unchanged(data, there);
        };
    }
}
