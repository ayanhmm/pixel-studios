package pixelstudios.videos;

import pixelstudios.util.Desktop;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Util;
import pixelstudios.store.Store;
import pixelstudios.store.Records;
import pixelstudios.http.Response;
import pixelstudios.config.Config;
import pixelstudios.catalog.Brand;
import pixelstudios.addons.AddOns;
import java.util.Map;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;

/** Exporting a video's clips. */
public final class ClipExport {
    private ClipExport() {}

    /* "<name>.mp4" in dir, or "<name> (2).mp4" … if that's taken: an export never replaces an earlier one. */
    /** A copy to keep or share without posting: the finished video, one of its formats, or one clip cropped, saved in
     *  user-data/work/exports/ under a readable name and shown in Finder. (code review 2026-12-02 #7) What it needs is
     *  read under the lock (and its file name taken), then ffmpeg runs outside it, so the studio isn't frozen meanwhile. */
    public static Response export(String rid, Map<String, Object> body) throws IOException {
        Path src = null, dst, made = null;
        List<VideoBuild.Part> parts = null;
        String warning = null;   // a copy without the watermarks it should have
        int[] size = null;
        double speed;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "Reel not found");
            List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
            String what = Util.truthy(body, Keys.WHAT) ? Util.str(body, Keys.WHAT) : "final";
            // how fast the copy plays (2026-12-01): 1 = as built; the name says the speed ("… (1.5x).mp4")
            speed = body.get(Keys.SPEED) == null ? 1 : body.get(Keys.SPEED) instanceof Number n ? n.doubleValue() : -1;
            if (!Media.exportSpeedOk(speed)) return Response.err(400, "speed must be 0.25 to 3 (1 = as built).");
            speed = Math.round(speed * 100) / 100.0;
            String fast = speed == 1 ? "" : " (" + (speed == Math.rint(speed) ? String.valueOf((int) speed) : String.valueOf(speed)) + "x)";
            Path dir = VideoDao.exportsDir();
            Files.createDirectories(dir);
            String title = Media.readableName(reel, Util.obj(), "x.mp4").replaceFirst(" - clip \\d+\\.mp4$", "");
            Map<String, Object> project = Records.project(reel);
            if (what.startsWith("clip:")) {
                Map<String, Object> c = Records.findClip(reel, what.substring(5));
                if (c == null || !Util.truthy(c, Keys.ORIGINAL)) return Response.err(400, "That clip has no video yet.");
                int n = clips.indexOf(c) + 1;
                dst = freeName(dir, title + " - clip " + n + fast);
                made = dir.resolve("." + Util.hex(6) + ".mp4");
                parts = List.of(new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION),
                        Brand.effective(project, reel, c), new java.util.LinkedHashMap<>(Util.map(c.get(Keys.EDIT)))));
                size = Model.SIZES.get(Records.projectFormat(project));
                if (AddOns.watermarks() == null && !parts.get(0).brand().isEmpty()) warning = "This copy has no watermark: the clip is set to carry one. " + AddOns.NO_WATERMARKS;
            } else {
                if (!Util.truthy(reel, Keys.FINAL)) return Response.err(400, "Build the video first.");
                if (Util.truthy(reel, Keys.FINAL_STALE)) return Response.err(400, "The clips changed since the last build. Rebuild first, so the copy is current.");
                if (Brand.stale(reel)) return Response.err(400, "The last build has no watermark. Rebuild first, so the copy has it.");
                if (Brand.unmarked(reel)) warning = Brand.warning();
                String name;
                if (what.equals("final")) { src = Config.ud().resolve(Util.str(reel, Keys.FINAL)); name = title; }
                else {
                    Map<String, Object> b = Util.map(Util.map(reel.get(VideoKeys.FINAL_VERSIONS)).get(what));
                    Map<String, Object> v = Model.versions(project).stream().filter(x -> Util.str(x, Keys.ID).equals(what)).findFirst().orElse(null);
                    if (!Util.truthy(b, Keys.FILE) || v == null) return Response.err(400, "That format isn't built yet. Rebuild first.");
                    src = Config.ud().resolve(Util.str(b, Keys.FILE));
                    name = title + " - " + Util.str(v, Keys.NAME).replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
                    Map<String, Object> post = Util.map(reel.get(Keys.POST));   // (2026-12-08) the formats are built at Compile: the edit isn't in them
                    if (Util.truthy(post, Keys.USE) && Util.str(reel, Keys.FINAL).equals(Util.str(post, Keys.FILE)))
                        warning = "This format is the compiled video: the post-production edits are only in the main Final video.";
                }
                dst = freeName(dir, name + fast);
            }
            Files.createFile(dst);   // its name is taken now: a second export at the same time gets "(2)"
        }
        try {
            if (parts != null) {
                VideoBuild.build(parts, size, made);
                if (speed != 1) Media.speedUp(made, dst, speed);
                else Files.move(made, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else if (speed == 1) Files.copy(src, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            else Media.speedUp(src, dst, speed);
        } catch (RuntimeException | IOException e) {
            Util.deleteQuietly(dst);
            return Response.err(500, String.valueOf(e.getMessage()));
        } finally {
            if (made != null) Util.deleteQuietly(made);
        }
        if (!Util.truthy(body, VideoKeys.QUIET)) Desktop.show(dst);
        Map<String, Object> out = Util.obj(Keys.FILE, UserData.relative(dst), Keys.NAME, dst.getFileName().toString());
        if (warning != null) out.put(Keys.WARNING, warning);
        return Response.ok(out);
    }
    static Path freeName(Path dir, String name) {
        if (name.isBlank()) name = "Video";
        Path f = dir.resolve(name + ".mp4");
        for (int n = 2; Files.exists(f); n++) f = dir.resolve(name + " (" + n + ").mp4");
        return f;
    }
}
