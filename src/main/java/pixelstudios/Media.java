package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Taking a video file into a clip, and making the finished video with ffmpeg. Clips are kept only as they were downloaded:
 * the crop (watermark cut, shape) is applied when the video is built, in one pass straight from the originals, so no
 * cropped copy of a clip is ever saved. Only the finished video (and its other formats) and copies you export are files.
 */
final class Media {
    private Media() {}

    // ------------------------------------------------------------ ffprobe
    static String probe(Path p, String entries, String stream) {
        List<String> cmd = new ArrayList<>(List.of("ffprobe", "-v", "error"));
        if (stream != null) cmd.addAll(List.of("-select_streams", stream));
        cmd.addAll(List.of("-show_entries", entries, "-of", "csv=p=0", p.toString()));
        return U.run(cmd, null).outText();
    }

    static boolean hasAudio(Path p) { return !probe(p, "stream=index", "a").isEmpty(); }

    static double duration(Path p) {
        try { return U.round3(Double.parseDouble(probe(p, "format=duration", null))); } catch (NumberFormatException e) { return 0.0; }
    }

    // ------------------------------------------------------------ ffmpeg
    /** The crop that applies to a clip: its own, else its video's ("the same size for every clip"), else the project's. */
    static Map<String, Object> crop(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        if (clip != null && U.truthy(clip, "crop")) return U.map(clip.get("crop"));
        if (reel != null && U.truthy(reel, "crop")) return U.map(reel.get("crop"));
        return U.map(project == null ? null : project.get("crop"));
    }

    /** Quoted for an ffmpeg filter option: '…' keeps spaces and colons; a ' inside is closed, escaped and reopened. */
    static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static String cropFilter(Map<String, Object> crop, int[] wh) {
        double t = U.num(crop, "top"), b = U.num(crop, "bottom"), l = U.num(crop, "left"), r = U.num(crop, "right");
        return String.format(Locale.ROOT, "crop=iw*%.4f:ih*%.4f:iw*%.4f:ih*%.4f,", (100 - l - r) / 100, (100 - t - b) / 100, l / 100, t / 100)
                + "scale=" + wh[0] + ":" + wh[1] + ":force_original_aspect_ratio=increase,crop=" + wh[0] + ":" + wh[1]
                + ",setsar=1,fps=30,format=yuv420p";
    }

    /** One encoding that suits both platforms: MP4 with the index at the front and no edit lists, H.264 4:2:0 progressive
     *  closed-GOP at most 20 Mbps, 30 fps, AAC stereo 44.1 kHz (Instagram Reels spec; YouTube accepts it too). */
    static List<String> encode() {
        return List.of("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-maxrate", "20M", "-bufsize", "40M",
                "-c:a", "aac", "-b:a", "128k", "-ar", "44100", "-ac", "2", "-movflags", "+faststart", "-use_editlist", "0",
                "-threads", String.valueOf((long) U.num(StoreLoader.loadSettings(), "ffmpeg_threads")));
    }

    /** Cut the watermark strip and fit the clip to the project's shape (1080x1920 or 1920x1080). */
    static void processClip(Path src, Path dst, Map<String, Object> crop, String fmt) { processClip(src, dst, crop, Model.SIZES.get(fmt)); }

