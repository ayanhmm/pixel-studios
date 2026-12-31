package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Steps;
import testsupport.helpers.TempDirs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: equaliser. */
final class EqualiserTests {
    private EqualiserTests() {}

    static final String EQ = "/api/voice-studio/eq";

    /** The loudest sample of a preview made with this equaliser. */
    private static double peak(String piece, Object eq) {
        JsonValue d = ok(EQ + "/render", JsonValue.obj("piece", piece, "eq", eq, "from", 0.5, "length", 1));   // past the tone's start, whose click a cut lets through
        return AudioChecks.wav(AudioChecks.served(d.str("url"))).peak();
    }

    /** The mean volume (dB) of 800 Hz music, from 1 s for 1.5 s, under a 300 Hz voice at this level, through the ducking filter (null: the music alone). */
    private static double ducked(String duck, double voice) {
        Programs.Out o = Programs.run("ffmpeg", "-hide_banner", "-nostats",
                "-f", "lavfi", "-i", "sine=f=300:d=3,volume=" + voice + ",aformat=sample_fmts=fltp:channel_layouts=stereo",
                "-f", "lavfi", "-i", "sine=f=800:d=3,volume=1.6,aformat=sample_fmts=fltp:channel_layouts=stereo",
                "-filter_complex", (duck == null ? "[0]anullsink;[1]anull" : "[0]apad[k];[1][k]" + duck) + ",atrim=start=1:duration=1.5,volumedetect", "-f", "null", "-");
        for (String l : o.stderr().split("\n")) if (l.contains("mean_volume:")) return Double.parseDouble(l.replaceAll(".*mean_volume: (-?[0-9.]+) dB.*", "$1"));
        throw new AssertionError("no mean_volume in " + o.stderr());
    }

    /** (2026-12-21, a real run on the owner's Mac: local voices at about -27 dB lowered the music by only 1-5 dB) the
     *  auto-ducking filter lowers music (-20 dB) by 6 dB or more under a quiet voice (-27 dB). */
    private static void duckingStrength() {
        String src = Text.read(TestEnvironment.ROOT.resolve("user-additional-features/voice studio/server/render/EqualiserFilters.java"));
        String duck = src.replaceAll("(?s).*DUCKING = \"([^\"]+)\".*", "$1");
        check(duck.startsWith("sidechaincompress="), duck);
        double music = ducked(null, 0.48), quiet = ducked(duck, 0.48);
        check(music - quiet >= 6, "a quiet voice lowers the music by 6 dB or more (the old filter: 1 dB)", music, quiet);
    }

