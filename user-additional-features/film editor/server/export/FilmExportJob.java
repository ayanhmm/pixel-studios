package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What an export has to render. */
final class FilmExportJob {
    // ------------------------------------------------------------ export
    /** A piece's source, worked out: its file, and what it is. */
    record Src(Path file, boolean picture, boolean sound) {}

    static double speed(Map<String, Object> it) { double s = U.num(it, "speed"); return s >= 0.25 && s <= 4 ? s : 1; }

    /** Its file, or null (a scene that's gone). Under the lock. */
    static Src resolve(Map<String, Object> doc, Map<String, Object> it, String space, Map<String, Path> sceneFiles) {
        Map<String, Object> src = U.map(it.get("src"));
        if (src.containsKey("scene")) { Path f = sceneFiles.get(U.str(src, "scene")); return f == null ? null : new Src(f, false, true); }
        if (src.containsKey("audio")) { Map<String, Object> a = Store.AUDIO.get(U.str(src, "audio")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), false, true); }
        if (src.containsKey("image")) { Map<String, Object> a = Store.IMAGES.get(U.str(src, "image")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), true, false); }
        if (src.containsKey("video")) { Map<String, Object> a = Store.VIDEOS.get(U.str(src, "video")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), false, true); }
        if (src.containsKey("frame")) {   // (code review 2026-12-08 #49) only a still of its own folder (never a path elsewhere)
            String v = U.str(src, "frame");
            return v.matches("fr-[0-9a-f]{8}\\.png") ? new Src(FilmEditor.space(space).resolve("frames").resolve(v), true, false) : null;
        }
        Map<String, Object> m = FilmDocCheck.mediaOf(doc, U.str(src, "media"));
        if (m.isEmpty()) return null;
        return new Src(FilmEditor.space(space).resolve("media").resolve(U.str(m, "file")), "image".equals(U.str(m, "kind")), !"image".equals(U.str(m, "kind")));
    }

    /** What ffmpeg is given. */
    record Job(List<String> cmd, double total, List<Path> temps) {}

    /** Every piece's file, by its id (pieces whose source is gone are left out). Under the lock. */
    static Map<String, Src> sources(Map<String, Object> doc, String space, Map<String, Path> sceneFiles) {
        Map<String, Src> out = new LinkedHashMap<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) { Src s = resolve(doc, it, space, sceneFiles); if (s != null && Files.isRegularFile(s.file())) out.put(U.str(it, "id"), s); }
        return out;
    }

    /** (code review 2026-12-08 #49) What an export leaves out because its file is gone (null when nothing is): said with
     *  the answer, not silently. */
    static String leftOut(Map<String, Object> doc, Map<String, Src> srcs) {
        List<String> gone = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items")))
            if (!srcs.containsKey(U.str(it, "id"))) gone.add(U.truthy(it, "name") ? "“" + U.str(it, "name") + "”" : "a piece");
        if (gone.isEmpty()) return null;
        return "Left out " + gone.size() + (gone.size() == 1 ? " piece" : " pieces") + " whose file is gone: " + String.join(", ", gone.subList(0, Math.min(5, gone.size())))
                + (gone.size() > 5 ? " and " + (gone.size() - 5) + " more" : "") + ".";
    }

    static String f3(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    /** The whole ffmpeg command for an edit list (video tracks drawn bottom first, every sound mixed in). */
    static Job job(Map<String, Object> doc, Map<String, Src> srcs, Path dst) {
        int w = (int) U.num(doc, "w") / 2 * 2, h = (int) U.num(doc, "h") / 2 * 2;
        Map<String, Map<String, Object>> tracks = new LinkedHashMap<>();
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) tracks.put(U.str(t, "id"), t);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) if (tracks.containsKey(U.str(it, "track")) && srcs.containsKey(U.str(it, "id"))) items.add(it);
        double total = 0;
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(U.str(it, "track"));
            boolean counts = "video".equals(U.str(t, "kind")) ? !U.truthy(t, "hide") : !U.truthy(t, "mute");
            if (counts) total = Math.max(total, U.num(it, "at") + U.num(it, "len"));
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
            if (!"video".equals(U.str(t, "kind"))) continue;
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (U.str(it, "track").equals(U.str(t, "id"))) on.add(it);
            on.sort((x, y) -> Double.compare(U.num(x, "at"), U.num(y, "at")));
            for (Map<String, Object> it : on) {
                Src s = srcs.get(U.str(it, "id"));
                double at = U.num(it, "at"), len = U.num(it, "len"), sp = speed(it);
                if (at >= total) continue;
                len = Math.min(len, total - at);
                if (U.truthy(t, "hide")) continue;   // (2026-12-08) 👁 hidden: left out, as the page plays it (it was drawn before)
                int mi = in++;   // its input
                if (s.picture()) cmd.addAll(List.of("-loop", "1", "-framerate", "30", "-t", f3(len + 0.1), "-i", s.file().toString()));
                else cmd.addAll(List.of("-i", s.file().toString()));
                double fi = Math.min(U.num(it, "fade_in"), len / 2), fo = Math.min(U.num(it, "fade_out"), len / 2);
                String fades = (fi > 0 ? ",fade=t=in:st=0:d=" + f3(fi) + ":alpha=1" : "") + (fo > 0 ? ",fade=t=out:st=" + f3(len - fo) + ":d=" + f3(fo) + ":alpha=1" : "");
                String cut = s.picture() ? "fps=30,trim=duration=" + f3(len) + ",setpts=PTS-STARTPTS"
                        : "trim=start=" + f3(U.num(it, "in")) + ":duration=" + f3(len * sp) + ",setpts=(PTS-STARTPTS)/" + String.format(Locale.ROOT, "%.4f", sp) + ",fps=30";
                FilmPlacement.Geo g = FilmPlacement.placed(it) ? FilmPlacement.geo(it, w, h, Media.shownDims(s.file())) : null;
                if (g == null) {   // the whole frame, as before 2026-12-08
                    String fit = "fill".equals(U.str(it, "fit"))
                            ? String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=increase,crop=%d:%d,setsar=1,format=yuva420p", w, h, w, h)
                            : String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=decrease,setsar=1,format=yuva420p,pad=%d:%d:(ow-iw)/2:(oh-ih)/2:color=black@0", w, h, w, h);
                    f.append('[').append(mi).append(":v:0]").append(cut).append(',').append(fit).append(fades).append(FilmPlacement.see(t)).append(",setpts=PTS+").append(f3(at)).append("/TB[p").append(mi).append("];");
                    f.append("[b").append(b).append("][p").append(mi).append(String.format(Locale.ROOT, "]overlay=eof_action=pass:enable='between(t,%s,%s)'[b%d];", f3(at), f3(at + len), b + 1));
                } else {   // (2026-12-08, Ayan) placed and sized on the frame, its edges cropped, in a shape
                    Path mask = FilmPlacement.mask(g, U.str(it, "shape"), it.get("round") == null ? 0.12 : U.num(it, "round"), dst.getParent());   // (code review 2026-12-08 #17) 0 % is square, as in the preview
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
                if (!s.picture() && s.sound() && !U.truthy(it, "mute") && !U.truthy(t, "mute") && Media.hasAudio(s.file())) sounds.add(FilmPlacement.soundChain(f, mi, it, len, sp, FilmPlacement.trackVol(t)));   // its own sound
            }
        }
        f.append("[b").append(b).append("]format=yuv420p[v];");
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(U.str(it, "track"));
            if (!"audio".equals(U.str(t, "kind")) || U.truthy(t, "mute")) continue;
            Src s = srcs.get(U.str(it, "id"));
            double at = U.num(it, "at"), len = Math.min(U.num(it, "len"), total - at), sp = speed(it);
            if (len < 0.04 || s.picture() || !Media.hasAudio(s.file())) continue;
            if (U.truthy(it, "loop")) cmd.addAll(List.of("-stream_loop", "-1"));
            cmd.addAll(List.of("-i", s.file().toString()));
            (U.truthy(t, "duck") ? ducked : sounds).add(FilmPlacement.soundChain(f, in, it, len, sp, FilmPlacement.trackVol(t)));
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
        String level = "normal".equals(U.str(doc, "loudness")) ? "loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100," : "";
        double ef = Math.min(doc.get("end_fade") == null ? 1 : U.num(doc, "end_fade"), total / 2);
        f.append(main).append(level).append("alimiter=limit=0.891:level=false").append(ef > 0 ? ",afade=t=out:st=" + f3(total - ef) + ":d=" + f3(ef) : "").append("[aout]");
        cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-map", "[aout]", "-t", f3(total), "-r", "30"));
        cmd.addAll(Media.encode());
        cmd.addAll(List.of("-progress", "pipe:1", "-nostats", dst.toString()));
        return new Job(cmd, total, temps);
    }
}
