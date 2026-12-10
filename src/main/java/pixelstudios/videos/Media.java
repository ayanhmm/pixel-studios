package pixelstudios.videos;

import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.StoreSaves;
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
public final class Media {
    private Media() {}

    // ------------------------------------------------------------ ffprobe

    public static boolean hasAudio(Path p) { return !Probe.probe(p, "stream=index", "a").isEmpty(); }


    // ------------------------------------------------------------ ffmpeg
    /** The crop that applies to a clip: its own, else its video's ("the same size for every clip"), else the project's. */
    public static Map<String, Object> crop(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        if (clip != null && U.truthy(clip, "crop")) return U.map(clip.get("crop"));
        if (reel != null && U.truthy(reel, "crop")) return U.map(reel.get("crop"));
        return U.map(project == null ? null : project.get("crop"));
    }

    /** Quoted for an ffmpeg filter option: '…' keeps spaces and colons; a ' inside is closed, escaped and reopened. */
    public static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static String cropFilter(Map<String, Object> crop, int[] wh) {
        double t = U.num(crop, "top"), b = U.num(crop, "bottom"), l = U.num(crop, "left"), r = U.num(crop, "right");
        return String.format(Locale.ROOT, "crop=iw*%.4f:ih*%.4f:iw*%.4f:ih*%.4f,", (100 - l - r) / 100, (100 - t - b) / 100, l / 100, t / 100)
                + "scale=" + wh[0] + ":" + wh[1] + ":force_original_aspect_ratio=increase,crop=" + wh[0] + ":" + wh[1]
                + ",setsar=1,fps=30,format=yuv420p";
    }

    /** One encoding that suits both platforms: MP4 with the index at the front and no edit lists, H.264 4:2:0 progressive
     *  closed-GOP at most 20 Mbps, 30 fps, AAC stereo 44.1 kHz (Instagram Reels spec; YouTube accepts it too). */
    public static List<String> encode() {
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






    /** Width and height of a video's first picture stream, or {0, 0}. */
    static int[] dims(Path p) {
        try {
            String[] wh = Probe.probe(p, "stream=width,height", "v:0").split("\\R")[0].split(",");
            return new int[]{Integer.parseInt(wh[0].strip()), Integer.parseInt(wh[1].strip())};
        } catch (RuntimeException e) { return new int[]{0, 0}; }
    }

    /** Width and height as the video is shown, after its rotation (a phone's portrait clip is stored 1920×1080 with a
     *  90° tag, and ffmpeg turns its frames): {0, 0} when it can't be read. Code review 2026-12-08 #18 (the film editor). */
    public static int[] shownDims(Path p) {
        try {
            String[] bits = Probe.probe(p, "stream=width,height:stream_tags=rotate:stream_side_data=rotation", "v:0").strip().split("[,\\s]+");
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
    public static void attachFile(Map<String, Object> reel, Map<String, Object> clip, Path src, boolean move) throws IOException {
        Path destDir = VideoDao.downloads(reel);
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
        clip.put("original", UserData.relative(dest));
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

    public static void reprocess(Map<String, Object> reel, Map<String, Object> clip) {
        clip.put("status", "processing");
        StoreSaves.saveClip(reel, clip);
        String rid = U.str(reel, "id"), cid = U.str(clip, "id");
        U.daemon(() -> processWorker(rid, cid));
    }

    /** Clips whose video's length or size isn't known yet (older records): read them now. Call under the lock. */
    public static void ensureProbed(Map<String, Object> reel) {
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
            clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null || !U.truthy(clip, "original")) return;
            src = Config.UD.resolve(U.str(clip, "original"));
        }
        double d = Probe.duration(src);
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
                Map<String, Object> proj = Records.project(reel);
                String site = U.truthy(clip, "source_site") ? U.str(clip, "source_site") : U.str(proj, "site");
                // the parts with a mark (an intro logo, an end card, a flash in the middle): the project's, set from its site
                List<Object> times = site.equals(U.str(proj, "site")) ? SiteData.projectTimes(proj) : SiteData.siteTimes(site);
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
    public static void dropCroppedCopies() {
        for (Map<String, Object> reel : Store.REELS.values()) {
            boolean changed = false;
            for (Map<String, Object> c : U.maps(reel.get("clips"))) {
                if (c.remove("cropped") != null | c.remove("cropped_format") != null | c.remove("versions") != null) {
                    StoreSaves.saveClip(reel, c);
                    changed = true;
                }
            }
            Path dir = VideoDao.dir(reel).resolve("cropped");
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
