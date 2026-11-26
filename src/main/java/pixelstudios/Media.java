package pixelstudios;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Cropping clips to the project's shape and joining them, with ffmpeg; taking a video file into a clip. */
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
        try { return U.round2(Double.parseDouble(probe(p, "format=duration", null))); } catch (NumberFormatException e) { return 0.0; }
    }

    // ------------------------------------------------------------ ffmpeg
    static String cropFilter(Map<String, Object> crop, String fmt) {
        int[] wh = Model.SIZES.get(fmt);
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
                "-threads", String.valueOf((long) U.num(Store.loadSettings(), "ffmpeg_threads")));
    }

    /** Cut the watermark strip and fit the clip to the project's shape (1080x1920 or 1920x1080). */
    static void processClip(Path src, Path dst, Map<String, Object> crop, String fmt) {
        boolean audio = hasAudio(src);
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString()));
        if (!audio) cmd.addAll(List.of("-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo"));
        cmd.addAll(List.of("-vf", cropFilter(crop, fmt), "-map", "0:v:0"));
        cmd.addAll(audio ? List.of("-map", "0:a:0") : List.of("-map", "1:a:0", "-shortest"));
        cmd.addAll(encode());
        cmd.add(dst.toString());
        try { Files.createDirectories(dst.getParent()); } catch (IOException e) { throw new UncheckedIOException(e); }
        U.Run r = U.run(cmd, null);
        if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 500));
    }

    /** Join clips, re-encoded (not stream-copied) so the video has an even 30 fps and audio exactly in step. */
    static void concat(List<Path> files, Path dst) {
        Path list = dst.resolveSibling("concat-list.txt");
        StringBuilder sb = new StringBuilder();
        for (Path f : files) sb.append("file '").append(f.toAbsolutePath().toString().replace("'", "'\\''")).append("'\n");
        try {
            Files.writeString(list, sb);
            List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", list.toString(),
                    "-vf", "fps=30,format=yuv420p", "-af", "aresample=async=1:first_pts=0"));
            cmd.addAll(encode());
            cmd.add(dst.toString());
            U.Run r = U.run(cmd, null);
            if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg concat failed" : U.tail(r.err(), 500));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            try { Files.deleteIfExists(list); } catch (IOException ignored) { /* harmless */ }
        }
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
        String name = base.replaceAll("[^\\p{L}\\p{N}_.\\- ]+", "_");
        if (name.length() > 80) name = name.substring(0, 80);
        if (U.truthy(clip, "original")) {   // a new video for this clip replaces its old one
            Path old = Config.UD.resolve(U.str(clip, "original"));
            if (Files.exists(old) && !old.toAbsolutePath().normalize().equals(src.toAbsolutePath().normalize())) Files.delete(old);
        }
        Path dest = destDir.resolve(readableName(reel, clip, name));
        for (int n = 2; Files.exists(dest); n++)   // another clip already has this name (clips were reordered): add a number
            dest = destDir.resolve(readableName(reel, clip, name).replaceFirst("(\\.[^.]*)?$", " (" + n + ")$1"));
        if (move) Files.move(src, dest, StandardCopyOption.REPLACE_EXISTING);
        else Files.copy(src, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        clip.put("original", Store.udRel(dest));
        clip.put("status", "processing");
        clip.put("error", "");
        clip.put("source_name", name);
        clip.remove("waiting_since");
        Store.saveClip(reel, clip);
        String rid = U.str(reel, "id"), cid = U.str(clip, "id");
        U.daemon(() -> processWorker(rid, cid));
    }

    /** "Snow leopard at dawn - clip 2.mp4": the video's title (made safe for a file name) and the clip's place in it. */
    static String readableName(Map<String, Object> reel, Map<String, Object> clip, String sourceName) {
        String title = U.str(reel, "title").replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").strip();
        if (title.startsWith(".")) title = title.substring(1).strip();
        if (title.length() > 60) title = title.substring(0, 60).strip();
        if (title.isEmpty()) title = "Video";
        int pos = U.maps(reel.get("clips")).indexOf(clip) + 1;
        String ext = sourceName.contains(".") ? sourceName.substring(sourceName.lastIndexOf('.')).toLowerCase(java.util.Locale.ROOT) : ".mp4";
        if (!ext.matches("\\.[a-z0-9]{1,5}")) ext = ".mp4";
        return title + " - clip " + (pos > 0 ? pos : 1) + ext;
    }

    static void reprocess(Map<String, Object> reel, Map<String, Object> clip) {
        clip.put("status", "processing");
        Store.saveClip(reel, clip);
        String rid = U.str(reel, "id"), cid = U.str(clip, "id");
        U.daemon(() -> processWorker(rid, cid));
    }

    /** Re-crop every clip of a project after its shape changed. Call under the lock. */
    static void recropProject(String projectId) {
        for (Map<String, Object> r : Store.REELS.values())
            if (U.str(r, "project").equals(projectId))
                for (Map<String, Object> c : U.maps(r.get("clips"))) if (U.truthy(c, "original")) reprocess(r, c);
    }

    private static void processWorker(String rid, String cid) {
        Map<String, Object> reel, clip, crop;
        String fmt;
        Path src, out;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Model.findClip(reel, cid);
            if (clip == null || !U.truthy(clip, "original")) return;
            Map<String, Object> project = Model.project(reel);
            crop = U.truthy(clip, "crop") ? U.map(clip.get("crop")) : U.map(project.get("crop"));
            fmt = Model.projectFormat(project);
            src = Config.UD.resolve(U.str(clip, "original"));
            out = Store.reelDir(reel).resolve("cropped").resolve(cid + ".mp4");
        }
        try {
            processClip(src, out, crop, fmt);
            double d = duration(out);
            synchronized (Store.LOCK) {
                clip.put("cropped", Store.udRel(out));
                clip.put("cropped_format", fmt);
                clip.put("duration", d);
                clip.put("status", "ready");
                clip.put("error", "");
                Store.saveClip(reel, clip);
                if (U.truthy(reel, "final")) {
                    reel.put("final_stale", true);
                    Store.saveReel(reel);
                }
            }
        } catch (RuntimeException e) {
            synchronized (Store.LOCK) {
                clip.put("status", "error");
                clip.put("error", String.valueOf(e.getMessage()));
                Store.saveClip(reel, clip);
            }
        }
    }
}
