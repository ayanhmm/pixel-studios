package pixelstudios.addons.filmeditor.export;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.store.Store;
import pixelstudios.videos.Media;
import pixelstudios.config.Config;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.RenderJob;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.validation.FilmDocumentCheck;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What an export has to render. */
public final class FilmExportJob {
    // ------------------------------------------------------------ export
    public static double speed(Map<String, Object> it) { double s = Util.num(it, Keys.SPEED); return s >= 0.25 && s <= 4 ? s : 1; }

    /** Its file, or null (a scene that's gone). Under the lock. */
    public static PieceSource resolve(Map<String, Object> doc, Map<String, Object> it, String space, Map<String, Path> sceneFiles) {
        Map<String, Object> src = Util.map(it.get(Keys.SRC));
        if (src.containsKey(Keys.SCENE)) { Path f = sceneFiles.get(Util.str(src, Keys.SCENE)); return f == null ? null : new PieceSource(f, false, true); }
        if (src.containsKey(Keys.AUDIO)) { Map<String, Object> a = Store.AUDIO.get(Util.str(src, Keys.AUDIO)); return a == null ? null : new PieceSource(Config.ud().resolve(Util.str(a, Keys.FILE)), false, true); }
        if (src.containsKey(Keys.IMAGE)) { Map<String, Object> a = Store.IMAGES.get(Util.str(src, Keys.IMAGE)); return a == null ? null : new PieceSource(Config.ud().resolve(Util.str(a, Keys.FILE)), true, false); }
        if (src.containsKey(Keys.VIDEO)) { Map<String, Object> a = Store.VIDEOS.get(Util.str(src, Keys.VIDEO)); return a == null ? null : new PieceSource(Config.ud().resolve(Util.str(a, Keys.FILE)), false, true); }
        if (src.containsKey(Keys.FRAME)) {   // (code review 2026-12-08 #49) only a still of its own folder (never a path elsewhere)
            String v = Util.str(src, Keys.FRAME);
            return v.matches("fr-[0-9a-f]{8}\\.png") ? new PieceSource(FilmDao.frames(space).resolve(v), true, false) : null;
        }
        Map<String, Object> m = FilmDocumentCheck.mediaOf(doc, Util.str(src, Keys.MEDIA));
        if (m.isEmpty()) return null;
        return new PieceSource(FilmDao.media(space).resolve(Util.str(m, Keys.FILE)), "image".equals(Util.str(m, Keys.KIND)), !"image".equals(Util.str(m, Keys.KIND)));
    }

