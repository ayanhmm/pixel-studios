package testsupport.helpers.standins;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** A stand-in Google sign-in and YouTube, as Google's docs describe them. */
public final class FakeGoogle extends StandIn {
    @Override public void handle(Request r) throws Exception {
        switch (r.method()) {
            case "POST" -> post(r);
            case "PUT" -> put(r);
            default -> get(r);
        }
    }

    private void post(Request r) throws Exception {
        String p = r.path();
        if (p.equals("/token")) {
            Map<String, String> f = r.form();
            String grant = f.get("grant_type");
            Mock.note("token", grant, f.getOrDefault("redirect_uri", ""));
            if ("authorization_code".equals(grant)) {
                String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                        MessageDigest.getInstance("SHA-256").digest(f.getOrDefault("code_verifier", "").getBytes(StandardCharsets.UTF_8)));
                // two Google accounts: two channels
                Map<String, String[]> codes = Map.of("GOODCODE", new String[] {"AT1", "RT1"}, "GOODCODE2", new String[] {"AT3", "RT2"});
                String[] t = codes.get(f.getOrDefault("code", ""));
                if (t == null || !challenge.equals(Mock.tokens.get("challenge")) || !"SECRET".equals(f.get("client_secret"))) {
                    r.send(JsonValue.obj("error", "invalid_grant"), 400);
                    return;
                }
                r.send(JsonValue.obj("access_token", t[0], "refresh_token", t[1], "expires_in", 3599));
                return;
            }
            if ("refresh_token".equals(grant)) {
                String fresh = Map.of("RT1", "AT2", "RT2", "AT4").get(f.getOrDefault("refresh_token", ""));
                if (fresh == null || Mock.flag("yt_revoked")) r.send(JsonValue.obj("error", "invalid_grant"), 400);
                else r.send(JsonValue.obj("access_token", fresh, "expires_in", 3599));
                return;
            }
        }
        if (p.equals("/revoke")) {
            Mock.note("revoke", r.form().get("token"));
            r.send(JsonValue.obj());
        } else if (p.equals("/thumb")) {   // thumbnails.set
            Mock.note("yt thumb", r.query().getOrDefault("videoId", ""), r.header("Content-Type"), r.body().length);
            r.send(JsonValue.obj("items", JsonValue.arr(JsonValue.obj("default", JsonValue.obj("url", "x")))));
        } else if (p.equals("/upload")) {
            if (!"resumable".equals(r.query().get("uploadType")) || !"video/mp4".equals(r.header("X-Upload-Content-Type")) || Mock.flag("yt_bad_start")) {
                r.error("bad start", 400);
                return;
            }
            Mock.yt.total = Long.parseLong(r.header("X-Upload-Content-Length"));
            Mock.yt.got = 0;
            Mock.yt.meta = r.json();
            Mock.yt.failedOnce = false;
            Mock.note("yt start", Mock.yt.total);
            r.send(null, 200, Map.of("Location", "http://127.0.0.1:" + TestEnvironment.G_PORT + "/session/1"));
        } else {
            r.error("unknown", 404);
        }
    }

    private synchronized void put(Request r) {
        byte[] b = r.body();
        String cr = r.header("Content-Range") == null ? "" : r.header("Content-Range");
        Mock.Yt y = Mock.yt;
        if (cr.startsWith("bytes */")) {
            Mock.note("yt status query", y.got);
            r.send(null, 308, y.got > 0 ? Map.of("Range", "bytes=0-" + (y.got - 1)) : Map.of());
            return;
        }
        String[] parts = cr.substring(6).split("-", 2);
        String a = parts[0], end = parts[1].split("/")[0];
        if (Long.parseLong(a) != y.got || Long.parseLong(end) - Long.parseLong(a) + 1 != b.length) {
            r.error("gap or bad range " + cr, 400);
            return;
        }
        if (y.got > 0 && y.failMid && !y.failedOnce) {   // fail once mid-upload: the client must resume
            y.failedOnce = true;
            Mock.note("yt 503", a);
            r.error("backend", 503);
            return;
        }
        y.got += b.length;
        Mock.note("yt chunk", a, end);
        if (y.got >= y.total) {
            y.uploads++;
            r.send(JsonValue.obj("id", "VID" + (122 + y.uploads), "status", JsonValue.obj("privacyStatus", y.meta.get("status").str("privacyStatus"))), 201);
            return;
        }
        r.send(null, 308, Map.of("Range", "bytes=0-" + (y.got - 1)));
    }

    private void get(Request r) {
        String auth = r.header("Authorization") == null ? "" : r.header("Authorization");
        if (!List.of("Bearer AT1", "Bearer AT2", "Bearer AT3", "Bearer AT4").contains(auth)) {
            r.error("bad token", 401);
            return;
        }
        if (r.path().equals("/yt/channels")) {
            boolean second = auth.equals("Bearer AT3") || auth.equals("Bearer AT4");
            r.send(JsonValue.obj("items", JsonValue.arr(JsonValue.obj("id", second ? "UC2" : "UC1", "snippet", JsonValue.obj("title", second ? "Second Channel" : "Test Channel")))));
        } else if (r.path().equals("/yt/videos")) {
            List<JsonValue> items = new ArrayList<>();
            for (String i : r.query().get("id").split(","))
                if (i.startsWith("VID")) items.add(JsonValue.obj("id", i, "statistics", JsonValue.obj("viewCount", "5000", "likeCount", "300", "commentCount", "12"),
                        "status", JsonValue.obj("privacyStatus", "public", "uploadStatus", "processed")));
            r.send(JsonValue.obj("items", items));
        } else {
            r.error("unknown", 404);
        }
    }
}
