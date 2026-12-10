package pixelstudios.addons.voicestudio.voices;

import pixelstudios.addons.voicestudio.VoiceStudio;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Autotune. */
public final class VoiceAutotune {
    /**
     * (2026-12-02, asked by Ayan) Autotune, kept light: the take's pitch is found every 20 ms (YIN, on a 16 kHz copy, in
     * Java), each moment is moved to the nearest note of the key and scale, and ffmpeg's rubberband changes the pitch at
     * those moments (timed commands), keeping the voice's own formants. Soft glides toward the note and corrects most of
     * the way (natural); hard snaps at once (the robotic sound). Quiet or unpitched moments are left as they are.
     */
    public static final class Autotune {
        private Autotune() {}
        static final List<String> KEYS = VoiceEffects.KEYS.subList(0, 12);   // the notes (without "auto")
        /** The keys found while rendering (for the page to say which), per request. */
        public static final ThreadLocal<List<String>> FOUND = new ThreadLocal<>();
        static final int RATE = 16000, WIN = 1024, HOP = 320;

        public static Path tune(Path in, String pre, boolean hard, String key, String scale, String name) throws IOException, InterruptedException {
            Path cut = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".wav"), cmds = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".txt"), out = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".wav");
            try {
                ffmpeg(List.of("-i", in.toString(), "-af", pre, "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", cut.toString()));
                float[] x = pcm16k(cut);
                double[] f0 = pitches(x);
                int k0 = KEYS.indexOf(key);
                String sc = scale;
                if (!sc.equals("chromatic") && (k0 < 0 || sc.equals("auto"))) {   // (2026-12-02) the key, and major or minor, found from the take itself
                    int[] found = detect(f0, k0, sc);
                    if (found == null) sc = "chromatic";   // too little singing to tell: every note
                    else { k0 = found[0]; sc = found[1] == 0 ? "major" : "minor"; }
                    if (FOUND.get() != null) FOUND.get().add((name.isBlank() ? "A take" : name) + ": " + (found == null ? "no clear key (every note)" : KEYS.get(k0) + " " + sc));
                }
                double[] ratio = ratios(f0, hard, Math.max(0, k0), sc);
                StringBuilder c = new StringBuilder("0.000 rubberband pitch 1.00000;\n");
                double last = 1;
                for (int k = 0; k < ratio.length; k++) {
                    if (Math.abs(ratio[k] - last) < 0.002) continue;
                    c.append(String.format(Locale.ROOT, "%.3f rubberband pitch %.5f;\n", k * (double) HOP / RATE, ratio[k]));
                    last = ratio[k];
                }
                Files.writeString(cmds, c.toString());
                ffmpeg(List.of("-i", cut.toString(), "-af", "asendcmd=f='" + cmds.toString().replace("'", "") + "',rubberband=pitch=1:formant=preserved:transients=smooth",
                        "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
                return out;
            } finally {
                Files.deleteIfExists(cut);
                Files.deleteIfExists(cmds);
            }
        }

        /** The take as 16 kHz mono samples (for finding its pitch). */
        static float[] pcm16k(Path wav) throws IOException, InterruptedException {
            Process p = new ProcessBuilder("ffmpeg", "-v", "error", "-nostdin", "-i", wav.toString(), "-f", "s16le", "-ac", "1", "-ar", String.valueOf(RATE), "-").start();
            byte[] b = p.getInputStream().readAllBytes();
            p.getErrorStream().readAllBytes();
            if (p.waitFor() != 0) throw new IOException("its pitch couldn't be read");
            float[] x = new float[b.length / 2];
            for (int i = 0; i < x.length; i++) x[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768f;
            return x;
        }

        /** The pitch (Hz) every 20 ms, 0 where it's quiet or has no clear pitch. */
        static double[] pitches(float[] x) {
            int n = Math.max(0, (x.length - WIN) / HOP + 1);
            double[] f = new double[n];
            for (int k = 0; k < n; k++) f[k] = yin(x, k * HOP);
            return f;
        }

        // Krumhansl–Kessler key profiles: how much each note of a key is heard in music in that key (from the tonic up)
        static final double[] MAJOR = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
        static final double[] MINOR = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};

        /** The take's key {tonic 0–11, 0 major | 1 minor}: the notes it sings most (time on each) matched against every key's
         *  profile, the best correlation winning. A key or a mode already given stays. Null with under a second of pitch. */
        static int[] detect(double[] f0, int key, String scale) {
            double[] hist = new double[12];
            int voiced = 0;
            for (double f : f0) {
                if (f <= 0) continue;
                double midi = 69 + 12 * Math.log(f / 440) / Math.log(2);
                hist[Math.floorMod((int) Math.round(midi), 12)]++;
                voiced++;
            }
            if (voiced < 50) return null;
            int[] best = null;
            double top = -2;
            for (int mode = 0; mode < 2; mode++) {
                if ((scale.equals("major") && mode == 1) || (scale.equals("minor") && mode == 0)) continue;
                for (int k = 0; k < 12; k++) {
                    if (key >= 0 && k != key) continue;
                    double[] prof = new double[12];
                    for (int i = 0; i < 12; i++) prof[(i + k) % 12] = (mode == 0 ? MAJOR : MINOR)[i];
                    double r = corr(hist, prof);
                    if (r > top) { top = r; best = new int[] {k, mode}; }
                }
            }
            return best;
        }
        static double corr(double[] a, double[] b) {
            double ma = 0, mb = 0;
            for (int i = 0; i < 12; i++) { ma += a[i] / 12; mb += b[i] / 12; }
            double num = 0, da = 0, db = 0;
            for (int i = 0; i < 12; i++) { num += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma) * (a[i] - ma); db += (b[i] - mb) * (b[i] - mb); }
            return da == 0 || db == 0 ? 0 : num / Math.sqrt(da * db);
        }

        /** For each 20 ms: how much to move the pitch (1 = leave it). */
        static double[] ratios(double[] f0s, boolean hard, int key, String scale) {
            int n = f0s.length;
            double[] out = new double[n];
            int[] steps = scale.equals("major") ? new int[] {0, 2, 4, 5, 7, 9, 11} : scale.equals("minor") ? new int[] {0, 2, 3, 5, 7, 8, 10} : new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
            double cur = 1;
            for (int k = 0; k < n; k++) {
                double f0 = f0s[k], want = 1;
                if (f0 > 0) {
                    double midi = 69 + 12 * Math.log(f0 / 440) / Math.log(2), best = midi, gap = 99;
                    for (int o = -1; o <= 11; o++) for (int s : steps) {
                        double note = 12 * o + key + s;   // a note of the scale (MIDI numbers, octaves around the voice)
                        if (Math.abs(note - midi) < gap) { gap = Math.abs(note - midi); best = note; }
                    }
                    want = Math.pow(2, (best - midi) / 12 * (hard ? 1 : 0.75));
                    want = Math.max(0.75, Math.min(1.33, want));
                }
                cur = hard ? want : cur + (want - cur) * 0.35;   // soft: a glide, not a jump
                out[k] = cur;
            }
            return out;
        }

        /** The pitch (Hz) of one window (YIN), or 0 when it's quiet or has no clear pitch. */
        static double yin(float[] x, int at) {
            int half = WIN / 2, minLag = RATE / 600, maxLag = Math.min(half - 1, RATE / 70);
            double e = 0;
            for (int i = 0; i < WIN; i++) e += x[at + i] * x[at + i];
            if (Math.sqrt(e / WIN) < 0.01) return 0;   // quieter than about -40 dB
            double[] d = new double[maxLag + 1];
            for (int lag = 1; lag <= maxLag; lag++) {
                double s = 0;
                for (int i = 0; i < half; i++) { double v = x[at + i] - x[at + i + lag]; s += v * v; }
                d[lag] = s;
            }
            double run = 0;
            for (int lag = 1; lag <= maxLag; lag++) {
                run += d[lag];
                double cm = run == 0 ? 1 : d[lag] * lag / run;
                if (lag >= minLag && cm < 0.15) {
                    while (lag + 1 <= maxLag && d[lag + 1] * (lag + 1) / (run + d[lag + 1]) < cm) { lag++; run += d[lag]; cm = d[lag] * lag / run; }
                    return (double) RATE / lag;
                }
            }
            return 0;
        }
    }

    public static void ffmpeg(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException("ffmpeg: " + U.head(log.strip(), 400));
    }
}
