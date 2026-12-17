package pixelstudios.web.projects;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: member_delete. */
final class MemberDeleteTests {
    private MemberDeleteTests() {}

    private static final String MV = "m-head-bob";

    private static JsonValue act(String when) { return JsonValue.obj("move", MV, "when", when); }

    /**
     * 2026-12-08 (owner: delete a character or thing in Staging → Layers, and nothing left pointing at it): the page
     * renumbers and sends the cast without it; on Save the studio makes anything still naming a character or thing the
     * cast doesn't have (or an action it doesn't have) start when the scene starts (its seconds kept), for a template's
     * actions, sounds and camera and a scene's own ones and voice pieces; a scene's layers, looks and variants of one
     * that's gone are dropped. Moments naming ones that are there stay as they were.
     */
    static void memberDelete(TestContext ctx) {
        JsonValue cast = JsonValue.obj("characters", JsonValue.arr(
                        JsonValue.obj("actions", JsonValue.arr(act("in:characters.1").with("offset", 0.4), act("exit:things.4"))),
                        JsonValue.obj("actions", JsonValue.arr(act("action:characters.0.0"), act("actionend:characters.0.5").with("offset", 0.2)))),
                "things", JsonValue.obj("count", 2, "items", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(act("in:characters.2").with("offset", 1))))));
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST member delete (delete me)", "from", "story-card"));
        String tid = t.str("id");
        String rid = null, rpid = null, aid = null;
        try {
            JsonValue x = ok("/api/templates", JsonValue.obj("id", tid, "cast", cast));
            JsonValue c0 = x.get("cast").get("characters").get(0), c1 = x.get("cast").get("characters").get(1);
            eq(x.get("cast").get("characters").size(), 2);
            check(c0.get("actions").strs("when").equals(List.of("in:characters.1", "start")), c0);   // things.4: only 2 things
            eq(c0.get("actions").get(0).get("offset"), 0.4);
            check(c1.get("actions").strs("when").equals(List.of("action:characters.0.0", "start")) && c1.get("actions").get(1).dbl("offset") == 0.2, c1);   // its action 6 isn't there
            eq(x.get("cast").get("things").get("items").get(0).get("actions").get(0), act("start").with("offset", 1), x.get("cast").get("things"));   // only 2 characters
            // a scene of a video with that template: its own cast with one character, its sounds and voice pieces
            JsonValue rp = ok("/api/projects", JsonValue.obj("name", "TEST member delete p", "topic", "t", "site", "kling", "format", "vertical", "template", tid));
            rpid = rp.str("id");
            JsonValue r = ok("/api/reels", JsonValue.obj("project_id", rpid, "title", "TEST member delete v", "prompts", JsonValue.arr("a")));
            rid = r.str("id");
            String cid = r.get("clips").get(0).str("id");
            String base = "/api/reels/" + rid + "/clips/" + cid;
            Path tone = ctx.tmp().resolve("md-tone.mp3");
            Media.ffmpeg("-f", "lavfi", "-i", "sine=f=500:duration=0.6", tone);
            Http.Res au = Http.raw("POST", "/api/audio/upload?kind=voice&name=TEST%20member%20delete%20sound", Text.bytes(tone), Map.of("X-Filename", "md.mp3"));
            eq(au.status(), 200, au);
            aid = au.json().str("id");
            JsonValue body = JsonValue.obj("cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("actions", JsonValue.arr(act("in:characters.1")))), "things", JsonValue.obj("count", 1)),
                    "images", JsonValue.obj("layers", JsonValue.obj("characters.0", JsonValue.obj("x", 20), "characters.1", JsonValue.obj("x", 70), "things.0", JsonValue.obj("x", 40), "things.1", JsonValue.obj("x", 60))),
                    "template_settings", JsonValue.obj());
            body.put("sfx", JsonValue.arr(JsonValue.obj("audio", aid, "when", "in:characters.0"), JsonValue.obj("audio", aid, "when", "enter:things.1", "offset", 0.5)));
            ok(base, body);
            JsonValue c = reel(rid).get("clips").byId(cid);
            check(c.get("cast").get("characters").get(0).get("actions").get(0).str("when").equals("start"), c.get("cast"));
            check(c.get("images").get("layers").is(JsonValue.obj("characters.0", JsonValue.obj("x", 20), "things.0", JsonValue.obj("x", 40))), c.get("images"));
            check(c.get("sfx").strs("when").equals(List.of("in:characters.0", "start")) && c.get("sfx").get(1).dbl("offset") == 0.5, c.get("sfx"));
            // a scene with its template's cast (no own cast): a voice piece naming a third character starts at the start
            ok(base, JsonValue.obj("cast", null));
            JsonValue vm = JsonValue.arr(JsonValue.obj("audio", aid, "start", "in:characters.2", "offset", 0.3, "duration", 1.0), JsonValue.obj("audio", aid, "start", "in:characters.1", "duration", 1.0));
            ok(base, JsonValue.obj("voice_more", vm));
            JsonValue got = reel(rid).get("clips").byId(cid).get("voice_more");
            check(got.strs("start").equals(List.of("start", "in:characters.1")) && got.get(0).dbl("offset") == 0.3, got);
        } finally {
            if (rid != null) Http.call("DELETE", "/api/reels/" + rid);
            if (rpid != null) Http.call("DELETE", "/api/projects/" + rpid);
            Http.call("DELETE", "/api/templates/" + tid);
            if (aid != null) Http.call("DELETE", "/api/audio/" + aid);
        }
    }
}