    /**
     * 2026-12-18 (asked by the owner: "a new user-accessible-feature 'equaliser' in the sound studio addon, so that it
     * would improve the audio quality of user's videos as well as the auto-pilot"): the ready-made equalisers; a preview
     * of a take through one (48 kHz, its length, a low cut quietens a low tone, a bell raises it); wrong bands refused;
     * the owner's own kept, renamed, deleted (a ready-made one can't be changed); a Catalog audio saved through one as a
     * new audio of the same kind, tagged "equalised", the original left as it was; a voice rendered with one; a video's
     * "equaliser" setting off by default and checked; (2026-12-18) its "auto_ducking" setting the same; the page, the
     * Auto-pilot tools and the docs say so.
     */
    static void equaliser(TestContext ctx) {
        Path tmp = TempDirs.make("ps-eq-");
        String own = null, made = null, up = null;
        JsonValue p = null, r = null;
        try {
            JsonValue all = Api.get(EQ);
            List<String> ids = all.get("equalisers").strs("id");
            check(ids.subList(0, 9).equals(List.of("flat", "voice_clarity", "warm_narrator", "podcast", "remove_mud", "under_voice", "bass_boost", "brighten", "remove_hum")), ids);
            check(all.get("equalisers").get(1).truthy("built_in") && all.get("types").is(List.of("low_cut", "low_shelf", "bell", "notch", "high_shelf", "high_cut")), all);
            check(all.get("limits").num("bands") == 8 && all.get("limits").get("freq").is(List.of(20, 20000)), all.get("limits"));
            // a preview: a 2 s 100 Hz take through an equaliser
            String piece = Support.raw(VoiceStudioTests.PIECE, VoiceStudioTests.tone(tmp, "low.wav", 100, 2), "low.wav").json().str("id");
            JsonValue d = ok(EQ + "/render", JsonValue.obj("piece", piece, "eq", "voice_clarity", "length", 1.5));
            AudioChecks.Wav w = AudioChecks.wav(AudioChecks.served(d.str("url")));
            check(w.rate() == 48000 && Math.abs(d.dbl("duration") - 1.5) < 0.05 && d.str("filters").startsWith("highpass=f=80:poles=2,equalizer=f=250"), w.rate(), d);
            double cut = peak(piece, JsonValue.obj("bands", JsonValue.arr(JsonValue.obj("type", "low_cut", "freq", 1000, "slope", 24))));
            double raised = peak(piece, JsonValue.obj("bands", JsonValue.arr(JsonValue.obj("type", "bell", "freq", 100, "gain", 6, "q", 1))));
            double plain = peak(piece, "flat");
            check(cut < plain * 0.05 && raised > plain * 1.6, cut, plain, raised);
            Object[][] wrong = {{JsonValue.obj("bands", JsonValue.arr(JsonValue.obj("type", "bell", "freq", 5))), "freq is"},
                    {JsonValue.obj("bands", JsonValue.arr(JsonValue.obj("type", "wah", "freq", 100))), "type is"}, {JsonValue.obj("colour", 1), "not colour"},
                    {"no_such_eq", "There's no equaliser"}, {JsonValue.obj("gain", 20), "gain is"}};
            for (Object[] bad : wrong) {
                Http.Res e = Support.post(EQ + "/render", JsonValue.obj("piece", piece, "eq", bad[0]));
                check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
            }
            eq(Support.status("POST", EQ + "/render", JsonValue.obj("piece", piece, "eq", "podcast", "length", 61)), 400);
            // the owner's own: kept, renamed, its name taken refused, deleted; a ready-made one can't be changed or deleted
            JsonValue kept = ok(EQ + "/presets", JsonValue.obj("name", "TEST my eq", "bands", JsonValue.arr(JsonValue.obj("type", "bell", "freq", 2000, "gain", 3)), "gain", -1)).get("equaliser");
            own = kept.str("id");
            check(own.matches("eq-[0-9a-f]{16}") && kept.get("bands").get(0).num("q") == 1, kept);
            check(Api.get(EQ).get("equalisers").strs("id").contains(own));
            eq(Support.status("POST", EQ + "/presets", JsonValue.obj("name", "test MY EQ", "bands", JsonValue.arr())), 409);
            eq(Support.status("POST", EQ + "/presets", JsonValue.obj("name", "Podcast", "bands", JsonValue.arr())), 409);
            eq(Support.status("POST", EQ + "/presets", JsonValue.obj("id", "podcast", "name", "Mine")), 400);
            eq(Support.status("POST", EQ + "/presets", JsonValue.obj("name", "", "bands", JsonValue.arr())), 400);
            eq(ok(EQ + "/presets", JsonValue.obj("id", own, "name", "TEST my eq 2")).get("equaliser").get("bands").size(), 1);
            check(ok(EQ + "/render", JsonValue.obj("piece", piece, "eq", own)).str("filters").equals("equalizer=f=2000:t=q:w=1:g=3,volume=0.8913"));
            eq(Support.status("DELETE", EQ + "/presets/podcast", null), 404);
            // a Catalog audio through an equaliser: a new audio of the same kind, the original as it was
            Http.Res u = Support.raw("/api/audio/upload?kind=effect&name=TEST%20eq%20src", VoiceStudioTests.tone(tmp, "src.wav", 440, 1), "src.wav");
            up = u.json().str("id");
            String file = state().get("audio").byId(up).str("file");
            JsonValue a = ok(EQ + "/save", JsonValue.obj("audio", up, "eq", "brighten", "name", "TEST eq made", "tags", JsonValue.arr("bright"))).get("audio");
            made = a.str("id");
            check(a.str("kind").equals("effect") && a.get("tags").get(0).str().equals("equalised") && a.get("tags").contains("bright"), a);
            check(a.get("equalised").str("from").equals(up) && a.get("equalised").str("id").equals("brighten") && a.get("equalised").get("eq").get("bands").size() > 0, a.get("equalised"));
            eq(state().get("audio").byId(up).str("file"), file);
            eq(Support.status("POST", EQ + "/save", JsonValue.obj("audio", up, "eq", "flat", "name", "TEST flat")), 400);
            eq(Support.status("POST", EQ + "/save", JsonValue.obj("audio", "nope", "eq", "podcast", "name", "TEST x")), 400);
            eq(Support.status("POST", EQ + "/save", JsonValue.obj("audio", up, "eq", "podcast", "name", "")), 400);
            // a voice rendered with an equaliser in its plan sounds different
            JsonValue plain2 = ok(VoiceStudioTests.RENDER, JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", piece))));
            JsonValue boosted = ok(VoiceStudioTests.RENDER, JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", piece)), "eq", "bass_boost"));
            check(!java.util.Arrays.equals(AudioChecks.served(plain2.str("url")), AudioChecks.served(boosted.str("url"))));
            // a video's equaliser: off by default, checked, kept
            p = ok("/api/projects", JsonValue.obj("name", "TEST eq project", "topic", "t", "site", "kling", "format", "vertical"));
            r = Api.newReel(p.str("id"), "TEST eq video");
            String video = "/api/reels/" + r.str("id");
            // (2026-12-26) one suggested: for a recording of the library, or a whole video's voices; the original stays as it was
            eq(Support.status("POST", EQ + "/suggest", JsonValue.obj("video", "r-nope")), 404);
            eq(Support.status("POST", EQ + "/suggest", JsonValue.obj("video", r.str("id"))), 409);   // no voice yet
            JsonValue advice = ok(EQ + "/suggest", JsonValue.obj("audio", up));
            check(advice.get("tried").size() >= 5 && advice.dbl("off") > 5 && !advice.str("about").contains("already close") && state().get("audio").byId(up).str("file").equals(file), advice);
            eq(reel(r.str("id")).get("setup").str("equaliser"), "off");
            eq(Steps.post(video, JsonValue.obj("equaliser", "no spaces!")), 400);
            ok(video, JsonValue.obj("equaliser", "voice_clarity"));
            eq(reel(r.str("id")).get("setup").str("equaliser"), "voice_clarity");
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "equaliser", "podcast"));
            // (2026-12-18) auto-ducking, through the same hook: off by default, off or on only, kept
            eq(reel(r.str("id")).get("setup").str("auto_ducking"), "off");
            eq(Steps.post(video, JsonValue.obj("auto_ducking", "loud")), 400);
            ok(video, JsonValue.obj("auto_ducking", "on"));
            eq(reel(r.str("id")).get("setup").str("auto_ducking"), "on");
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "auto_ducking", "on"));
            duckingStrength();
            // the page, the Auto-pilot tools and the docs
            String vs = Api.addonSource("voice studio");
            for (String part : List.of("function equaliserDialog(", "voice-studio/eq/presets", "voice-studio/eq/save", "eq: equaliserDialog", "vsp-eq", "getFrequencyResponse"))
                check(vs.contains(part), part);
            String app = Api.pageSource();
            check(app.contains("me-eq-go") && app.contains("openInEqualiser") && app.contains("eqOptions") && app.contains("ss-eq-need"), "a sound's Edit window and the video's settings (the contact-admin box without the add-on)");
            check(app.contains("rows.auto_ducking") && app.contains("Turn on auto-ducking"), "the video's Auto-ducking row (the contact-admin box without the add-on)");
            String ap = Text.read(TestEnvironment.ROOT.resolve("user-additional-features/agent autopilot/user-accessible-functionalities/sounds and music/server/AutopilotSoundTools.java"));
            for (String tool : List.of("\"equalisers\"", "\"try_equaliser\"", "\"equalise_audio\"", "\"save_equaliser\"", "\"suggest_equaliser\""))
                check(ap.contains(tool), tool);
        } finally {
            if (own != null) Http.call("DELETE", EQ + "/presets/" + own);
            if (made != null) Http.call("DELETE", "/api/audio/" + made);
            if (up != null) Http.call("DELETE", "/api/audio/" + up);
            if (r != null) Steps.drop(r, p);
            TempDirs.remove(tmp);
        }
    }
}
