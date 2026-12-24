package pixelstudios.videos;

import pixelstudios.config.Config;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.Programs;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests: auto-ducking in a video's sound mix (2026-12-18, the owner: "turning on/off for Auto-ducking: music drops under
 * the voice by itself in the sound mix, using the new equaliser hook"). Off (no filter from the hook), the filter text is
 * exactly what it was before; on, the voices drive a compressor on the music and sound effects are left alone; ffmpeg
 * accepts the graph and the music really is quieter under a voice. Off, the hook gives nothing. The video checks (FinishedMeasure)
 * measure the music as it is heard: ducked when ducking is on.
 */
public final class AudioMixTest {
    private AudioMixTest() {}

    static final String DUCK = "sidechaincompress=threshold=0.01:ratio=4:attack=20:release=400";

    private static Map<String, Object> track(String id, Object... more) {
        Map<String, Object> t = Util.obj(Keys.ID, id, Keys.START, 0, Keys.VOLUME, 100);
        for (int i = 0; i + 1 < more.length; i += 2) t.put(String.valueOf(more[i]), more[i + 1]);
        return t;
    }

    /** The mean volume (dB) of the music (800 Hz, the voice is 300 Hz) that ffmpeg measures from second `from` for `len` seconds of the mixed sound. */
    private static double mean(Path dir, String filter, List<String> inputs, double from, double len) {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-hide_banner", "-nostats", "-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo:d=4"));
        cmd.addAll(inputs);
        cmd.addAll(List.of("-filter_complex", "[0:a]anull[a];" + filter + ";[aout]atrim=start=" + from + ":duration=" + len + ",bandpass=f=800:width_type=q:w=8,volumedetect", "-f", "null", "-"));
        Programs.Out o = Programs.run(new ProcessBuilder(cmd).directory(dir.toFile()), 120);
        check(o.code() == 0, "ffmpeg runs the mix", o.stderr());
        for (String l : o.stderr().split("\n")) if (l.contains("mean_volume:")) return Double.parseDouble(l.replaceAll(".*mean_volume: (-?[0-9.]+|-inf) dB.*", "$1").replace("-inf", "-200"));
        throw new AssertionError("no mean_volume in " + o.stderr());
    }

    /** The mean momentary loudness (LUFS) from second a to b of moments() (every 0.1 s). */
    private static double loud(List<double[]> m, double a, double b) {
        double sum = 0;
        int n = 0;
        for (double[] x : m) if (x[0] >= a && x[0] <= b) { sum += x[1]; n++; }
        check(n > 0, "moments measured", m.size());
        return sum / n;
    }

    public static void run() {
        Path dir = Config.ud();
        // a voice speaking for the first 2 s, music for 4 s, a sound effect
        for (String[] s : new String[][] {{"unit-voice", "sine=f=300:d=2", "voice.wav"}, {"unit-music", "sine=f=800:d=4", "music.wav"}, {"unit-fx", "sine=f=1500:d=0.5", "fx.wav"}}) {
            Programs.Out o = Programs.run("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", s[1], dir.resolve(s[2]).toString());
            check(o.code() == 0, o.stderr());
            Store.putAudio(s[0], Util.obj(Keys.ID, s[0], Keys.FILE, s[2]));
        }
        try {
            List<Object> tracks = List.of(track("unit-voice", Keys.VOICE, true), track("unit-music"), track("unit-fx", Keys.SFX, true));
            Map<String, Object> audio = Util.obj(Keys.TRACKS, tracks);
            List<String> plainIn = new ArrayList<>(), duckIn = new ArrayList<>();
            String plain = AudioMix.mix(audio, 4, plainIn, 1);
            check(!plain.contains("sidechaincompress") && !plain.contains("asplit") && plain.contains("[a0][t0][t1][t2]amix=inputs=4:"), "off: the mix as before", plain);
            Map<String, Object> ducked = Util.obj(Keys.TRACKS, tracks, Keys.DUCKING_FILTERS, DUCK);
            String on = AudioMix.mix(ducked, 4, duckIn, 1);
            check(on.contains("[t0]anull,asplit=2[vx][vsc];[vsc]apad[vkey];[t1]anull[mu];[mu][vkey]" + DUCK + "[mud];"), "on: the voice drives the music's compressor", on);
            check(on.contains("[a0][t2][vx][mud]amix=inputs=4:"), "the sound effect, the voice and the lowered music are mixed", on);
            eq(plainIn, duckIn);
            // (2026-12-24) every track is padded past the end, so the music can't drop out once the voice ends (it did in 1 mix of 15)
            eq((long) on.split("apad=whole_dur=6\\.000\\[t", -1).length - 1, 3L);
            check(!plain.contains("apad"), "off: the mix as before", plain);
            // a filter that isn't plain text is ignored (as the equaliser's)
            eq(AudioMix.mix(Util.obj(Keys.TRACKS, tracks, Keys.DUCKING_FILTERS, "volume=0;[x]"), 4, new ArrayList<>(), 1), plain);
            // no voice, or no music: nothing to duck, the mix as before
            String noVoice = AudioMix.mix(Util.obj(Keys.TRACKS, List.of(tracks.get(1), tracks.get(2)), Keys.DUCKING_FILTERS, DUCK), 4, new ArrayList<>(), 1);
            check(!noVoice.contains("sidechaincompress"), noVoice);
            // ffmpeg runs both, and the music under the voice is quieter with ducking on (after the voice it comes back)
            double under = mean(dir, plain, plainIn, 0.5, 1), underDucked = mean(dir, on, duckIn, 0.5, 1);
            // (after the voice ends at 2 s and the compressor lets go, before the mix fades out from 3 s)
            double after = mean(dir, plain, plainIn, 2.6, 0.35), afterDucked = mean(dir, on, duckIn, 2.6, 0.35);
            check(underDucked < under - 3 && Math.abs(afterDucked - after) < 2, under, underDucked, after, afterDucked);
            // the video checks measure the music as heard: with ducking, lowered under the voices, which aren't heard themselves
            Map<String, Object> musicPlain = FinishedMeasure.only(audio, false), musicDucked = FinishedMeasure.only(ducked, false);
            eq(Util.maps(musicPlain.get(Keys.TRACKS)).size(), 1);
            String keyed = AudioMix.mix(musicDucked, 4, new ArrayList<>(), 1);
            check(keyed.contains("[mu][vkey]" + DUCK + "[mud];[vx]anullsink;") && keyed.contains("[a0][mud]amix=inputs=2:"), "the music alone, ducked by a voice not heard", keyed);
            eq(FinishedMeasure.only(ducked, true).get(Keys.DUCKING_FILTERS), null);   // the voices alone: as before
            double heard = loud(FinishedMeasure.moments(musicPlain, 4), 0.6, 1.8), heardDucked = loud(FinishedMeasure.moments(musicDucked, 4), 0.6, 1.8);
            check(heardDucked < heard - 3, "the checks hear the music lowered", heard, heardDucked);
            // the hook: off, or no voice studio add-on here, gives no filter (kept, not applied)
            eq(AudioMix.duckingFilter(Util.obj(Keys.AUTO_DUCKING, "off")), null);
            String hook = AudioMix.duckingFilter(Util.obj(Keys.AUTO_DUCKING, "on"));   // null without the add-on, its compressor with it
            check(hook == null || hook.startsWith("sidechaincompress="), hook);
            eq(AudioMix.equaliserFilters(Util.obj(Keys.EQUALISER, "off")), null);
        } finally {
            for (String id : List.of("unit-voice", "unit-music", "unit-fx")) Store.removeAudio(id);
        }
    }
}
