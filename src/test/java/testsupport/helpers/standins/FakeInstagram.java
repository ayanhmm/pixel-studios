package testsupport.helpers.standins;

import testsupport.helpers.Env;
import testsupport.helpers.J;


/** A stand-in Instagram that behaves the way Meta's docs describe. */
public final class FakeInstagram extends StandIn {
    private static J expired() {
        return J.obj("error", J.obj("message", "Error validating access token: Session has expired.", "type", "OAuthException", "code", 190, "error_subcode", 463));
    }

    private static J problem(String message, int code) { return J.obj("error", J.obj("message", message, "code", code)); }

    @Override public void handle(Req r) throws Exception {
        if (r.method().equals("GET")) get(r);
        else post(r);
    }

    private void get(Req r) {
        String path = r.path(), f = r.query().getOrDefault("fields", "");
        Mock.note("ig GET", path, f);
        if (Mock.flag("ig_expired")) { r.send(expired(), 400); return; }
        if (!"IGTOKEN".equals(r.query().get("access_token"))) { r.send(problem("Invalid OAuth access token", 190), 400); return; }
        if (Mock.flag("ig_gone") && f.contains("like_count")) {   // the post was deleted on Instagram
            r.send(problem("Unsupported get request. Object with ID '" + path.substring(path.lastIndexOf('/') + 1) + "' does not exist", 100), 400);
        } else if (path.endsWith("/insights")) {
            r.send(J.obj("data", J.arr(J.obj("name", "views", "values", J.arr(J.obj("value", 1234))), J.obj("name", "reach", "values", J.arr(J.obj("value", 900))))));
        } else if (f.contains("status_code")) {
            r.send(J.obj("status_code", "FINISHED"));
        } else if (f.contains("like_count")) {
            r.send(J.obj("like_count", 88, "comments_count", 5));
        } else if (f.contains("permalink")) {
            r.send(J.obj("permalink", "https://www.instagram.com/reel/FAKE/"));
        } else if (path.endsWith("/990001")) {   // a Facebook Page: answers, but has no username
            r.send(J.obj("id", "990001"));
        } else if (path.endsWith("/990003")) {   // an answer that repeats the address it was asked (with its token)
            r.send(problem("Bad request " + r.full(), 100), 400);
        } else if (path.endsWith("/990002")) {   // a Facebook user
            r.send(problem("(#12) username field is deprecated for versions v2.0 and higher", 12), 400);
        } else if (f.contains("username")) {
            r.send(J.obj("username", "test_account"));
        } else {
            r.error("unknown", 400);
        }
    }

    private void post(Req r) throws InterruptedException {
        byte[] b = r.body();
        String p = r.path();
        if (Mock.flag("ig_expired")) { r.send(expired(), 400); return; }
        if (p.endsWith("/media")) {
            if (Mock.flag("ig_slow")) Thread.sleep(4000);
            var form = r.form();
            Mock.note("ig media", form.get("media_type"), form.get("upload_type"), form.get("caption"));
            r.send(J.obj("id", "C1", "uri", "http://127.0.0.1:" + Env.IG_PORT + "/up/v26.0/C1"));
        } else if (p.startsWith("/up/")) {
            String size = r.header("file_size");
            boolean ok = "OAuth IGTOKEN".equals(r.header("Authorization")) && "0".equals(r.header("offset"))
                    && Long.parseLong(size == null ? "0" : size) == b.length && b.length > 1000;
            Mock.note("ig upload", b.length, ok);
            r.send(ok ? J.obj("success", true) : J.obj("error", J.obj("message", "bad upload")), ok ? 200 : 400);
        } else if (p.endsWith("/media_publish")) {
            if (Mock.flag("ig_publish_drop")) { r.drop(); return; }   // the connection closes with no answer
            Mock.note("ig publish", r.form().get("creation_id"));
            r.send(J.obj("id", "MEDIA42"));
        } else {
            r.send(J.obj("error", J.obj("message", "unknown")), 400);
        }
    }
}
