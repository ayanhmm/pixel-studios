package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: sound_cues (2027-01-02: Catalog → Audio → Sound cues, the words that suggest a sound effect, as cards). */
final class SoundCuesTests {
    private SoundCuesTests() {}

    private static JsonValue cues() { return get("/api/sound-cues").get("cues"); }
    private static JsonValue offered(String cid, Object... words) {
        return ok("/api/audio/suggest", JsonValue.obj("words", JsonValue.arr(words))).get("suggestions").findOrNull(x -> x.str("audio").equals(cid));
    }
    private static boolean isOffered(String cid, Object... words) { return !offered(cid, words).isNull();
    }

    static void soundCues(TestContext ctx) {
        // the studio's 38, as sound-triggers.json had them, each with a name, a description and tags
        JsonValue all = cues(), conch = all.byId("conch");
        check(all.filter(c -> c.opt("builtin").isTrue()).size() == 38 && conch.str("name").equals("Conch") && conch.num("volume") == 15 && conch.get("hi").strs().contains("शंख") && !conch.get("tags").isEmpty(), conch);

        // a sound in the Library takes a cue's words and is listed under the cue it fits
        Path tone = Steps.sine(ctx.tmp().resolve("cue.mp3"), "sine=f=330:duration=0.3");
        String sid = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20Conch%20shell%20(synth)", tone, "cue.mp3").str("id");
        check(cues().byId("conch").get("fits").strs("id").contains(sid), cues().byId("conch"));
        // offered for English, Hindi in Devanagari, and Hinglish (Hindi in Roman letters)
        check(offered(sid, "he", "blew", "the", "conch").num("volume") == 15, "English");
        check(isOffered(sid, "अर्जुन", "ने", "शंख", "बजाया"), "Hindi");
        check(isOffered(sid, "arjun", "ne", "shankh", "bajaya"), "Hinglish");

        // the studio's can't be changed or removed; wrong ones are refused
        for (JsonValue bad : List.of(JsonValue.obj("id", "conch", "volume", 30), JsonValue.obj("name", "", "en", JsonValue.arr("x")), JsonValue.obj("name", "TEST x"),
                JsonValue.obj("name", "TEST x", "en", JsonValue.arr("x"), "volume", 0), JsonValue.obj("name", "TEST x", "en", JsonValue.arr("x"), "wings", 1),
                JsonValue.obj("name", "TEST x", "en", JsonValue.arr("x"), "replaces", "nope"), JsonValue.obj("name", "x".repeat(41), "en", JsonValue.arr("x")), JsonValue.obj("id", "nope", "name", "x")))
            eq(Calls.post("/api/sound-cues", bad), 400, bad);
        eq(Http.call("DELETE", "/api/sound-cues/conch").status(), 400);

        // a new one of the person's: its words bring its sounds at once, with no restart
        JsonValue mine = ok("/api/sound-cues", JsonValue.obj("name", "TEST Tabla", "en", JsonValue.arr("tabla"), "hi", JsonValue.arr("तबला", "tabla"), "match", JsonValue.arr("tabla"), "volume", 11, "tags", "drum, test"));
        check(!mine.opt("builtin").isTrue() && mine.get("tags").is(JsonValue.arr("drum", "test")), mine);
        String tid = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20Tabla%20(synth)", tone, "tabla.mp3").str("id");
        check(offered(tid, "a", "tabla", "played").num("volume") == 11 && isOffered(tid, "तबला"), "a cue of the person's");
        check(cues().get(0).str("id").equals(mine.str("id")), "the person's first");

        // a copy of the studio's takes its place, and only one copy each
        JsonValue copy = ok("/api/sound-cues", JsonValue.obj("replaces", "conch", "name", "My conch", "en", JsonValue.arr("conch"), "hi", JsonValue.arr("shankh"), "match", JsonValue.arr("conch"), "volume", 30));
        String cp = copy.str("id");
        JsonValue now = cues();
        check(!now.any(c -> c.str("id").equals("conch")) && now.byId(cp).str("replaces").equals("conch") && now.byId(cp).get("fits").strs("id").contains(sid), now);
        eq(offered(sid, "the", "conch").num("volume"), 30L);
        eq(Calls.post("/api/sound-cues", JsonValue.obj("replaces", "conch", "name", "Again", "en", JsonValue.arr("conch"))), 400);
        // changed
        ok("/api/sound-cues", JsonValue.obj("id", cp, "volume", 20));
        eq(offered(sid, "the", "conch").num("volume"), 20L);

        // deleted: to Recently deleted, and the studio's is used again; restored: the copy again
        JsonValue before = get("/api/bin").get("items");
        Api.delete("/api/sound-cues/" + cp);
        check(cues().byId("conch").opt("builtin").isTrue() && offered(sid, "the", "conch").num("volume") == 15, "the studio's again");
        JsonValue it = get("/api/bin").get("items").find(x -> !before.strs("id").contains(x.str("id")));
        check(it.str("kind").equals("sound-cue") && it.str("name").equals("My conch"), it);
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(it.str("id"))));
        check(cues().byId(cp).num("volume") == 20 && offered(sid, "the", "conch").num("volume") == 20, "restored");
        Api.delete("/api/sound-cues/" + cp);
        Api.delete("/api/sound-cues/" + mine.str("id"));
        check(!isOffered(tid, "tabla"), "gone with its cue");
    }
}
