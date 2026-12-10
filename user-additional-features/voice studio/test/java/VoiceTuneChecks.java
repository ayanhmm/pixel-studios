package addontests.voicestudio;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the voice_studio group: autotune, the key found from a take, and a voice edited from a Catalog audio. */
final class VoiceTuneChecks {
    private VoiceTuneChecks() {}

    private static J keys(J piece, String autotune, String key, String scale, boolean named) {
        J p = J.obj("piece", piece.str("id"));
        if (named) p.put("name", "Tune");
        p.put("voice", J.obj("autotune", autotune, "key", key, "scale", scale));
        return ok(VoiceStudioTests.RENDER, J.obj("pieces", J.arr(p))).get("keys");
    }

    static void autotune(Ctx ctx, Path tmp, String catalogAudio) {
        // (2026-12-02) autotune: a 225 Hz tone (between A 220 and A♯ 233) comes out on A (hard, chromatic)
        J t225 = Support.raw(VoiceStudioTests.PIECE, VoiceStudioTests.tone(tmp, "t.wav", 225, 1.5), "t.wav").json();
        J tuned = ok(VoiceStudioTests.RENDER, J.obj("pieces", J.arr(J.obj("piece", t225.str("id"), "voice", J.obj("autotune", "hard", "key", "A", "scale", "chromatic")))));
        String url = tuned.str("url");
        byte[] raw = Proc.run("ffmpeg", "-v", "error", "-ss", "0.4", "-t", "0.8", "-i", ctx.data.resolve(url.startsWith("user-data/") ? url.substring(10) : url),
                "-f", "s16le", "-ac", "1", "-ar", "48000", "-").stdoutBytes();
        short[] smp = new short[raw.length / 2];
        for (int k = 0; k < smp.length; k++) smp[k] = (short) ((raw[2 * k] & 255) | (raw[2 * k + 1] << 8));
        int rises = 0;
        for (int k = 1; k < smp.length; k++)
            if (smp[k - 1] < 0 && 0 <= smp[k]) rises++;
        double hz = rises / 0.8;
        check(214 < hz && hz < 226, hz);
        check(Support.status("POST", VoiceStudioTests.RENDER, J.obj("pieces", J.arr(J.obj("piece", t225.str("id"), "voice", J.obj("autotune", "max"))))) == 400);
        // (2026-12-02) the key found from the take: a tune in A minor (A, C, E, D, B, G♯, leaning on A and E)
        double[][] notes = {{220, .6}, {261.63, .3}, {329.63, .4}, {293.66, .3}, {220, .5}, {246.94, .3}, {207.65, .3}, {220, .6}, {329.63, .4}, {261.63, .3}, {220, .6}};
        Path mel = tmp.resolve("mel.wav");
        List<Object> args = new ArrayList<>();
        StringBuilder joined = new StringBuilder();
        for (int k = 0; k < notes.length; k++) {
            args.addAll(List.of("-f", "lavfi", "-i", "sine=frequency=" + notes[k][0] * 1.01 + ":duration=" + notes[k][1]));
            joined.append('[').append(k).append(":a]");
        }
        args.addAll(List.of("-filter_complex", joined + "concat=n=" + notes.length + ":v=0:a=1", "-ar", "44100", mel));
        Media.ffmpeg(args.toArray());
        J mp = Support.raw(VoiceStudioTests.PIECE, Text.bytes(mel), "mel.wav").json();
        J found = keys(mp, "soft", "auto", "auto", true);
        eq(found, J.arr("Tune: A minor"), found);
        J fm = keys(mp, "soft", "auto", "major", true);
        check(fm.size() == 1 && fm.get(0).str().endsWith(" major"), fm);   // told major: the best major key
        check(List.of("Tune: D major", "Tune: D minor").contains(keys(mp, "soft", "D", "auto", true).get(0).str()));
        eq(keys(mp, "hard", "A", "chromatic", false), J.arr());
        // (2026-12-02) a voice edited from a Catalog audio keeps its own copy of it, so it opens again later
        J kept2 = ok("/api/voice-studio/save", J.obj("plan", J.obj("pieces", J.arr(J.obj("audio", catalogAudio, "name", "Orig")), "voice", J.obj()), "name", "TEST vs edited", "tags", J.arr()));
        String id = kept2.get("audio").str("id");
        J kp = state().get("audio").byId(id).get("studio").get("pieces").get(0);
        check(kp.str("piece").startsWith("kept-") && !kp.has("audio") && Support.status("/" + kp.str("url")) == 200, kp);
        Api.delete("/api/audio/" + id);
    }
}
