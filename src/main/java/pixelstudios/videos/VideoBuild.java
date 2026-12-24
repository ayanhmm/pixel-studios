package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.util.Util;
import pixelstudios.util.Probe;
import pixelstudios.addons.AddOns;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.UncheckedIOException;
import java.io.IOException;

/** Joining the clips into the finished video with ffmpeg. */
public final class VideoBuild {
    private VideoBuild() {}

    /* Join clips, re-encoded (not stream-copied) so the video has an even 30 fps and audio exactly in step. */
    /** One clip for {@link #build}: its original file, the crop to cut, and its length. */
    public record Part(Path src, Map<String, Object> crop, double duration, List<Map<String, Object>> brand, Map<String, Object> edit) {
        /** Where the clip starts and ends (seconds into the original), and how fast it plays. */
        public double start() { return Math.max(0, Util.num(edit, Keys.START)); }
        double end(double full) { double e = Util.num(edit, Keys.END); return e > start() + 0.1 && e < full ? e : full; }
        public double speed() { double s = Util.num(edit, Keys.SPEED); return s >= 0.5 && s <= 2 ? s : 1; }
        boolean mute() { return Util.truthy(edit, Keys.MUTE); }
        /** The parts of the original that are kept: start to end, without the cuts. */
        List<double[]> keep(double full) {
            List<double[]> out = new ArrayList<>(List.of(new double[]{Math.min(start(), Math.max(0, full - 0.3)), end(full)}));
            for (Map<String, Object> c : Util.maps(edit == null ? null : edit.get(VideoKeys.CUTS))) {
                double a = Util.num(c, Keys.FROM), b = Util.num(c, Keys.TO);
                List<double[]> next = new ArrayList<>();
                for (double[] k : out) {
                    if (b <= k[0] || a >= k[1]) { next.add(k); continue; }
                    if (a > k[0]) next.add(new double[]{k[0], a});
                    if (b < k[1]) next.add(new double[]{b, k[1]});
                }
                out = next;
            }
            out.removeIf(k -> k[1] - k[0] < 0.04);
            return out;
        }
        /** Its length in the finished video. */
        public double length(double full) { double t = 0; for (double[] k : keep(full)) t += k[1] - k[0]; return Math.max(0.1, t / speed()); }
        boolean hasCuts() { return !Util.maps(edit == null ? null : edit.get(VideoKeys.CUTS)).isEmpty(); }
    }
    /** Why a clip edit {start, end, speed, mute, skip} can't be used, or null. end 0 = to the end. */
    public static String editError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "an edit must be an object";
        Map<String, Object> e = Util.map(o);
        for (String k : List.of("start", "end", "speed")) if (e.get(k) != null && !(e.get(k) instanceof Number)) return k + " must be a number";
        if (Util.num(e, Keys.START) < 0 || Util.num(e, Keys.END) < 0) return "start and end can't be negative";
        if (Util.num(e, Keys.END) > 0 && Util.num(e, Keys.END) < Util.num(e, Keys.START) + 0.3) return "the end must be at least 0.3 s after the start";
        if (e.get(Keys.SPEED) != null && (Util.num(e, Keys.SPEED) < 0.5 || Util.num(e, Keys.SPEED) > 2)) return "speed must be 0.5 to 2";
        List<Map<String, Object>> cuts = Util.maps(e.get(VideoKeys.CUTS));
        if (cuts.size() > 20) return "at most 20 cuts";
        for (Map<String, Object> c : cuts)
            if (Util.num(c, Keys.FROM) < 0 || Util.num(c, Keys.TO) < Util.num(c, Keys.FROM) + 0.1) return "each cut needs a start and an end at least 0.1 s later";
        return null;
    }
    /**
     * Crop every clip, fit it to the size, and join them, in one ffmpeg run from the originals. Each clip's audio is
     * evened out (44.1 kHz stereo) and padded or cut to its video's length, so sound stays in step; a clip without
     * sound gets silence.
     */
    public static void build(List<Part> parts, int[] wh, Path dst) { build(parts, wh, dst, null); }
    /** A clip's whole length: as recorded, else measured from its file (never the 1 s guess, which made the mix, the
     *  closing fade and the progress bar far too short). */
    static double fullLength(Part p) { return p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())); }

    /** As above, then mixes the video's audio tracks (Library.mix) into the joined sound. */
    static void build(List<Part> parts, int[] wh, Path dst, Map<String, Object> audio) { build(parts, wh, dst, audio, null); }
    /** onTime: told how many seconds of the finished video are made so far, as ffmpeg goes (for a progress bar). */
    static void build(List<Part> parts, int[] wh, Path dst, Map<String, Object> audio, java.util.function.DoubleConsumer onTime) {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        for (Part p : parts) cmd.addAll(List.of("-i", p.src().toString()));
        StringBuilder f = new StringBuilder();
        int extra = parts.size();
        List<String> silent = new ArrayList<>();   // extra inputs (silence for clips without sound, watermark pictures), in order
        List<Path> temp = new ArrayList<>();
        AddOns.Watermarks marks = AddOns.watermarks();   // without it a build is made without them (and says so)
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            double full = fullLength(p);
            double s0 = Math.min(p.start(), Math.max(0, full - 0.3)), s1 = p.end(full), sp = p.speed();
            double d = p.length(full);   // its length in the finished video
            // the clip's edit (trim, cuts from the middle, speed) first, then crop and fit
            String keepExpr = null;
            if (p.hasCuts()) {
                StringBuilder ke = new StringBuilder();
                for (double[] k : p.keep(full)) ke.append(ke.length() > 0 ? "+" : "").append(String.format(Locale.ROOT, "between(t,%.3f,%.3f)", k[0], k[1]));
                keepExpr = ke.toString();
            }
            String cut = keepExpr == null ? String.format(Locale.ROOT, "trim=start=%.3f:end=%.3f,setpts=(PTS-STARTPTS)/%.4f,", s0, s1, sp)
                    : String.format(Locale.ROOT, "fps=30,select='%s',setpts=N/30/TB/%.4f,", keepExpr, sp);
            if (p.brand() == null || p.brand().isEmpty() || marks == null) f.append('[').append(i).append(":v:0]").append(cut).append(Media.cropFilter(p.crop(), wh)).append(",setpts=PTS-STARTPTS[v").append(i).append("];");
            else {   // crop and fit, then stamp the owner's watermarks on the finished picture (the watermarks add-on)
                f.append('[').append(i).append(":v:0]").append(cut).append(Media.cropFilter(p.crop(), wh)).append(",setpts=PTS-STARTPTS[c").append(i).append("];");
                List<String> pic = new ArrayList<>();
                try { f.append(marks.filter(p.brand(), wh, "[c" + i + "]", "[v" + i + "]", pic, extra, temp)).append(';'); }
                catch (IOException e) { throw new UncheckedIOException(e); }
                silent.addAll(pic);
                extra += java.util.Collections.frequency(pic, "-i");
            }
            String a;
            if (Media.hasAudio(p.src()) && !p.mute())
                a = keepExpr == null
                        ? String.format(Locale.ROOT, "[%d:a:0]atrim=start=%.3f:end=%.3f,asetpts=PTS-STARTPTS%s,", i, s0, s1, sp == 1 ? "" : String.format(Locale.ROOT, ",atempo=%.4f", sp))
                        : String.format(Locale.ROOT, "[%d:a:0]aselect='%s',asetpts=N/SR/TB%s,", i, keepExpr, sp == 1 ? "" : String.format(Locale.ROOT, ",atempo=%.4f", sp));
            else {
                silent.addAll(List.of("-f", "lavfi", "-t", String.format(Locale.ROOT, "%.3f", d), "-i", "anullsrc=r=44100:cl=stereo"));
                a = "[" + (extra++) + ":a:0]";
            }
            f.append(a).append(String.format(Locale.ROOT, "aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,apad,atrim=end=%.3f,asetpts=PTS-STARTPTS[a%d];", d, i));
        }
        for (int i = 0; i < parts.size(); i++) f.append("[v").append(i).append("][a").append(i).append(']');
        f.append("concat=n=").append(parts.size()).append(":v=1:a=1[v][a]");
        double total = 0;
        for (Part p : parts) total += p.length(fullLength(p));   // (review 2026-12-11 #8) the same length each clip is cut to, not 1 s for an unrecorded one
        String mix = AudioMix.mix(audio, total, silent, extra);
        if (mix != null) f.append(';').append(mix);
        cmd.addAll(silent);
        cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-map", mix != null ? "[aout]" : "[a]"));
        cmd.addAll(Media.encode());
        if (onTime != null) cmd.addAll(List.of("-progress", "pipe:1", "-nostats"));
        cmd.add(dst.toString());
        try { Files.createDirectories(dst.getParent()); } catch (IOException e) { throw new UncheckedIOException(e); }
        Util.Run run = onTime == null ? Util.run(cmd, null) : Util.runLines(cmd, (line) -> {
            if (line.startsWith("out_time_us=")) { long us = Long.parseLong(line.substring(12).strip()); if (us >= 0) onTime.accept(us / 1e6); }
        });
        for (Path t : temp) Util.deleteQuietly(t);   // temp files
        if (run.code() != 0) throw new IllegalStateException(Util.withToolAdvice(run.err().isEmpty() ? "ffmpeg failed" : Util.tail(run.err(), 500)));
    }
}
