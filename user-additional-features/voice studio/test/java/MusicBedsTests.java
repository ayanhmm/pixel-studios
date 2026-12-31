package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.Arrays;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: music_beds. */
final class MusicBedsTests {
    private MusicBedsTests() {}

    private record Made(JsonValue d, byte[] raw) {}

    private static Made made(JsonValue settings) {
        JsonValue d = ok("/api/voice-studio/music/render", JsonValue.obj("settings", settings));
        return new Made(d, AudioChecks.served(d.str("url")));
    }

    /**
     * 2026-12-09 (owner): music beds in the voice studio: quiet music made by code from a fixed seed (the same settings,
     * the same track), moods and instruments, checked settings, saved in Catalog → Audios as kind "music" with the
     * settings kept to make it again; the page and the docs say so.
     */
    static void musicBeds(TestContext ctx) {
        JsonValue cat = Api.get("/api/voice-studio/music/moods");
        eq(cat.get("moods").strs("id"), List.of("calm", "tense", "epic", "playful", "devotional", "hip-hop", "dark-trap"), cat.get("moods"));
        // (2026-12-30) the beat: its rows and ready patterns; the two moods with a beat start with one
        eq(cat.get("rows").strs(), List.of("kick", "snare", "clap", "hat", "open_hat", "bass808", "dhol", "shaker"), cat.get("rows"));
        eq(cat.get("patterns").strs("id"), List.of("boom-bap", "trap", "dholak", "four-on-the-floor", "slow-and-sparse"), cat.get("patterns"));
        check(cat.get("moods").byId("hip-hop").get("beat").num("bars") == 1 && cat.get("moods").byId("calm").get("beat").isNull(), cat.get("moods"));
        check(cat.get("instruments").is(List.of("tanpura", "pad", "flute", "tabla", "bass", "piano")) && cat.get("limits").get("length").is(List.of(5, 120)), cat);
        Made one = made(JsonValue.obj("mood", "calm", "length", 6, "seed", 5));
        byte[] a = one.raw();
        byte[] b = made(JsonValue.obj("mood", "calm", "length", 6, "seed", 5)).raw();
        check(Arrays.equals(a, b), "the same settings give the same track");
        byte[] c = made(JsonValue.obj("mood", "calm", "length", 6, "seed", 6)).raw();
        check(!Arrays.equals(a, c), "another seed, other notes");
        AudioChecks.Wav w = AudioChecks.wav(a);
        check(w.rate() == 48000 && w.channels() == 1 && w.width() == 2 && w.frames() == 6 * 48000, w.rate(), w.channels(), w.width(), w.frames());
        check(0.6 < w.peak() && w.peak() < 0.72, "its peak is about -3 dB");
        eq(one.d().get("settings"), JsonValue.obj("mood", "calm", "key", "C", "tempo", 60, "length", 6, "instruments", JsonValue.arr("tanpura", "pad"), "seed", 5), one.d().get("settings"));
        // every mood and instrument makes a track; an instrument added changes it
        for (String m : List.of("tense", "epic", "playful", "devotional")) {
            JsonValue d = made(JsonValue.obj("mood", m, "length", 5, "seed", 1)).d();
            check(d.get("settings").str("mood").equals(m) && Math.abs(d.dbl("duration") - 5) < 0.01);
        }
        byte[] withFlute = made(JsonValue.obj("mood", "calm", "length", 10, "seed", 5, "instruments", JsonValue.arr("tanpura", "pad", "flute"))).raw();
        byte[] without = made(JsonValue.obj("mood", "calm", "length", 10, "seed", 5)).raw();
        check(!Arrays.equals(withFlute, without));
        // a seed left out is drawn and given back
        check(ok("/api/voice-studio/music/render", JsonValue.obj("settings", JsonValue.obj("length", 5))).get("settings").get("seed").value() instanceof Long);
        Object[][] wrong = {{JsonValue.obj("mood", "jazz"), "mood is"}, {JsonValue.obj("key", "H"), "key is"}, {JsonValue.obj("tempo", 10), "tempo is"}, {JsonValue.obj("length", 4), "length is"}, {JsonValue.obj("length", 500), "length is"},
                {JsonValue.obj("instruments", JsonValue.arr()), "instruments is"}, {JsonValue.obj("instruments", JsonValue.arr("kazoo")), "instrument is"}, {JsonValue.obj("seed", -1), "seed is"}, {JsonValue.obj("seed", 1.5), "seed is"}, {JsonValue.obj("colour", 1), "not"}};
        for (Object[] bad : wrong) {
            Http.Res e = Support.post("/api/voice-studio/music/render", JsonValue.obj("settings", bad[0]));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        // saved in Catalog → Audios, its settings kept
        JsonValue saved = ok("/api/voice-studio/music/save", JsonValue.obj("settings", JsonValue.obj("mood", "devotional", "length", 8, "seed", 11), "name", "TEST bed", "tags", JsonValue.arr("temple"))).get("audio");
        try {
            check(saved.str("kind").equals("music") && saved.get("music").str("mood").equals("devotional") && saved.get("music").num("seed") == 11 && Math.abs(saved.dbl("duration") - 8) < 0.1, saved);
            JsonValue tags = saved.get("tags");
            check(tags.get(0).str().equals("music bed") && tags.get(1).str().equals("devotional") && tags.contains("temple"), tags);
            check(state().get("audio").byId(saved.str("id")).get("music").str("key").equals("F"));
            // (2026-12-30) its rhythm is on its record: the tempo, the first beat at the start, 4 beats in a bar
            JsonValue rhythm = saved.get("rhythm");
            check(rhythm.dbl("tempo") == 66 && rhythm.dbl("first") == 0 && rhythm.num("bar") == 4, saved);
            for (JsonValue body : List.of(JsonValue.obj("settings", JsonValue.obj(), "name", ""), JsonValue.obj("settings", JsonValue.obj("mood", "x"), "name", "TEST bad"), JsonValue.obj("settings", JsonValue.obj(), "name", "x".repeat(81)),
                    JsonValue.obj("settings", JsonValue.obj(), "name", "TEST bad", "tags", JsonValue.arr("x".repeat(80)))))
                check(Support.status("POST", "/api/voice-studio/music/save", body) == 400, body);
        } finally {
            Api.delete("/api/audio/" + saved.str("id"));
        }
        // the page and the docs
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("async function musicBed(", "voice-studio/music/render", "voice-studio/music/save", "mb-hear", "vsp-music", "music: musicBed",
                "function mbBeatWire(", "function mbVolumesWire(", "function mbTuneGrid(", "or a beat to rap over", "it doesn't sing"))
            check(vs.contains(part), part);
        String app = Api.pageSource();
        check(app.contains("[\"go-sound\", \"Workshop ↗\"]") && app.contains("au-bed"));
        check(Text.read(TestEnvironment.ROOT.resolve("user-additional-features/voice studio/server/web/VoiceStudioRoutes.java")).contains("MusicBedRoutes"));
    }
}
