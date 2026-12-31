package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
        String rid = Util.str(reel, Keys.ID);
        Map<String, Object> project = Records.project(reel);
        String fmt = Records.projectFormat(project);
        List<Integer> stepOf = new ArrayList<>();
        List<Map<String, Object>> steps = stepsFor(reel, stepOf);
        List<Map<String, Object>> ready = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            if (Util.str(c, Keys.STATUS).equals("ready") && Util.truthy(c, Keys.ORIGINAL) && !Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP)) ready.add(c);
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready)   // the clip's own crop and watermark win over the video's, which win over the project's
            parts.add(new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION), Brand.effective(project, reel, c),
                    Util.map(c.get(Keys.EDIT))));
        Map<String, Object> eff = Records.effective(project, reel);
        double voiceVol = eff.get(Keys.VOICE_VOLUME) instanceof Number n ? n.doubleValue() : 100;   // (2026-12-02) the video's voice volume
        Map<String, Object> own = AudioMix.audioFor(project, reel);
        Map<String, Object> sound = AudioMix.withSfx(AudioMix.scenesSilent(reel) ? own : AudioMix.withVoices(own, ready, parts, voiceVol), ready, parts);
        sound = AudioMix.withBackground(SceneMusic.withCards(sound, reel, ready, parts, true), reel);   // (2026-12-28) the Audio cards' tracks, unless it has music of its own
        if ("normal".equals(Util.str(eff, Keys.LOUDNESS))) { sound = new LinkedHashMap<>(sound == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : sound); sound.put(Keys.LOUDNESS, "normal"); }   // music etc., each scene's voice and sound effects at its scene, and the background music
        String eq = equaliser(eff);   // (2026-12-18) the video's equaliser, on the whole mix (the voice studio add-on's)
        if (eq != null) { sound = new LinkedHashMap<>(sound == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : sound); sound.put(Keys.EQUALISER_FILTERS, eq); }
        String duck = ducking(eff);   // (2026-12-18) auto-ducking: the music lowered under the voice (the voice studio add-on's)
        if (duck != null && sound != null) { sound = new LinkedHashMap<>(sound); sound.put(Keys.DUCKING_FILTERS, duck); }
        List<Map<String, Object>> versions = new ArrayList<>(Model.versions(project));
        int finishStep = steps.size() - 1 - versions.size();
        Progress.start(rid, steps);
        return new Builder.Plan(rid, VideoDao.dir(reel), fmt, parts, Json.copy(sound), versions, stepOf, finishStep, signature(reel), SceneMusic.said(reel),
                ready.stream().map(c -> Util.str(c, Keys.ID)).toList());
    }

    /** The ffmpeg filters of the video's equaliser, or null (off, or the voice studio add-on isn't installed: kept, not applied). */
    static String equaliser(Map<String, Object> eff) { return AudioMix.equaliserFilters(eff); }

    /** (2026-12-18) The filter that lowers the music under the voice, or null (auto-ducking off, or the voice studio add-on
     *  isn't installed: kept, not applied). */
    static String ducking(Map<String, Object> eff) { return AudioMix.duckingFilter(eff); }

    /** The steps a build of this video shows: each scene (or left out, and why), the sound and finishing, each other format. */
    static List<Map<String, Object>> stepsFor(Map<String, Object> reel, List<Integer> stepOf) {
        List<Map<String, Object>> steps = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        String fmt = Records.projectFormat(project);
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            String label = "Scene " + (i + 1) + (Util.truthy(c, Keys.NAME) ? ": " + Util.str(c, Keys.NAME) : "");
            if (Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP)) steps.add(Progress.step(label, "left out", "left out in the editor"));
            else if (!(Util.str(c, Keys.STATUS).equals("ready") && Util.truthy(c, Keys.ORIGINAL))) steps.add(Progress.step(label, "left out", "it has no video yet"));
            else {
                if (stepOf != null) stepOf.add(steps.size());
                String stamped = AddOns.watermarks() != null ? ", its watermark" : Brand.effective(project, reel, c).isEmpty() ? "" : ", without its watermark";
                steps.add(Progress.step(label, "waiting", "trimmed, cropped to " + fmt + stamped));
            }
        }
        String eqId = Util.str(Records.effective(project, reel), Keys.EQUALISER);
        String eqText = eqId.isEmpty() || "off".equals(eqId) ? "" : AddOns.as("voice-studio", AddOns.Equaliser.class) != null ? "; its equaliser" : "; without its equaliser (the voice studio add-on isn't installed)";
        String duckText = !"on".equals(Util.str(Records.effective(project, reel), Keys.AUTO_DUCKING)) ? "" : AddOns.as("voice-studio", AddOns.Equaliser.class) != null ? "; the music lowered under the voice" : "; without auto-ducking (the voice studio add-on isn't installed)";
        steps.add(Progress.step("Sound and finishing", "waiting", "the clips' sound, the voices, music and background music mixed in" + (SceneMusic.said(reel).isEmpty() ? "" : "; its scenes' Audio cards play their tracks") + eqText + duckText + "; the file made ready to post"));
        for (Map<String, Object> v : Model.versions(project)) steps.add(Progress.step(Util.str(v, Keys.NAME) + " version", "waiting", "the same video in that shape, from the originals"));
        return steps;
    }

    /** Everything a build of this video uses: when it differs after the build, the video was edited while it built. */
    static String signature(Map<String, Object> reel) {
        Map<String, Object> project = Records.project(reel);
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            clips.add(Util.obj(Keys.ID, c.get(Keys.ID), Keys.STATUS, c.get(Keys.STATUS), Keys.ORIGINAL, c.get(Keys.ORIGINAL), Keys.DURATION, c.get(Keys.DURATION), Keys.EDIT, c.get(Keys.EDIT),
                    Keys.CROP, c.get(Keys.CROP), Keys.BRAND, c.get(Keys.BRAND), Keys.VOICE, Util.map(c.get(Keys.VOICE)).get(Keys.FILE), Keys.SFX, c.get(Keys.SFX_TIMES)));
        Map<String, Object> s = Util.obj(Keys.CLIPS, clips, Keys.CROP, reel.get(Keys.CROP), Keys.BRAND, reel.get(Keys.BRAND), Keys.AUDIO, reel.get(Keys.AUDIO), Keys.BACKGROUND_MUSIC, reel.get(Keys.BACKGROUND_MUSIC), VideoKeys.SCENES_SILENT, AudioMix.scenesSilent(reel),
                VideoKeys.P_CROP, project.get(Keys.CROP), VideoKeys.P_CROPS, project.get(Keys.CROPS), VideoKeys.P_BRAND, project.get(Keys.BRAND), VideoKeys.P_FORMAT, project.get(Keys.FORMAT), VideoKeys.P_AUDIO, project.get(Keys.AUDIO),
                Keys.VOICE_VOLUME, Records.effective(project, reel).get(Keys.VOICE_VOLUME), Keys.LOUDNESS, Records.effective(project, reel).get(Keys.LOUDNESS),   // (2026-12-02)
                Keys.EQUALISER, equaliser(Records.effective(project, reel)),   // (2026-12-18) its filters, so an edited equaliser builds again
                Keys.AUTO_DUCKING, ducking(Records.effective(project, reel)),   // (2026-12-18) and auto-ducking
                VideoKeys.FINAL_MUSIC, SceneMusic.said(reel));   // (2026-12-28) and its Audio cards' music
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
