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
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: abc_tunes. */
final class AbcTunesTests {
    private AbcTunesTests() {}

    private static final String B = "/api/voice-studio/music/";

    private record Rendered(JsonValue r, short[] samples) {}

    private static Rendered samples(JsonValue settings) {
        JsonValue r = ok(B + "render", JsonValue.obj("settings", settings));
        return new Rendered(r, AudioChecks.wav(AudioChecks.served(r.str("url"))).samples());
    }

    /** The pitch (Hz) of a stretch of the melody alone, by autocorrelation (the first strong repeat). */
    private static double freq(short[] xs, double t0, double t1) {
        int from = Math.min((int) (t0 * 48000), xs.length), to = Math.min((int) (t1 * 48000), xs.length);
        double[] seg = new double[Math.min(to - from, 2400)];
        for (int i = 0; i < seg.length; i++) seg[i] = xs[from + i] / 32768.0;
        int n = seg.length - 330;
        double[] cor = new double[331];   // lags 48 to 329; the others stay 0
        double best = Double.NEGATIVE_INFINITY;
        for (int lag = 48; lag < 330; lag++) {
            double sum = 0;
            for (int i = 0; i < n; i += 2) sum += seg[i] * seg[i + lag];
            cor[lag] = sum;
            best = Math.max(best, sum);
        }
        for (int l = 48; l < 330; l++)
            if (cor[l] > 0.9 * best && cor[l] >= cor[l - 1] && cor[l] >= cor[l + 1]) return 48000.0 / l;
        throw new AssertionError("no pitch found");
    }

    private static String hash(JsonValue r) { return Arrays.toString(Support.get("/" + r.str("url")).bytes()); }

