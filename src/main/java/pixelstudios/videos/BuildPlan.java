package pixelstudios.videos;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a build has to do, and its files. */
final class BuildPlan {
    static void check(String rid) { if (Builds.stuck != null) throw new IllegalStateException(Builds.stuck); if (Builds.cancelled) throw new IllegalStateException("Cancelled"); }

    /** What a build of this video needs, and its steps (shown as it goes). Under the lock. */
    static Builder.Plan plan(Map<String, Object> reel) {
        String rid = U.str(reel, "id");
        Map<String, Object> project = Records.project(reel);
        String fmt = Records.projectFormat(project);
        List<Integer> stepOf = new ArrayList<>();
        List<Map<String, Object>> steps = stepsFor(reel, stepOf);
        List<Map<String, Object>> ready = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            if (U.str(c, "status").equals("ready") && U.truthy(c, "original") && !U.truthy(U.map(c.get("edit")), "skip")) ready.add(c);
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready)   // the clip's own crop and watermark win over the video's, which win over the project's
            parts.add(new VideoBuild.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c),
                    U.map(c.get("edit"))));
        Map<String, Object> eff = Records.effective(project, reel);
        double voiceVol = eff.get("voice_volume") instanceof Number n ? n.doubleValue() : 100;   // (2026-12-02) the video's voice volume
        Map<String, Object> sound = AudioMix.withBackground(AudioMix.withSfx(AudioMix.withVoices(AudioMix.audioFor(project, reel), ready, parts, voiceVol), ready, parts), reel);
        if ("normal".equals(U.str(eff, "loudness"))) { sound = new LinkedHashMap<>(sound == null ? U.obj("clip_volume", 100.0) : sound); sound.put("loudness", "normal"); }   // music etc., each scene's voice and sound effects at its scene, and the background music
        List<Map<String, Object>> versions = new ArrayList<>(Model.versions(project));
        int finishStep = steps.size() - 1 - versions.size();
        Progress.start(rid, steps);
        return new Builder.Plan(rid, VideoDao.dir(reel), fmt, parts, Json.copy(sound), versions, stepOf, finishStep, signature(reel));
    }

    /** The steps a build of this video shows: each scene (or left out, and why), the sound and finishing, each other format. */
    static List<Map<String, Object>> stepsFor(Map<String, Object> reel, List<Integer> stepOf) {
        List<Map<String, Object>> steps = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        String fmt = Records.projectFormat(project);
        List<Map<String, Object>> clips = U.maps(reel.get("clips"));
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            String label = "Scene " + (i + 1) + (U.truthy(c, "name") ? ": " + U.str(c, "name") : "");
            if (U.truthy(U.map(c.get("edit")), "skip")) steps.add(Progress.step(label, "left out", "left out in the editor"));
            else if (!(U.str(c, "status").equals("ready") && U.truthy(c, "original"))) steps.add(Progress.step(label, "left out", "it has no video yet"));
            else {
                if (stepOf != null) stepOf.add(steps.size());
                String stamped = AddOns.watermarks() != null ? ", its watermark" : Brand.effective(project, reel, c).isEmpty() ? "" : ", without its watermark";
                steps.add(Progress.step(label, "waiting", "trimmed, cropped to " + fmt + stamped));
            }
        }
        steps.add(Progress.step("Sound and finishing", "waiting", "the clips' sound, the voices, music and background music mixed in; the file made ready to post"));
        for (Map<String, Object> v : Model.versions(project)) steps.add(Progress.step(U.str(v, "name") + " version", "waiting", "the same video in that shape, from the originals"));
        return steps;
    }

    /** Everything a build of this video uses: when it differs after the build, the video was edited while it built. */
    static String signature(Map<String, Object> reel) {
        Map<String, Object> project = Records.project(reel);
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            clips.add(U.obj("id", c.get("id"), "status", c.get("status"), "original", c.get("original"), "duration", c.get("duration"), "edit", c.get("edit"),
                    "crop", c.get("crop"), "brand", c.get("brand"), "voice", U.map(c.get("voice")).get("file"), "sfx", c.get("sfx_times")));
        Map<String, Object> s = U.obj("clips", clips, "crop", reel.get("crop"), "brand", reel.get("brand"), "audio", reel.get("audio"), "background_music", reel.get("background_music"),
                "p_crop", project.get("crop"), "p_crops", project.get("crops"), "p_brand", project.get("brand"), "p_format", project.get("format"), "p_audio", project.get("audio"),
                "voice_volume", Records.effective(project, reel).get("voice_volume"), "loudness", Records.effective(project, reel).get("loudness"));   // (2026-12-02)
        return Json.write(s);
    }

    // ------------------------------------------------------------ files

    static List<Path> files(Path d) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.json")) { for (Path f : ds) out.add(f); } catch (IOException ignored) { /* none */ }
        return out;
    }
    static Map<String, Object> readJob(Path f) {
        return StoreFiles.readJson(f);
    }
    static void writeJob(Path f, Map<String, Object> j) {
        try {
            StoreFiles.writeFileNow(f, Json.pretty(j));
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
