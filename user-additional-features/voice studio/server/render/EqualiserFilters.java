package pixelstudios.addons.voicestudio.render;

import pixelstudios.addons.voicestudio.validation.ReadyEqualisers;
import pixelstudios.addons.voicestudio.api.Equalisers;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.EqualiserDao;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.validation.EqualiserValidator;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-18) An equaliser as ffmpeg filters, matched to the browser's own filters the page plays it with: a bell is
 * ffmpeg's equalizer (the same q), a shelf its bass or treble (slope 1, as the browser's shelves), a notch its
 * bandreject, and a cut its two-pole highpass or lowpass (twice for 24 dB an octave). The text holds only
 * a-z, 0-9 and = : . , _ | - (the studio's audio mix checks that before using it).
 */
public final class EqualiserFilters {
    private EqualiserFilters() {}

    /** (2026-12-18) Auto-ducking: the music (first input) lowered while the voice (second input) speaks, coming down in
     *  20 ms and back up over 0.4 s. (2026-12-21, a real run on the owner's Mac) the threshold is low (-40 dB) so the studio's
     *  quiet voices (local voice models give about -27 dB, -22 dB at a raised voice volume) still lower the music by 10 dB or
     *  more: at 0.04 (-28 dB) they lowered it by only 1-5 dB, short of the video checks' "8 dB or more under the voice". */
    public static final String DUCKING = "sidechaincompress=threshold=0.01:ratio=4:attack=20:release=400";

    /** The equaliser a plan or a request names: a ready-made one's id, one of the owner's, or {bands, gain} itself. */
    public static Map<String, Object> find(Object v) {
        if (v instanceof String id) {
            Map<String, Object> e = byId(id);
            if (e == null) throw new IllegalArgumentException("There's no equaliser " + id + ".");
            return EqualiserValidator.eq(e);
        }
        return EqualiserValidator.eq(v);
    }

    /** A ready-made equaliser or one of the owner's, by id, or null. */
    public static Map<String, Object> byId(String id) {
        if (ReadyEqualisers.all().containsKey(id)) return ReadyEqualisers.all().get(id);
        if (!EqualiserValidator.isOwnId(id)) return null;
        synchronized (Store.LOCK) { return EqualiserDao.list().stream().filter(e -> Util.str(e, Keys.ID).equals(id)).findFirst().orElse(null); }
    }

    /** The filters of the equaliser with this id, or null (off, flat, not found, or a kept one that's no longer right). */
    public static String forId(String id) {
        if (id == null || id.isEmpty() || id.equals("off")) return null;
        Map<String, Object> e = byId(id);
        if (e == null) return null;
        try { String t = text(EqualiserValidator.eq(e)); return t.isEmpty() ? null : t; }
        catch (IllegalArgumentException bad) { return null; }
    }

    /** A checked equaliser's filters joined by commas ("" when it changes nothing). */
    public static String text(Map<String, Object> eq) {
        List<String> f = new ArrayList<>();
        for (Map<String, Object> b : Util.maps(eq.get(VoiceStudioKeys.BANDS))) {
            if (Boolean.FALSE.equals(b.get(Keys.ON))) continue;
            double freq = Util.num(b, VoiceStudioKeys.FREQ), gain = Util.num(b, VoiceStudioKeys.GAIN), q = Util.num(b, Keys.Q);
            switch (Util.str(b, Keys.TYPE)) {
                case "low_cut", "high_cut" -> {
                    String one = (Util.str(b, Keys.TYPE).equals("low_cut") ? "highpass" : "lowpass") + "=f=" + n(freq) + ":poles=2";
                    f.add(one);
                    if (Util.num(b, VoiceStudioKeys.SLOPE) == 24) f.add(one);
                }
                case "low_shelf" -> { if (gain != 0) f.add("bass=g=" + n(gain) + ":f=" + n(freq) + ":t=s:w=1"); }
                case "high_shelf" -> { if (gain != 0) f.add("treble=g=" + n(gain) + ":f=" + n(freq) + ":t=s:w=1"); }
                case "bell" -> { if (gain != 0) f.add("equalizer=f=" + n(freq) + ":t=q:w=" + n(q) + ":g=" + n(gain)); }
                case "notch" -> f.add("bandreject=f=" + n(freq) + ":t=q:w=" + n(q));
                default -> { }
            }
        }
        double out = Util.num(eq, VoiceStudioKeys.GAIN);
        if (out != 0) f.add("volume=" + n(Math.pow(10, out / 20)));   // (a factor: the text stays lower-case)
        return String.join(",", f);
    }

    private static String n(double v) {
        String s = String.format(Locale.ROOT, "%.4f", v);
        return s.contains(".") ? s.replaceFirst("0+$", "").replaceFirst("\\.$", "") : s;
    }

    /**
     * An audio file through the equaliser into a new WAV in the studio's working folder: 48 kHz, its own channels (one or
     * two), a limiter at -1 dB last. From "from" seconds, at most "length" seconds (0: to its end).
     */
    public static Path render(Path in, String filters, double from, double length) throws IOException, InterruptedException {
        Files.createDirectories(StudioFiles.dir());
        Path out = StudioFiles.dir().resolve("render-" + Util.hex(6) + ".wav");
        List<String> args = new ArrayList<>(List.of("-i", in.toString(), "-vn"));
        String trim = from > 0 || length > 0 ? "atrim=start=" + n(from) + (length > 0 ? ":duration=" + n(length) : "") + ",asetpts=PTS-STARTPTS," : "";
        args.addAll(List.of("-af", trim + "aresample=48000" + (filters.isEmpty() ? "" : "," + filters) + ",alimiter=limit=0.891:level=false",
                "-ac", String.valueOf(Math.min(2, Math.max(1, channels(in)))), "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
        Ffmpeg.run(args);
        return out;
    }

    /** The same, brought back to how loud it was before the equaliser, so the two can be compared by ear. */
    public static Path renderAsLoud(Path in, String filters, double from, double length) throws IOException, InterruptedException {
        double was = loud(render(in, "", from, length)), now = loud(render(in, filters, from, length));
        double by = was <= 0 || now <= 0 ? 1 : Math.max(0.25, Math.min(4, was / now));
        return render(in, filters + (filters.isEmpty() ? "" : ",") + "volume=" + n(by), from, length);
    }

    private static double loud(Path f) throws IOException, InterruptedException {
        float[] x = Ffmpeg.samples(List.of("-i", f.toString(), "-ac", "1"));
        double sum = 0;
        for (float v : x) sum += v * v;
        Files.deleteIfExists(f);   // (only measured)
        return Math.sqrt(sum / Math.max(1, x.length));
    }

    /** How many channels a file has (2 when it can't be told). */
    static int channels(Path f) {
        try { return Integer.parseInt(Probe.probe(f, "stream=channels", "a:0").strip().split("\\s+")[0]); } catch (NumberFormatException e) { return 2; }
    }
}
