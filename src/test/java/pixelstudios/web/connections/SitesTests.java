package pixelstudios.web.connections;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.nio.file.Files;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: sites. */
final class SitesTests {
    private SitesTests() {}

    static void sites(TestContext ctx) {
        JsonValue s = ok("/api/sites", JsonValue.obj("name", "My Gen", "url", "https://studio.mygen.example/create", "plan", "paid",
                "note", "$10", "domains", "cdn.mygencdn.net, https://x.othercdn.io/v"));
        check(s.str("id").equals("my-gen") && s.get("custom").isTrue() && s.str("plan").equals("paid") && s.get("domains").is(List.of("mygencdn.net", "othercdn.io")), s);
        JsonValue site = state().get("sites").byId("my-gen");
        eq(site.get("match_domains"), List.of("mygen.example", "mygencdn.net", "othercdn.io"));
        check(Files.exists(ctx.data.resolve("connections/sites/my-gen.json")));
        for (JsonValue bad : List.of(JsonValue.obj("name", "Kling", "url", "https://x.example"), JsonValue.obj("name", "Bad", "url", "javascript:alert(1)"),
                JsonValue.obj("name", "Cheap", "url", "https://c.example", "plan", "cheap"), JsonValue.obj("name", "My Gen", "url", "https://y.example")))
            eq(Http.call("POST", "/api/sites", bad).status(), 400, bad);
        // open APIs: a type of their own, with a Test (here an address nothing answers, so no outside network is used)
        JsonValue api = ok("/api/sites", JsonValue.obj("name", "My API", "url", "https://api.example.org/docs", "kind", "images", "type", "api", "test", "http://127.0.0.1:9/nothing"));
        check(api.str("type").equals("api") && api.str("kind").equals("images") && api.str("test").equals("http://127.0.0.1:9/nothing"), api);
        eq(Http.call("POST", "/api/sites", JsonValue.obj("name", "Bad test", "url", "https://a.example", "type", "api", "test", "ftp://x")).status(), 400);
        eq(Http.call("POST", "/api/sites/my-gen/test").status(), 400);        // a website has no Test
        eq(Http.call("POST", "/api/sites/nope/test").status(), 404);
        JsonValue t = ok("/api/sites/my-api/test");
        check(t.get("ok").isFalse() && t.get("error").truthy() && t.str("address").equals("http://127.0.0.1:9/nothing") && t.dbl("ms") >= 0, t);
        check(state().get("sites").byId("my-api").get("last_test").get("ok").isFalse());
        check(state().get("sites").byId("openverse-images").str("type").equals("api") && state().get("sites").byId("lottiefiles").str("test_body").startsWith("{"));
        testsupport.helpers.Api.delete("/api/sites/my-api");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Mine", "site", "my-gen"));
        Http.Res d = Http.call("DELETE", "/api/sites/my-gen");
        check(d.status() == 400 && d.error().contains("project"), d);
        eq(Http.call("DELETE", "/api/sites/kling").status(), 400);
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
        testsupport.helpers.Api.delete("/api/sites/my-gen");
        check(!state().get("sites").any(x -> x.str("id").equals("my-gen")));
    }
}