    static void processClip(Path src, Path dst, Map<String, Object> crop, int[] wh) {
        boolean audio = hasAudio(src);
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString()));
        if (!audio) cmd.addAll(List.of("-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo"));
        cmd.addAll(List.of("-vf", cropFilter(crop, wh), "-map", "0:v:0"));
        cmd.addAll(audio ? List.of("-map", "0:a:0") : List.of("-map", "1:a:0", "-shortest"));
        cmd.addAll(encode());
        cmd.add(dst.toString());
        try { Files.createDirectories(dst.getParent()); } catch (IOException e) { throw new UncheckedIOException(e); }
        U.Run r = U.run(cmd, null);
        if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 500));
    }

    /** The export speeds (2026-12-01): a copy can be saved faster or slower, any speed 0.25–3 (the page's slider, in
     *  steps of 0.05), its sound with it (pitch kept). */
    static boolean exportSpeedOk(double s) { return s >= 0.25 - 1e-9 && s <= 3 + 1e-9; }

    /** Writes src played sp times as fast to dst: frames sooner (still 30 fps), sound by atempo (at most 2 a step). */
    static void speedUp(Path src, Path dst, double sp) {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(),
                "-vf", String.format(Locale.ROOT, "setpts=PTS/%.4f,fps=30", sp), "-map", "0:v:0"));
        if (hasAudio(src)) {
            List<String> at = new ArrayList<>();
            double left = sp;
            while (left > 2 + 1e-9) { at.add("atempo=2"); left /= 2; }
            while (left < 0.5 - 1e-9) { at.add("atempo=0.5"); left /= 0.5; }   // slower than half: in steps
            at.add(String.format(Locale.ROOT, "atempo=%.4f", left));
            cmd.addAll(List.of("-map", "0:a:0", "-af", String.join(",", at)));
        }
        cmd.addAll(encode());
        cmd.add(dst.toString());
        U.Run r = U.run(cmd, null);
        if (r.code() != 0) { U.deleteQuietly(dst); throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 500)); }
    }

    /** Join clips, re-encoded (not stream-copied) so the video has an even 30 fps and audio exactly in step. */
    /** One clip for {@link #build}: its original file, the crop to cut, and its length. */
    record Part(Path src, Map<String, Object> crop, double duration, List<Map<String, Object>> brand, Map<String, Object> edit) {
        /** Where the clip starts and ends (seconds into the original), and how fast it plays. */
        double start() { return Math.max(0, U.num(edit, "start")); }
        double end(double full) { double e = U.num(edit, "end"); return e > start() + 0.1 && e < full ? e : full; }
        double speed() { double s = U.num(edit, "speed"); return s >= 0.5 && s <= 2 ? s : 1; }
        boolean mute() { return U.truthy(edit, "mute"); }
        /** The parts of the original that are kept: start to end, without the cuts. */
        List<double[]> keep(double full) {
            List<double[]> out = new ArrayList<>(List.of(new double[]{Math.min(start(), Math.max(0, full - 0.3)), end(full)}));
            for (Map<String, Object> c : U.maps(edit == null ? null : edit.get("cuts"))) {
                double a = U.num(c, "from"), b = U.num(c, "to");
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
        double length(double full) { double t = 0; for (double[] k : keep(full)) t += k[1] - k[0]; return Math.max(0.1, t / speed()); }
        boolean hasCuts() { return !U.maps(edit == null ? null : edit.get("cuts")).isEmpty(); }
    }

    /** Why a clip edit {start, end, speed, mute, skip} can't be used, or null. end 0 = to the end. */
    static String editError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "an edit must be an object";
        Map<String, Object> e = U.map(o);
        for (String k : List.of("start", "end", "speed")) if (e.get(k) != null && !(e.get(k) instanceof Number)) return k + " must be a number";
        if (U.num(e, "start") < 0 || U.num(e, "end") < 0) return "start and end can't be negative";
        if (U.num(e, "end") > 0 && U.num(e, "end") < U.num(e, "start") + 0.3) return "the end must be at least 0.3 s after the start";
        if (e.get("speed") != null && (U.num(e, "speed") < 0.5 || U.num(e, "speed") > 2)) return "speed must be 0.5 to 2";
        List<Map<String, Object>> cuts = U.maps(e.get("cuts"));
        if (cuts.size() > 20) return "at most 20 cuts";
        for (Map<String, Object> c : cuts)
            if (U.num(c, "from") < 0 || U.num(c, "to") < U.num(c, "from") + 0.1) return "each cut needs a start and an end at least 0.1 s later";
        return null;
    }

    /**
     * Crop every clip, fit it to the size, and join them, in one ffmpeg run from the originals. Each clip's audio is
     * evened out (44.1 kHz stereo) and padded or cut to its video's length, so sound stays in step; a clip without
     * sound gets silence.
     */
    static void build(List<Part> parts, int[] wh, Path dst) { build(parts, wh, dst, null); }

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
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, duration(p.src()));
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
            if (p.brand() == null || p.brand().isEmpty() || marks == null) f.append('[').append(i).append(":v:0]").append(cut).append(cropFilter(p.crop(), wh)).append(",setpts=PTS-STARTPTS[v").append(i).append("];");
            else {   // crop and fit, then stamp the owner's watermarks on the finished picture (the watermarks add-on)
                f.append('[').append(i).append(":v:0]").append(cut).append(cropFilter(p.crop(), wh)).append(",setpts=PTS-STARTPTS[c").append(i).append("];");
                List<String> pic = new ArrayList<>();
                try { f.append(marks.filter(p.brand(), wh, "[c" + i + "]", "[v" + i + "]", pic, extra, temp)).append(';'); }
                catch (IOException e) { throw new UncheckedIOException(e); }
                silent.addAll(pic);
                extra += java.util.Collections.frequency(pic, "-i");
            }
            String a;
            if (hasAudio(p.src()) && !p.mute())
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
        for (Part p : parts) total += p.length(p.duration() > 0 ? p.duration() : 1);
        String mix = AudioMix.mix(audio, total, silent, extra);
        if (mix != null) f.append(';').append(mix);
        cmd.addAll(silent);
        cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-map", mix != null ? "[aout]" : "[a]"));
        cmd.addAll(encode());
        if (onTime != null) cmd.addAll(List.of("-progress", "pipe:1", "-nostats"));
        cmd.add(dst.toString());
        try { Files.createDirectories(dst.getParent()); } catch (IOException e) { throw new UncheckedIOException(e); }
        U.Run run = onTime == null ? U.run(cmd, null) : U.runLines(cmd, (line) -> {
            if (line.startsWith("out_time_us=")) { long us = Long.parseLong(line.substring(12).strip()); if (us >= 0) onTime.accept(us / 1e6); }
        });
        for (Path t : temp) U.deleteQuietly(t);   // temp files
        if (run.code() != 0) throw new IllegalStateException(run.err().isEmpty() ? "ffmpeg failed" : U.tail(run.err(), 500));
    }

    /** Width and height of a video's first picture stream, or {0, 0}. */
    static int[] dims(Path p) {
        try {
            String[] wh = probe(p, "stream=width,height", "v:0").split("\\R")[0].split(",");
            return new int[]{Integer.parseInt(wh[0].strip()), Integer.parseInt(wh[1].strip())};
        } catch (RuntimeException e) { return new int[]{0, 0}; }
    }

    /** Width and height as the video is shown, after its rotation (a phone's portrait clip is stored 1920×1080 with a
     *  90° tag, and ffmpeg turns its frames): {0, 0} when it can't be read. Code review 2026-12-08 #18 (the film editor). */
    static int[] shownDims(Path p) {
        try {
            String[] bits = probe(p, "stream=width,height:stream_tags=rotate:stream_side_data=rotation", "v:0").strip().split("[,\\s]+");
            int w = Integer.parseInt(bits[0].strip()), h = Integer.parseInt(bits[1].strip());
            for (int i = 2; i < bits.length; i++)
                if (bits[i].matches("-?\\d+(\\.\\d+)?") && Math.abs(Math.round(Double.parseDouble(bits[i]))) % 180 == 90) return new int[]{h, w};
            return new int[]{w, h};
        } catch (RuntimeException e) { return new int[]{0, 0}; }
    }

    // ------------------------------------------------------------ clips
    /**
     * Store a video as this clip's original and crop it. Call under the lock. It's filed under a readable name:
     * user-data/downloads/&lt;site&gt;/&lt;reel folder&gt;/&lt;video title&gt; - clip &lt;n&gt;.&lt;ext&gt; (the site's own file name is kept in source_name).
     */
    static void attachFile(Map<String, Object> reel, Map<String, Object> clip, Path src, boolean move) throws IOException {
        Path destDir = Store.downloadsDir(reel);
        Files.createDirectories(destDir);
        String base = U.truthy(clip, "source_name") ? U.str(clip, "source_name") : src.getFileName().toString();
        String name = base.replaceAll("[^\\p{L}\\p{M}\\p{N}_.\\- ]+", "_");   // \p{M}: Devanagari vowel signs stay (code review 2026-12-02 #33)
        if (name.length() > 80) name = U.head(name, 80);
        // (code review 2026-12-02 #8) the new video is brought in first (a failed copy loses nothing), then a video it
        // replaces goes to Recently deleted instead of being deleted for good
        Path incoming = destDir.resolve(".incoming-" + U.hex(6) + ".part");
        if (move) Files.move(src, incoming, StandardCopyOption.REPLACE_EXISTING);
        else Files.copy(src, incoming, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        if (U.truthy(clip, "original")) {   // a new video for this clip replaces its old one
            Path old = Config.UD.resolve(U.str(clip, "original"));
            if (Files.exists(old) && !old.toAbsolutePath().normalize().equals(src.toAbsolutePath().normalize()))
                Bin.put("file", "A replaced video of “" + U.str(reel, "title") + "”", List.of(old), U.obj("reel", U.str(reel, "id"), "clip", U.str(clip, "id")));
        }
        Path dest = destDir.resolve(readableName(reel, clip, name));
        for (int n = 2; Files.exists(dest); n++)   // another clip already has this name (clips were reordered): add a number
            dest = destDir.resolve(readableName(reel, clip, name).replaceFirst("(\\.[^.]*)?$", " (" + n + ")$1"));
        Files.move(incoming, dest);
        clip.put("original", Store.udRel(dest));
        clip.put("status", "processing");
        clip.put("error", "");
        clip.put("source_name", name);
        clip.remove("waiting_since");
        StoreSaves.saveClip(reel, clip);
        String rid = U.str(reel, "id"), cid = U.str(clip, "id");
        U.daemon(() -> processWorker(rid, cid));
    }

    /** "Snow leopard at dawn - clip 2.mp4": the video's title (made safe for a file name) and the clip's place in it. */
    static String readableName(Map<String, Object> reel, Map<String, Object> clip, String sourceName) {
        String title = U.str(reel, "title").replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").strip();
        if (title.startsWith(".")) title = title.substring(1).strip();
        if (title.length() > 60) title = U.head(title, 60).strip();
        if (title.isEmpty()) title = "Video";
        int pos = U.maps(reel.get("clips")).indexOf(clip) + 1;
        String ext = sourceName.contains(".") ? sourceName.substring(sourceName.lastIndexOf('.')).toLowerCase(java.util.Locale.ROOT) : ".mp4";
        if (!ext.matches("\\.[a-z0-9]{1,5}")) ext = ".mp4";
        return title + " - clip " + (pos > 0 ? pos : 1) + ext;
    }

    static void reprocess(Map<String, Object> reel, Map<String, Object> clip) {
        clip.put("status", "processing");
        StoreSaves.saveClip(reel, clip);
        String rid = U.str(reel, "id"), cid = U.str(clip, "id");
        U.daemon(() -> processWorker(rid, cid));
    }

    /** Clips whose video's length or size isn't known yet (older records): read them now. Call under the lock. */
    static void ensureProbed(Map<String, Object> reel) {
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            if (U.truthy(c, "original") && U.str(c, "status").equals("ready")
                    && (U.num(c, "duration") <= 0 || U.num(c, "width") <= 0 || U.num(U.map(c.get("edit")), "end") <= 0)) reprocess(reel, c);
    }

    /** A clip's video arrived: note its length and size. Nothing is cropped or copied here (that happens at Build). */
    private static void processWorker(String rid, String cid) {
        Map<String, Object> reel, clip;
        Path src;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Model.findClip(reel, cid);
            if (clip == null || !U.truthy(clip, "original")) return;
            src = Config.UD.resolve(U.str(clip, "original"));
        }
        double d = duration(src);
        int[] wh = dims(src);
        synchronized (Store.LOCK) {
            clip = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; deleted while it was read: nothing to save
            if (clip == null) return;
            reel = Store.REELS.get(rid);
            if (d <= 0 || wh[0] == 0) {
                clip.put("status", "error");
                clip.put("error", "This file couldn't be read as a video.");
            } else {
                double was = U.num(clip, "duration");   // the length of the video it replaces (0 for its first)
                clip.put("duration", d);
                // the site puts a mark at the start or end (a logo, an end card): trim it off by default; the owner can change it
                Map<String, Object> proj = Model.project(reel);
                String site = U.truthy(clip, "source_site") ? U.str(clip, "source_site") : U.str(proj, "site");
                // the parts with a mark (an intro logo, an end card, a flash in the middle): the project's, set from its site
                List<Object> times = site.equals(U.str(proj, "site")) ? Config.projectTimes(proj) : Config.siteTimes(site);
                Map<String, Object> e = U.map(clip.get("edit"));
                if (!clip.containsKey("edit") && !times.isEmpty()) {
                    double st = 0, en = d;
                    List<Object> cuts = new ArrayList<>();
                    for (Object o : times) {
                        Map<String, Object> t = U.map(o);
                        double a = U.truthy(t, "end") ? d - U.num(t, "from") : U.num(t, "from"), b = U.truthy(t, "end") ? d - U.num(t, "to") : U.num(t, "to");
                        a = Math.max(0, Math.min(d, a)); b = Math.max(0, Math.min(d, b));
                        if (b - a < 0.05) continue;
                        if (a <= 0.05) st = Math.max(st, b);
                        else if (b >= d - 0.05) en = Math.min(en, a);
                        else cuts.add(U.obj("from", U.round3(a), "to", U.round3(b)));
                    }
                    if (en - st >= 0.5) {
                        e.put("start", U.round3(st));
                        e.put("end", U.round3(en));
                        if (!cuts.isEmpty()) e.put("cuts", cuts);
                        e.put("from_site", true);
                    }
                }
                // the end of the clip is its length unless trimmed: kept in the record, so it's there before anything is played.
                // A new video (made again, or downloaded again): an end that was the old video's whole length wasn't a trim,
                // so it follows the new length; a trim the owner chose stays.
                if (was > 0 && Math.abs(U.num(e, "end") - was) < 0.05 && Math.abs(d - was) >= 0.05) e.put("end", U.round3(d));
                if (U.num(e, "end") <= U.num(e, "start") || U.num(e, "end") > d) e.put("end", U.round3(d));
                if (!e.containsKey("start")) e.put("start", 0.0);
                if (!clip.containsKey("edit") && "music".equals(U.str(U.map(proj.get("audio")), "mode"))) e.put("mute", true);   // music instead of the clips' sound
                clip.put("edit", e);
                clip.put("width", (long) wh[0]);
                clip.put("height", (long) wh[1]);
                clip.put("status", "ready");
                clip.put("error", "");
            }
            StoreSaves.saveClip(reel, clip);
            if (U.truthy(reel, "final")) {
                reel.put("final_stale", true);
                StoreSaves.saveReel(reel);
            }
        }
    }

    /**
     * Before cropping moved to Build, every clip had a cropped copy (reels/&lt;video&gt;/cropped/). Those copies are only
     * ffmpeg output, so they're removed once, and the clips forget them. Call under the lock at start.
     */
    static void dropCroppedCopies() {
        for (Map<String, Object> reel : Store.REELS.values()) {
            boolean changed = false;
            for (Map<String, Object> c : U.maps(reel.get("clips"))) {
                if (c.remove("cropped") != null | c.remove("cropped_format") != null | c.remove("versions") != null) {
                    StoreSaves.saveClip(reel, c);
                    changed = true;
                }
            }
            Path dir = Store.reelDir(reel).resolve("cropped");
            if (Files.isDirectory(dir)) {
                try (var files = Files.list(dir)) {
                    for (Path f : files.toList()) if (f.getFileName().toString().endsWith(".mp4")) Files.deleteIfExists(f);
                    Files.deleteIfExists(dir);
                } catch (IOException ignored) { /* tried; nothing depends on them any more */ }
            }
            if (changed) StoreSaves.saveReel(reel);
        }
    }
}
