package testsupport.helpers.standins;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A stand-in for Openverse's audio API: two results (one CC BY, one CC BY-NC) and their files; and one picture. */
public final class FakeOpenverse extends StandIn {
    public static volatile byte[] SOUND = new byte[0];
    public static volatile byte[] AIFF = new byte[0];
    public static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());

    /** The one picture: its id, license and title. */
    public static final String IMG_ID = "dddddddd-1111-2222-3333-444444444444", IMG_LICENSE = "by", IMG_TITLE = "Blue Planet";
    /** The lost-answer test's own picture: no earlier group puts it in use. */
    public static final String RV47 = "eeeeeeee-1111-2222-3333-444444444444";

    private static final String FLUTE = "aaaaaaaa-1111-2222-3333-444444444444", DRUMS = "bbbbbbbb-1111-2222-3333-444444444444",
            BELL = "cccccccc-1111-2222-3333-444444444444";

    private static String site() { return "http://127.0.0.1:" + TestEnvironment.OV_PORT; }

    public static JsonValue record(String id, String license, String title) {
        boolean cc0 = license.equals("cc0");
        return JsonValue.obj("id", id, "title", title, "creator", "Test Artist", "creator_url", "http://example.invalid/artist", "license", license, "license_version", "4.0",
                "license_url", "https://creativecommons.org/licenses/" + license + "/4.0/", "foreign_landing_url", "http://example.invalid/track",
                "url", site() + "/files/" + id + "." + (cc0 ? "aif" : "mp3"), "filetype", cc0 ? "aiff" : "mp32", "duration", 2000, "category", "music", "source", "jamendo",
                "attribution", "\"" + title + "\" by Test Artist is licensed under CC " + license.toUpperCase() + " 4.0.");
    }

    public static JsonValue image() { return image(""); }
    public static JsonValue image(String own) {
        String id = own.isEmpty() ? IMG_ID : own, title = own.isEmpty() ? IMG_TITLE : "RV47 planet";
        return JsonValue.obj("id", id, "title", title, "creator", "Pic Maker", "license", IMG_LICENSE, "license_version", "4.0", "license_url", "https://creativecommons.org/licenses/by/4.0/",
                "foreign_landing_url", "http://example.invalid/pic", "url", site() + "/files/" + id + ".png", "thumbnail", site() + "/files/" + id + ".png",
                "width", Mock.flag("bad_numbers") ? "<b>wide</b>" : (Object) 1080, "height", 1920, "filetype", "png", "category", "illustration", "source", "flickr",
                "attribution", "\"" + title + "\" by Pic Maker is licensed under CC BY 4.0.",
                "tags", JsonValue.arr(JsonValue.obj("name", "planet"), JsonValue.obj("name", "blue", "accuracy", 0.912)));
    }

    private static JsonValue results(List<JsonValue> r) { return JsonValue.obj("result_count", r.size(), "page_count", 1, "results", r); }

    @Override public void handle(Request r) {
        String p = r.full();
        SEEN.add(p);
        if (p.startsWith("/v1/images/?")) {
            if (p.contains("q=jslink")) {
                JsonValue bad = image().with("foreign_landing_url", "javascript:alert(1)", "license_url", " JavaScript:alert(2)", "creator_url", "data:text/html,x");
                r.send(results(List.of(bad)));
            } else {
                r.send(results(List.of(image())));
            }
            return;
        }
        if (p.equals("/v1/images/" + IMG_ID + "/")) { r.send(image()); return; }
        if (p.equals("/v1/images/" + RV47 + "/")) { r.send(image(RV47)); return; }
        if (p.endsWith("/related/")) {
            r.send(JsonValue.obj("results", JsonValue.arr(p.contains("/images/") ? image() : record(FLUTE, "by", "Calm Flute"))));
            return;
        }
        List<String> pics = List.of("/files/" + IMG_ID + ".png", "/files/" + RV47 + ".png");
        if (pics.contains(p) && !Mock.ovRedirect.isEmpty()) { r.redirect(Mock.ovRedirect); return; }
        if (pics.contains(p) || pics.stream().anyMatch(x -> p.equals(x + "?hop"))) { r.bytes(FakeCommons.PNG, null); return; }
        if (p.startsWith("/v1/audio/?")) {
            List<JsonValue> res = new ArrayList<>(List.of(record(FLUTE, "by", "Calm Flute")));
            if (!p.contains("license=")) res.add(record(DRUMS, "by-nc", "Night Drums"));
            r.send(results(res));
            return;
        }
        String[][] sounds = {{FLUTE, "by", "Calm Flute"}, {DRUMS, "by-nc", "Night Drums"}, {BELL, "cc0", "Old Bell"}};
        for (String[] s : sounds) {
            if (p.equals("/v1/audio/" + s[0] + "/")) { r.send(record(s[0], s[1], s[2])); return; }
            if (p.equals("/files/" + s[0] + ".aif")) { r.bytes(AIFF, null); return; }
            if (p.equals("/files/" + s[0] + ".mp3")) { r.bytes(SOUND, "audio/mpeg"); return; }
        }
        r.send(JsonValue.obj("detail", "not found"), 404);
    }
}
