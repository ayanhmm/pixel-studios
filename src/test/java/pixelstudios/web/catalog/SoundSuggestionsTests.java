package pixelstudios.web.catalog;

import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;

import java.nio.file.Path;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: sound_suggestions. */
final class SoundSuggestionsTests {
    private SoundSuggestionsTests() {}

    /**
     * 2026-12-11 (owner): sound effects matched to the script. A sound effect has trigger words (built in from its name,
     * or its own); POST /api/audio/suggest offers the effects a scene's spoken words name, at the word, and changes nothing.
     */
    static void soundSuggestions(TestContext ctx) {
        Path tone = Steps.sine(ctx.tmp().resolve("conch.mp3"), "sine=f=220:duration=0.4");
        JsonValue conch = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20Conch%2C%20deep%20(synth)", tone, "conch.mp3");
        String cid = conch.str("id");
        check(conch.get("built_in_triggers").strs().containsAll(java.util.List.of("conch", "शंख", "shankh")) && !conch.has("triggers"), conch);
        JsonValue music = Steps.upload("/api/audio/upload?kind=music&name=TEST%20Conch%20song", tone, "song.mp3");
        check(!music.has("built_in_triggers"), "music has no trigger words", music);

        // the words said, timed: the conch is offered at "शंख" (word 2), with its time and a level for a word
        JsonValue words = JsonValue.arr(JsonValue.obj("word", "अर्जुन", "start", 0.3), JsonValue.obj("word", "ने", "start", 0.8), JsonValue.obj("word", "शंख", "start", 1.1), JsonValue.obj("word", "बजाया", "start", 1.5));
        JsonValue s = ok("/api/audio/suggest", JsonValue.obj("words", words)).get("suggestions");
        JsonValue mine = s.find(x -> x.str("audio").equals(cid));
        check(mine.num("n") == 2 && mine.str("when").equals("word:2") && mine.get("at").is(1.1) && mine.num("volume") == 15 && mine.str("word").equals("शंख"), s);
        check(!s.any(x -> x.str("audio").equals(music.str("id"))), "music isn't offered", s);
        // already pinned at that word: not offered again; untimed words: no time
        check(!ok("/api/audio/suggest", JsonValue.obj("words", words, "sfx", JsonValue.arr(JsonValue.obj("audio", cid, "when", "word:2")))).get("suggestions").any(x -> x.str("audio").equals(cid)), "pinned");
        check(!ok("/api/audio/suggest", JsonValue.obj("words", JsonValue.arr("the", "conch"))).get("suggestions").find(x -> x.str("audio").equals(cid)).has("at"), "no time");
        // a word the timing model gave no start keeps its place (null start): the conch is still word 2, with its time
        JsonValue gap = JsonValue.arr(JsonValue.obj("word", "अर्जुन", "start", null), JsonValue.obj("word", "ने", "start", 0.8), JsonValue.obj("word", "शंख", "start", 1.1));
        JsonValue g = ok("/api/audio/suggest", JsonValue.obj("words", gap)).get("suggestions").find(x -> x.str("audio").equals(cid));
        check(g.num("n") == 2 && g.get("at").is(1.1), g);
        for (Object bad : java.util.List.of(JsonValue.obj("words", "conch"), JsonValue.obj("words", JsonValue.arr(5)), JsonValue.obj("words", JsonValue.arr(JsonValue.obj("word", "x", "start", -2))), JsonValue.obj()))
            eq(Calls.post("/api/audio/suggest", bad), 400, bad);

        // its own trigger words win; too many or too long are refused; none: the built-in ones again
        eq(Calls.post("/api/audio/" + cid, JsonValue.obj("triggers", JsonValue.arr("x".repeat(41)))), 400);
        JsonValue own = ok("/api/audio/" + cid, JsonValue.obj("triggers", "victory\nजीत, victory"));
        check(own.get("triggers").is(JsonValue.arr("victory", "जीत")) && !own.has("built_in_triggers"), own);
        JsonValue s2 = ok("/api/audio/suggest", JsonValue.obj("words", JsonValue.arr("the", "jeet", "was", "a", "victory", "शंख"))).get("suggestions");
        check(s2.any(x -> x.str("audio").equals(cid) && x.num("n") == 4) && !s2.any(x -> x.str("audio").equals(cid) && x.num("n") == 5), s2);
        JsonValue back = ok("/api/audio/" + cid, JsonValue.obj("triggers", JsonValue.arr()));
        check(!back.has("triggers") && back.get("built_in_triggers").strs().contains("conch"), back);
        // hidden: not offered
        ok("/api/audio/" + cid, JsonValue.obj("hidden", true));
        check(!ok("/api/audio/suggest", JsonValue.obj("words", words)).get("suggestions").any(x -> x.str("audio").equals(cid)), "hidden");
    }
}
