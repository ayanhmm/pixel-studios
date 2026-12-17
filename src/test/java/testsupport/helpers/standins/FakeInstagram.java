package testsupport.helpers.standins;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;


/** A stand-in Instagram that behaves the way Meta's docs describe. */
public final class FakeInstagram extends StandIn {
    private static JsonValue expired() {
        return JsonValue.obj("error", JsonValue.obj("message", "Error validating access token: Session has expired.", "type", "OAuthException", "code", 190, "error_subcode", 463));
    }

    private static JsonValue problem(String message, int code) { return JsonValue.obj("error", JsonValue.obj("message", message, "code", code)); }

    @Override public void handle(Request r) throws Exception {
        if (r.method().equals("GET")) get(r);
        else post(r);
    }

    private void get(Request r) {
        String path = r.path(), f = r.query().getOrDefault("fields", "");
        Mock.note("ig GET", path, f);
        if (Mock.flag("ig_expired")) { r.send(expired(), 400); return; }
        if (!"IGTOKEN".equals(r.query().get("access_token"))) { r.send(problem("Invalid OAuth access token", 190), 400); return; }
        if (Mock.flag("ig_gone") && f.contains("like_count")) {   // the post was deleted on Instagram
            r.send(problem("Unsupported get request. Object with ID '" + path.substring(path.lastIndexOf('/') + 1) + "' does not exist", 100), 400);
        } else if (path.endsWith("/insights")) {
            r.send(JsonValue.obj("data", JsonValue.arr(JsonValue.obj("name", "views", "values", JsonValue.arr(JsonValue.obj("value", 1234))), JsonValue.obj("name", "reach", "values", JsonValue.arr(JsonValue.obj("value", 900))))));
        } else if (f.contains("status_code")) {
            r.send(JsonValue.obj("status_code", "FINISHED"));
        } else if (f.contains("like_count")) {
            r.send(JsonValue.obj("like_count", 88, "comments_count", 5));
        } else if (f.contains("permalink")) {
            r.send(JsonValue.obj("permalink", "https://www.instagram.com/reel/FAKE/"));
        } else if (path.endsWith("/990001")) {   // a Facebook Page: answers, but has no username
            r.send(JsonValue.obj("id", "990001"));
        } else if (path.endsWith("/990003")) {   // an answer that repeats the address it was asked (with its token)
            r.send(problem("Bad request " + r.full(), 100), 400);
        } else if (path.endsWith("/990002")) {   // a Facebook user
            r.send(problem("(#12) username field is deprecated for versions v2.0 and higher", 12), 400);
        } else if (f.contains("username")) {
            r.send(JsonValue.obj("username", "test_account"));
        } else {
            r.error("unknown", 400);
        }
    }

    private void post(Request r) throws InterruptedException {
        byte[] b = r.body();
        String p = r.path();
        if (Mock.flag("ig_expired")) { r.send(expired(), 400); return; }
        if (p.endsWith("/media")) {
            if (Mock.flag("ig_slow")) Thread.sleep(4000);
            var form = r.form();
            Mock.note("ig media", form.get("media_type"), form.get("upload_type"), form.get("caption"));
            r.send(JsonValue.obj("id", "C1", "uri", "http://127.0.0.1:" + TestEnvironment.IG_PORT + "/up/v26.0/C1"));
        } else if (p.startsWith("/up/")) {
            String size = r.header("file_size");
            boolean ok = "OAuth IGTOKEN".equals(r.header("Authorization")) && "0".equals(r.header("offset"))
                    && Long.parseLong(size == null ? "0" : size) == b.length && b.length > 1000;
            Mock.note("ig upload", b.length, ok);
            r.send(ok ? JsonValue.obj("success", true) : JsonValue.obj("error", JsonValue.obj("message", "bad upload")), ok ? 200 : 400);
        } else if (p.endsWith("/media_publish")) {
            if (Mock.flag("ig_publish_drop")) { r.drop(); return; }   // the connection closes with no answer
            Mock.note("ig publish", r.form().get("creation_id"));
            r.send(JsonValue.obj("id", "MEDIA42"));
        } else {
            r.send(JsonValue.obj("error", JsonValue.obj("message", "unknown")), 400);
        }
    }
}