    /** Every piece's file, by its id (pieces whose source is gone are left out). Under the lock. */
    public static Map<String, PieceSource> sources(Map<String, Object> doc, String space, Map<String, Path> sceneFiles) {
        Map<String, PieceSource> out = new LinkedHashMap<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) { PieceSource s = resolve(doc, it, space, sceneFiles); if (s != null && Files.isRegularFile(s.file())) out.put(Util.str(it, Keys.ID), s); }
        return out;
    }

    /** (code review 2026-12-08 #49) What an export leaves out because its file is gone (null when nothing is): said with
     *  the answer, not silently. */
    public static String leftOut(Map<String, Object> doc, Map<String, PieceSource> srcs) {
        List<String> gone = new ArrayList<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS)))
            if (!srcs.containsKey(Util.str(it, Keys.ID))) gone.add(Util.truthy(it, Keys.NAME) ? "“" + Util.str(it, Keys.NAME) + "”" : "a piece");
        if (gone.isEmpty()) return null;
        return "Left out " + gone.size() + (gone.size() == 1 ? " piece" : " pieces") + " whose file is gone: " + String.join(", ", gone.subList(0, Math.min(5, gone.size())))
                + (gone.size() > 5 ? " and " + (gone.size() - 5) + " more" : "") + ".";
    }

    public static String f3(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    /** The whole ffmpeg command for an edit list (video tracks drawn bottom first, every sound mixed in). */
    public static RenderJob job(Map<String, Object> doc, Map<String, PieceSource> srcs, Path dst) { return job(doc, srcs, dst, null); }

    /** What an equaliser's filters may hold (as the core's audio mix and AddOns.Equaliser promise). */
    private static final String EQ_TEXT = "[a-z0-9=:.,_|-]{1,2000}";

    /** …with the video's equaliser on the whole sound, before the levelling (2026-12-18: the video's own setting, as Compile
     *  puts it on; null or "" for none). */
    public static RenderJob job(Map<String, Object> doc, Map<String, PieceSource> srcs, Path dst, String equaliser) {
        String eq = equaliser != null && equaliser.matches(EQ_TEXT) ? equaliser + "," : "";
        int w = (int) Util.num(doc, Keys.W) / 2 * 2, h = (int) Util.num(doc, Keys.H) / 2 * 2;
        Map<String, Map<String, Object>> tracks = new LinkedHashMap<>();
        for (Map<String, Object> t : Util.maps(doc.get(Keys.TRACKS))) tracks.put(Util.str(t, Keys.ID), t);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) if (tracks.containsKey(Util.str(it, Keys.TRACK)) && srcs.containsKey(Util.str(it, Keys.ID))) items.add(it);
        double total = 0;
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(Util.str(it, Keys.TRACK));
            boolean counts = "video".equals(Util.str(t, Keys.KIND)) ? !Util.truthy(t, Keys.HIDE) : !Util.truthy(t, Keys.MUTE);
            if (counts) total = Math.max(total, Util.num(it, Keys.AT) + Util.num(it, FilmEditorKeys.LEN));
        }
        if (total < 0.1) throw new IllegalArgumentException("There's nothing on the timeline to export.");
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        StringBuilder f = new StringBuilder();
        f.append(String.format(Locale.ROOT, "color=c=black:s=%dx%d:r=30:d=%s,format=yuva420p[b0];", w, h, f3(total)));
        int in = 0, b = 0;
        List<String> sounds = new ArrayList<>(), ducked = new ArrayList<>();
        List<Path> temps = new ArrayList<>();
        // video tracks bottom first (the list is top to bottom), each one's pieces by when they start
        List<Map<String, Object>> order = new ArrayList<>(tracks.values());
        java.util.Collections.reverse(order);
        for (Map<String, Object> t : order) {
            if (!"video".equals(Util.str(t, Keys.KIND))) continue;
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (Util.str(it, Keys.TRACK).equals(Util.str(t, Keys.ID))) on.add(it);
            on.sort((x, y) -> Double.compare(Util.num(x, Keys.AT), Util.num(y, Keys.AT)));
            for (Map<String, Object> it : on) {
                PieceSource s = srcs.get(Util.str(it, Keys.ID));
                double at = Util.num(it, Keys.AT), len = Util.num(it, FilmEditorKeys.LEN), sp = speed(it);
                if (at >= total) continue;
                len = Math.min(len, total - at);
                if (Util.truthy(t, Keys.HIDE)) continue;   // (2026-12-08) 👁 hidden: left out, as the page plays it (it was drawn before)
                int mi = in++;   // its input
                if (s.picture()) cmd.addAll(List.of("-loop", "1", "-framerate", "30", "-t", f3(len + 0.1), "-i", s.file().toString()));
                else cmd.addAll(List.of("-i", s.file().toString()));
                double fi = Math.min(Util.num(it, Keys.FADE_IN), len / 2), fo = Math.min(Util.num(it, Keys.FADE_OUT), len / 2);
                String fades = (fi > 0 ? ",fade=t=in:st=0:d=" + f3(fi) + ":alpha=1" : "") + (fo > 0 ? ",fade=t=out:st=" + f3(len - fo) + ":d=" + f3(fo) + ":alpha=1" : "");
                String cut = s.picture() ? "fps=30,trim=duration=" + f3(len) + ",setpts=PTS-STARTPTS"
                        : "trim=start=" + f3(Util.num(it, FilmEditorKeys.IN)) + ":duration=" + f3(len * sp) + ",setpts=(PTS-STARTPTS)/" + String.format(Locale.ROOT, "%.4f", sp) + ",fps=30";
                FilmPlacement.Geo g = FilmPlacement.placed(it) ? FilmPlacement.geo(it, w, h, Media.shownDims(s.file())) : null;
                if (g == null) {   // the whole frame, as before 2026-12-08
                    String fit = "fill".equals(Util.str(it, Keys.FIT))
                            ? String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=increase,crop=%d:%d,setsar=1,format=yuva420p", w, h, w, h)
                            : String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=decrease,setsar=1,format=yuva420p,pad=%d:%d:(ow-iw)/2:(oh-ih)/2:color=black@0", w, h, w, h);
                    f.append('[').append(mi).append(":v:0]").append(cut).append(',').append(fit).append(fades).append(FilmPlacement.see(t)).append(",setpts=PTS+").append(f3(at)).append("/TB[p").append(mi).append("];");
                    f.append("[b").append(b).append("][p").append(mi).append(String.format(Locale.ROOT, "]overlay=eof_action=pass:enable='between(t,%s,%s)'[b%d];", f3(at), f3(at + len), b + 1));
                } else {   // (2026-12-08, owner) placed and sized on the frame, its edges cropped, in a shape
                    Path mask = FilmPlacement.mask(g, Util.str(it, Keys.SHAPE), it.get(FilmEditorKeys.ROUND) == null ? 0.12 : Util.num(it, FilmEditorKeys.ROUND), dst.getParent());   // (code review 2026-12-08 #17) 0 % is square, as in the preview
                    f.append('[').append(mi).append(":v:0]").append(cut).append(',').append(g.chain()).append(",format=yuva420p");
                    if (mask != null) {
                        temps.add(mask);
                        int ki = in++;
                        cmd.addAll(List.of("-loop", "1", "-framerate", "30", "-t", f3(len + 0.1), "-i", mask.toString()));
                        f.append("[c").append(mi).append("];[").append(ki).append(String.format(Locale.ROOT, ":v:0]format=gray,scale=%d:%d,fps=30,trim=duration=%s,setpts=PTS-STARTPTS[k%d];[c%d][k%d]alphamerge", g.rw(), g.rh(), f3(len), mi, mi, mi));
                    }
                    f.append(fades).append(FilmPlacement.see(t)).append(",setpts=PTS+").append(f3(at)).append("/TB[p").append(mi).append("];");
                    f.append("[b").append(b).append("][p").append(mi).append(String.format(Locale.ROOT, "]overlay=x=%d:y=%d:eof_action=pass:enable='between(t,%s,%s)'[b%d];", g.rx(), g.ry(), f3(at), f3(at + len), b + 1));
                }
                b++;
                if (!s.picture() && s.sound() && !Util.truthy(it, Keys.MUTE) && !Util.truthy(t, Keys.MUTE) && Media.hasAudio(s.file())) sounds.add(FilmPlacement.soundChain(f, mi, it, len, sp, FilmPlacement.trackVol(t)));   // its own sound
            }
        }
        f.append("[b").append(b).append("]format=yuv420p[v];");
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(Util.str(it, Keys.TRACK));
            if (!"audio".equals(Util.str(t, Keys.KIND)) || Util.truthy(t, Keys.MUTE)) continue;
            PieceSource s = srcs.get(Util.str(it, Keys.ID));
            double at = Util.num(it, Keys.AT), len = Math.min(Util.num(it, FilmEditorKeys.LEN), total - at), sp = speed(it);
            if (len < 0.04 || s.picture() || !Media.hasAudio(s.file())) continue;
            if (Util.truthy(it, Keys.LOOP)) cmd.addAll(List.of("-stream_loop", "-1"));
            cmd.addAll(List.of("-i", s.file().toString()));
            (Util.truthy(t, FilmEditorKeys.DUCK) ? ducked : sounds).add(FilmPlacement.soundChain(f, in, it, len, sp, FilmPlacement.trackVol(t)));
            in++;
        }
        f.append("anullsrc=r=44100:cl=stereo,atrim=duration=").append(f3(total)).append("[s0];");
        StringBuilder mix = new StringBuilder("[s0]");
        for (String s : sounds) mix.append(s);
        f.append(mix).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0[m];", sounds.size() + 1));
        String main = "[m]";
        if (!ducked.isEmpty()) {   // ducked tracks (music) go quieter while anything else sounds
            f.append("anullsrc=r=44100:cl=stereo,atrim=duration=").append(f3(total)).append("[s1];[s1]");
            for (String s : ducked) f.append(s);
            f.append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0[dk];", ducked.size() + 1));
            f.append("[m]asplit=2[m1][m2];[dk][m1]sidechaincompress=threshold=0.04:ratio=8:attack=20:release=400[dkd];[m2][dkd]amix=inputs=2:duration=first:normalize=0[md];");
            main = "[md]";
        }
        String level = "normal".equals(Util.str(doc, Keys.LOUDNESS)) ? "loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100," : "";
        double ef = Math.min(doc.get(FilmEditorKeys.END_FADE) == null ? 1 : Util.num(doc, FilmEditorKeys.END_FADE), total / 2);
        f.append(main).append(eq).append(level).append("alimiter=limit=0.891:level=false").append(ef > 0 ? ",afade=t=out:st=" + f3(total - ef) + ":d=" + f3(ef) : "").append("[aout]");
        cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-map", "[aout]", "-t", f3(total), "-r", "30"));
        cmd.addAll(Media.encode());
        cmd.addAll(List.of("-progress", "pipe:1", "-nostats", dst.toString()));
        return new RenderJob(cmd, total, temps);
    }
}