    /**
     * 2026-12-09 (owner: ABC notation, the standard text format for melodies, for music beds): a tune written in ABC is read
     * strictly (key, tempo, repeats, chord symbols, ties, tuplets; anything unknown refused with its line), its notes play
     * at the right pitches as flute or piano, its chord symbols drive the pad and bass, nothing in it runs; saved beds
     * keep the text.
     */
    static void abcTunes(TestContext ctx) {
        String abc = "X:1\nT:Twinkle\nM:4/4\nL:1/4\nQ:1/4=120\nK:C\n\"C\"CCGG|\"F\"AAG2|\n";
        JsonValue d = ok(B + "abc", JsonValue.obj("abc", abc));
        eq(JsonValue.arr(d.get("title"), d.get("tonic"), d.get("tempo"), d.get("notes"), d.get("voices"), d.get("chords"), d.get("beats")), JsonValue.arr("Twinkle", "C", 120, 7, 1, 2, 8.0), d);
        double[] pitches = {261.6, 261.6, 392, 392, 440, 440, 392};
        for (String mel : List.of("flute", "piano")) {
            Rendered x = samples(JsonValue.obj("abc", abc, "melody", mel, "instruments", JsonValue.arr(), "length", 6, "seed", 1));
            JsonValue s = x.r().get("settings");
            check(s.num("tempo") == 120 && s.str("key").equals("C") && s.str("abc").equals(abc) && s.str("melody").equals(mel), s);
            int loudest = 0;
            for (short v : x.samples()) loudest = Math.max(loudest, Math.abs((int) v));
            check(loudest / 32768.0 > 0.5, mel);
            for (int i = 0; i < pitches.length; i++) {   // a note every half second at 120 quarter notes a minute
                double got = freq(x.samples(), i * 0.5 + 0.12, i * 0.5 + 0.42), hz = pitches[i];
                check(Math.abs(got - hz) / hz < 0.06, mel, i, got, hz);
            }
        }
        JsonValue a = ok(B + "render", JsonValue.obj("settings", JsonValue.obj("abc", abc, "seed", 4)));
        check(hash(a).equals(hash(ok(B + "render", JsonValue.obj("settings", JsonValue.obj("abc", abc, "seed", 4))))), "same tune, same seed, same track");
        JsonValue instruments = a.get("settings").get("instruments");
        check(!instruments.contains("flute") && !instruments.contains("piano"), instruments);
        ok(B + "render", JsonValue.obj("settings", JsonValue.obj("abc", "X:1\nL:1/8\nK:Am\nA2 c e a2 e c|", "length", 12)));   // no chord symbols: the key note and its fifth
        Object[][] good = {{"X:1\nL:1/4\nK:C\n(3CDE F2|", 4}, {"X:1\nL:1/4\nK:C\n|:CD:|EF|", 6}, {"X:1\nL:1/4\nK:C\nC-C D|", 2}, {"X:1\nL:1/4\nK:C\nV:1\nCD\nV:2\nEF", 4},
                {"X:1\nL:1/8\nK:G\nF G f ^F =F|F2 F/2 F3/2|", 8}, {"X:1\nK:Dmix\n!trill!C {B}c [CEG]2|", 3}};
        for (Object[] g : good) check(ok(B + "abc", JsonValue.obj("abc", g[0])).num("notes") == (int) g[1], g[0]);
        String[][] wrong = {{"", "empty"}, {"X:1\nCDE", "header line"}, {"X:1\nK:C\nC `", "isn't understood"}, {"X:1\nK:C\n[K:G]C", "inline fields"}, {"X:1\nK:C\nC|1 D :|2 E", "numbered endings"},
                {"X:1\nK:C\n\"foo\"C", "isn't a chord"}, {"X:1\nM:3\nK:C\nC", "fraction"}, {"X:1\nK:Hx\nC", "K: is a key"}, {"X:1\nK:C\nz", "no notes"},
                {"X:1\nK:C\nV:1\nV:2\nV:3\nV:4\nC", "at most 3 voices"}, {"X:1\nK:C\n" + "C".repeat(2100), "more than 2000 notes"}, {"X:1\nK:C\n" + "C".repeat(9000), "at most 8000"},
                {"X:1\nK:C\nC\nK:G\nD", "changes inside the tune"}, {"X:1\nK:C\nC & D", "isn't understood"}, {"X:1\nL:1/4\nQ:abc\nK:C\nC", "Q:"}};
        for (String[] bad : wrong) {
            Http.Res e = Support.post(B + "abc", JsonValue.obj("abc", bad[0]));
            check(e.status() == 400 && e.error().toLowerCase().contains(bad[1].toLowerCase()) || (bad[0].isEmpty() && e.status() == 400), Support.head(bad[0], 30), e);
        }
        check(Support.post(B + "abc", JsonValue.obj("abc", "X:1\nK:C\nC `")).error().contains("line 3"), "the line is named");
        for (JsonValue bad : List.of(JsonValue.obj("abc", 5), JsonValue.obj("melody", "flute"), JsonValue.obj("abc", abc, "melody", "tuba"), JsonValue.obj("abc", "X:1\nQ:1/4=300\nK:C\nC")))
            check(Support.status("POST", B + "render", JsonValue.obj("settings", bad)) == 400, bad);
        check(Support.status("POST", B + "abc", JsonValue.obj("abc", 5)) == 400);
        JsonValue s = ok(B + "save", JsonValue.obj("settings", JsonValue.obj("abc", abc, "melody", "piano"), "name", "TEST tune")).get("audio");
        try {
            check(s.get("music").str("abc").equals(abc) && s.get("music").str("melody").equals("piano") && s.str("kind").equals("music"), s);
        } finally {
            Api.delete("/api/audio/" + s.str("id"));
        }
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("mb-abc", "music/abc", "abcCheck", "A tune of your own, in ABC notation"))
            check(vs.contains(part), part);
        check(Text.read(TestEnvironment.ROOT.resolve("user-additional-features/voice studio/server/validation/MusicSettingsValidator.java")).contains("AbcNotation"));
    }
}
