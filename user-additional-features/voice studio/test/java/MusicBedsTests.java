package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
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

    private record Made(J d, byte[] raw) {}

    private static Made made(J settings) {
        J d = ok("/api/voice-studio/music/render", J.obj("settings", settings));
        return new Made(d, AudioChecks.served(d.str("url")));
    }

    /**
     * 2026-12-09 (owner): music beds in the voice studio: quiet music made by code from a fixed seed (the same settings,
     * the same track), moods and instruments, checked settings, saved in Catalog → Audios as kind "music" with the
     * settings kept to make it again; the page and the docs say so.
     */
    static void musicBeds(Ctx ctx) {
        J cat = Api.get("/api/voice-studio/music/moods");
        eq(cat.get("moods").strs("id"), List.of("calm", "tense", "epic", "playful", "devotional"), cat.get("moods"));
        check(cat.get("instruments").is(List.of("tanpura", "pad", "flute", "tabla", "bass", "piano")) && cat.get("limits").get("length").is(List.of(5, 120)), cat);
        Made one = made(J.obj("mood", "calm", "length", 6, "seed", 5));
        byte[] a = one.raw();
        byte[] b = made(J.obj("mood", "calm", "length", 6, "seed", 5)).raw();
        check(Arrays.equals(a, b), "the same settings give the same track");
        byte[] c = made(J.obj("mood", "calm", "length", 6, "seed", 6)).raw();
        check(!Arrays.equals(a, c), "another seed, other notes");
        AudioChecks.Wav w = AudioChecks.wav(a);
        check(w.rate() == 48000 && w.channels() == 1 && w.width() == 2 && w.frames() == 6 * 48000, w.rate(), w.channels(), w.width(), w.frames());
        check(0.6 < w.peak() && w.peak() < 0.72, "its peak is about -3 dB");
        eq(one.d().get("settings"), J.obj("mood", "calm", "key", "C", "tempo", 60, "length", 6, "instruments", J.arr("tanpura", "pad"), "seed", 5), one.d().get("settings"));
        // every mood and instrument makes a track; an instrument added changes it
        for (String m : List.of("tense", "epic", "playful", "devotional")) {
            J d = made(J.obj("mood", m, "length", 5, "seed", 1)).d();
            check(d.get("settings").str("mood").equals(m) && Math.abs(d.dbl("duration") - 5) < 0.01);
        }
        byte[] withFlute = made(J.obj("mood", "calm", "length", 10, "seed", 5, "instruments", J.arr("tanpura", "pad", "flute"))).raw();
        byte[] without = made(J.obj("mood", "calm", "length", 10, "seed", 5)).raw();
        check(!Arrays.equals(withFlute, without));
        // a seed left out is drawn and given back
        check(ok("/api/voice-studio/music/render", J.obj("settings", J.obj("length", 5))).get("settings").get("seed").value() instanceof Long);
        Object[][] wrong = {{J.obj("mood", "jazz"), "mood is"}, {J.obj("key", "H"), "key is"}, {J.obj("tempo", 10), "tempo is"}, {J.obj("length", 4), "length is"}, {J.obj("length", 500), "length is"},
                {J.obj("instruments", J.arr()), "instruments is"}, {J.obj("instruments", J.arr("kazoo")), "instrument is"}, {J.obj("seed", -1), "seed is"}, {J.obj("seed", 1.5), "seed is"}, {J.obj("colour", 1), "not"}};
        for (Object[] bad : wrong) {
            Http.Res e = Support.post("/api/voice-studio/music/render", J.obj("settings", bad[0]));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        // saved in Catalog → Audios, its settings kept
        J saved = ok("/api/voice-studio/music/save", J.obj("settings", J.obj("mood", "devotional", "length", 8, "seed", 11), "name", "TEST bed", "tags", J.arr("temple"))).get("audio");
        try {
            check(saved.str("kind").equals("music") && saved.get("music").str("mood").equals("devotional") && saved.get("music").num("seed") == 11 && Math.abs(saved.dbl("duration") - 8) < 0.1, saved);
            J tags = saved.get("tags");
            check(tags.get(0).str().equals("music bed") && tags.get(1).str().equals("devotional") && tags.contains("temple"), tags);
            check(state().get("audio").byId(saved.str("id")).get("music").str("key").equals("F"));
            for (J body : List.of(J.obj("settings", J.obj(), "name", ""), J.obj("settings", J.obj("mood", "x"), "name", "TEST bad"), J.obj("settings", J.obj(), "name", "x".repeat(81)),
                    J.obj("settings", J.obj(), "name", "TEST bad", "tags", J.arr("x".repeat(80)))))
                check(Support.status("POST", "/api/voice-studio/music/save", body) == 400, body);
        } finally {
            Api.delete("/api/audio/" + saved.str("id"));
        }
        // the page and the docs
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("async function musicBed(", "voice-studio/music/render", "voice-studio/music/save", "mb-hear", "vsp-music", "music: musicBed"))
            check(vs.contains(part), part);
        String app = Api.pageSource();
        check(app.contains("[\"music\", \"🎼 Music bed\"]") && app.contains("au-bed"));
        check(Text.read(Env.ROOT.resolve("user-additional-features/voice studio/server/web/VoiceStudioRoutes.java")).contains("MusicBedRoutes"));
    }
}
