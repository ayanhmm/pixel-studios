package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The measuring behind {@link FinishedChecks}: one ffmpeg pass over the compiled video (loudness, its loudest moment,
 * silence, black and still picture), then, when the build mixed music under voices, the voices and the music mixed apart
 * the way the build mixed them ({@link AudioMix#mix}) and their loudness compared scene by scene. Exact numbers, no model.
 */
final class FinishedMeasure {
    private FinishedMeasure() {}

    /** The limits (2026-12-14): reels sit near -14 to -16 LUFS; the voice wants the music 8 dB or more under it while it speaks. */
    static final double QUIET_LUFS = -20, LOUD_LUFS = -9, PEAK_DB = -0.1, MUSIC_UNDER_DB = 8, DEAD_AIR_S = 1.0, BLACK_S = 0.6, FROZEN_S = 4.0;
    /** Momentary loudness (400 ms) above this counts as the voice speaking. */
    static final double SPEAKING_LUFS = -40;

    private static final Pattern BLACK = Pattern.compile("black_start:\\s*([\\d.]+)\\s+black_end:\\s*([\\d.]+)");
    private static final Pattern SIL_START = Pattern.compile("silence_start:\\s*(-?[\\d.]+)"), SIL_END = Pattern.compile("silence_end:\\s*([\\d.]+)");
    private static final Pattern FREEZE_START = Pattern.compile("freeze_start:\\s*([\\d.]+)"), FREEZE_END = Pattern.compile("freeze_end:\\s*([\\d.]+)");
    private static final Pattern SUM_I = Pattern.compile("(?m)^\\s+I:\\s+(-?[\\d.]+|-inf) LUFS"), SUM_PEAK = Pattern.compile("(?m)^\\s+Peak:\\s+(-?[\\d.]+|-inf) dBFS");
    private static final Pattern MOMENT = Pattern.compile("t:\\s*([\\d.]+)\\s+TARGET:\\S+ LUFS\\s+M:\\s*(-?[\\d.]+|-inf)");

    /** Measures fin, adds what it finds to found, and returns the numbers measured. */
    static Map<String, Object> measure(Path fin, Map<String, Object> plan, List<Map<String, Object>> found) {
        double total = FinishedChecks.length(fin);
        boolean sound = Media.hasAudio(fin);
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-hide_banner", "-nostats", "-i", fin.toString(), "-vf",
                String.format(Locale.ROOT, "blackdetect=d=%.2f:pix_th=0.10,freezedetect=n=-60dB:d=%.2f", BLACK_S, FROZEN_S)));
        if (sound) cmd.addAll(List.of("-af", String.format(Locale.ROOT, "silencedetect=noise=-50dB:d=%.2f,ebur128=peak=true", DEAD_AIR_S)));
        cmd.addAll(List.of("-f", "null", "-"));
        Util.Run r = Util.run(cmd, null);
        if (r.code() != 0) throw new IllegalStateException(r.lastErr());
        String log = r.err();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(Keys.DURATION, FinishedChecks.round(total));
        List<double[]> blacks = ranges(log, BLACK, null, total), still = ranges(log, FREEZE_START, FREEZE_END, total);
        for (double[] b : blacks) found.add(FinishedChecks.stretch(plan, FinishedChecks.BLACK, b[0], b[1], "The picture is black",
                "Check that the scene has its pictures, or that a transition isn't held too long."));
        for (double[] f : still) {
            if (blacks.stream().anyMatch(b -> b[0] <= f[0] + 0.1 && b[1] >= f[1] - 0.1)) continue;   // a black stretch is said once
            found.add(FinishedChecks.stretch(plan, FinishedChecks.FROZEN, f[0], f[1], "Nothing in the picture moves",
                    "Give it a movement or a camera move, or make the scene shorter."));
        }
        if (!sound) {
            found.add(FinishedChecks.finding(null, FinishedChecks.LOUDNESS, "The compiled video has no sound at all.", 0, total));
            return m;
        }
        for (double[] s : ranges(log, SIL_START, SIL_END, total)) {
            if (s[0] >= total - 1.2) continue;   // the last second fades out on purpose
            found.add(FinishedChecks.stretch(plan, FinishedChecks.DEAD_AIR, s[0], s[1], "Nothing is heard: no voice, music or sound",
                    "Start the voice sooner, close the gap, or put music under it."));
        }
        double lufs = last(log, SUM_I), peak = last(log, SUM_PEAK);
        m.put(VideoMeasureKeys.LUFS, lufs);
        m.put(VideoMeasureKeys.PEAK_DB, peak);
        String whole = String.format(Locale.ROOT, "about %.0f LUFS, where most reels sit near -14 to -16", lufs);
        if (lufs > -70 && lufs < QUIET_LUFS) found.add(FinishedChecks.finding(null, FinishedChecks.LOUDNESS, "The whole video is quiet: " + whole
                + ". Phones will play it softly: set Loudness to Levelled (Setup → Voice), or raise the voice volume.", 0, total));
        if (lufs > LOUD_LUFS) found.add(FinishedChecks.finding(null, FinishedChecks.LOUDNESS, "The whole video is very loud: " + whole
                + ". Set Loudness to Levelled (Setup → Voice), or lower the music and the voice volume.", 0, total));
        if (peak > PEAK_DB) found.add(FinishedChecks.finding(null, FinishedChecks.LOUDNESS, String.format(Locale.ROOT,
                "Its loudest moments reach %.1f dB and may crackle on phones. Lower the music or the voice volume, or set Loudness to Levelled.", peak), 0, total));
        voiceAndMusic(plan, total, m, found);
        return m;
    }

    /** Stretches (start, end) a log names; an end that never came is the end of the video. */
    static List<double[]> ranges(String log, Pattern start, Pattern end, double total) {
        List<double[]> out = new ArrayList<>();
        if (end == null) { Matcher b = start.matcher(log); while (b.find()) out.add(new double[]{Double.parseDouble(b.group(1)), Double.parseDouble(b.group(2))}); return out; }
        Double open = null;
        for (String line : log.split("\n")) {
            Matcher a = start.matcher(line), z = end.matcher(line);
            if (a.find()) open = Math.max(0, Double.parseDouble(a.group(1)));
            else if (z.find() && open != null) { out.add(new double[]{open, Double.parseDouble(z.group(1))}); open = null; }
        }
        if (open != null && total - open > 0.05) out.add(new double[]{open, total});
        return out;
    }

    static double last(String log, Pattern p) {
        Matcher x = p.matcher(log);
        double v = -99;
        while (x.find()) v = x.group(1).equals("-inf") ? -99 : Double.parseDouble(x.group(1));
        return v;
    }

    // ------------------------------------------------------------ the voice against the music, scene by scene

    /**
     * The build's sound with only some of its tracks: the voices, or the music (neither voices nor sound effects). (2026-12-18)
     * With auto-ducking on, the music is measured as heard: lowered under the voices, which are not heard themselves.
     */
    static Map<String, Object> only(Map<String, Object> audio, boolean voices) {
        List<Object> keep = new ArrayList<>(), keys = new ArrayList<>();
        for (Map<String, Object> t : Util.maps(audio.get(Keys.TRACKS))) {
            if (Util.truthy(t, Keys.VOICE) == voices && (voices || !Util.truthy(t, Keys.SFX))) keep.add(t);
            else if (!voices && Util.truthy(t, Keys.VOICE)) keys.add(t);
        }
        if (keep.isEmpty()) return null;
        String duck = Util.str(audio, Keys.DUCKING_FILTERS);
        if (voices || duck.isEmpty() || keys.isEmpty()) return Util.obj(Keys.CLIP_VOLUME, 0.0, Keys.TRACKS, keep);
        keep.addAll(keys);
        return Util.obj(Keys.CLIP_VOLUME, 0.0, Keys.TRACKS, keep, Keys.DUCKING_FILTERS, duck, Keys.DUCK_KEY_ONLY, true);
    }

    /** The momentary loudness (every 0.1 s) of the given tracks mixed alone, as the build mixed them. */
    static List<double[]> moments(Map<String, Object> audio, double total) {
        List<String> inputs = new ArrayList<>(List.of("-f", "lavfi", "-t", String.format(Locale.ROOT, "%.3f", total), "-i", "anullsrc=r=44100:cl=stereo"));
        String mix = AudioMix.mix(audio, total, inputs, 1);
        if (mix == null) return List.of();
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-hide_banner", "-nostats"));
        cmd.addAll(inputs);
        cmd.addAll(List.of("-filter_complex", "[0:a]anull[a];" + mix + ";[aout]ebur128[m]", "-map", "[m]", "-f", "null", "-"));
        Util.Run r = Util.run(cmd, null);
        if (r.code() != 0) throw new IllegalStateException(r.lastErr());
        List<double[]> out = new ArrayList<>();
        Matcher x = MOMENT.matcher(r.err());
        while (x.find()) out.add(new double[]{Double.parseDouble(x.group(1)), x.group(2).equals("-inf") ? -120 : Double.parseDouble(x.group(2))});
        return out;
    }

    static void voiceAndMusic(Map<String, Object> plan, double total, Map<String, Object> m, List<Map<String, Object>> found) {
        Map<String, Object> audio = Util.map(plan.get(Keys.AUDIO));
        Map<String, Object> voices = only(audio, true), music = only(audio, false);
        if (voices == null || music == null || Util.maps(plan.get(Keys.SCENES)).isEmpty()) return;
        List<double[]> v = moments(voices, total), mu = moments(music, total);
        List<Object> per = new ArrayList<>();
        for (Map<String, Object> s : Util.maps(plan.get(Keys.SCENES))) {
            double a = Util.num(s, Keys.START), b = Util.num(s, Keys.END), ve = 0, me = 0;
            int n = 0;
            for (int i = 0; i < v.size() && i < mu.size(); i++) {
                double t = v.get(i)[0];
                if (t < a + 0.4 || t > b || v.get(i)[1] < SPEAKING_LUFS) continue;   // while its voice speaks (ebur128's window is 0.4 s)
                ve += Math.pow(10, v.get(i)[1] / 10); me += Math.pow(10, mu.get(i)[1] / 10); n++;
            }
            if (n < 5) continue;   // under half a second of voice: nothing to compare
            double under = 10 * Math.log10(ve / n) - 10 * Math.log10(Math.max(1e-12, me / n));
            per.add(Util.obj(Keys.ID, Util.str(s, Keys.ID), VideoMeasureKeys.MUSIC_UNDER_DB, FinishedChecks.round(under)));
            if (under < MUSIC_UNDER_DB) found.add(FinishedChecks.finding(s, FinishedChecks.VOICE_MUSIC, String.format(Locale.ROOT,
                    "While the voice speaks, the music is only %.0f dB under it (keep it %.0f dB or more under, so the words are easy to follow). Lower the music's volume (Clips editor → Video music, or Components → Audio).",
                    under, MUSIC_UNDER_DB), a, b));
        }
        m.put(VideoMeasureKeys.SCENES_MUSIC_UNDER, per);
    }

    /** Field names of the numbers measured. */
    static final class VideoMeasureKeys {
        private VideoMeasureKeys() {}
        static final String LUFS = "lufs", PEAK_DB = "peak_db", MUSIC_UNDER_DB = "music_under_db", SCENES_MUSIC_UNDER = "scenes_music_under";
    }
}
