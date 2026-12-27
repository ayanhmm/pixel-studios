package pixelstudios.videos.service;

import pixelstudios.util.Desktop;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.Records;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.templates.CameraMoves;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import pixelstudios.videos.Builds;
import pixelstudios.videos.ClipCopies;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ClipService;
import pixelstudios.videos.validation.SfxTimesValidator;

/** A video's list of clips: adding, ordering, sound times, building, showing its files. */
public final class ClipServiceImpl implements ClipService {
    @Override public Response add(Map<String, Object> reel, Map<String, Object> body) {
        if (Util.list(reel.get(Keys.CLIPS)).size() >= Scenes.MAX_SCENES) return Response.err(400, "A video has at most " + Scenes.MAX_SCENES + " scenes.");   // (2026-12-02 #20h)
        String bad = Scenes.sceneError(body);
        if (bad != null) return Response.err(400, bad);
        SceneScript.Before was = SceneScript.before(reel);
        Map<String, Object> clip = Scenes.clipFrom(body);
        CameraMoves.start(clip, Records.effective(Records.project(reel), reel));
        Util.list(reel.get(Keys.CLIPS)).add(clip);
        if (clip.containsKey(Keys._NAMES)) { Scenes.linkStory(reel, null); StoreSaves.saveReel(reel); }
        StoreSaves.saveClip(reel, clip);
        StoreSaves.saveReel(reel);
        SceneScript.follow(reel, was);
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response sfxTimes(Map<String, Object> reel, Map<String, Object> body) {
        String refused = SfxTimesValidator.error(reel, body);
        if (refused != null) return Response.err(400, refused);
        Map<String, Object> by = Util.map(body.get(Keys.CLIPS));
        Map<String, Object> notes = Util.map(body.get(VideoKeys.CAMERA_NOTES));
        for (var e : by.entrySet()) {
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            List<Object> ts = new ArrayList<>(Util.list(e.getValue()));
            if (ts.isEmpty()) c.remove(Keys.SFX_TIMES); else c.put(Keys.SFX_TIMES, ts);
            StoreSaves.saveClip(reel, c);
        }
        for (var e : notes.entrySet()) {
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            if (Util.str(notes, e.getKey()).isBlank()) c.remove(VideoKeys.CAMERA_NOTE); else c.put(VideoKeys.CAMERA_NOTE, Util.str(notes, e.getKey()));
            StoreSaves.saveClip(reel, c);
        }
        for (var e : Util.map(body.get(Keys.VOICES)).entrySet()) {
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            List<Object> ts = new ArrayList<>(Util.list(e.getValue()));
            if (ts.isEmpty()) c.remove(Keys.VOICE_TIMES); else c.put(Keys.VOICE_TIMES, ts);
            StoreSaves.saveClip(reel, c);
        }
        return Response.ok(Util.obj(Keys.OK, true, Keys.CLIPS, by.size()));
    }

    @Override public Response order(Map<String, Object> reel, Map<String, Object> body) {
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        List<String> order = new ArrayList<>();
        for (Object o : Util.list(body.get(Keys.CLIP_IDS))) order.add(String.valueOf(o));
        List<String> have = new ArrayList<>();
        for (Map<String, Object> c : clips) have.add(Util.str(c, Keys.ID));
        List<String> a = new ArrayList<>(order), b = new ArrayList<>(have);
        a.sort(null);
        b.sort(null);
        if (!a.equals(b)) return Response.err(400, "clip_ids must list every clip exactly once");
        SceneScript.Before was = SceneScript.before(reel);
        Util.list(reel.get(Keys.CLIPS)).sort((x, y) -> order.indexOf(Util.str(Util.map(x), Keys.ID)) - order.indexOf(Util.str(Util.map(y), Keys.ID)));
        reel.put(Keys.FINAL_STALE, Util.truthy(reel, Keys.FINAL));
        StoreSaves.saveReel(reel);
        SceneScript.follow(reel, was);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response scriptFromScenes(Map<String, Object> reel) {
        SceneScript.all(reel);
        StoreSaves.saveReel(reel);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response build(Map<String, Object> reel, Map<String, Object> body) {
        return Builds.request(reel, Util.str(body, VideoKeys.RUN));
    }

    // ---- a copy to keep or share without posting: the finished video, one of its formats, or one clip cropped,
    // saved in user-data/work/exports/ under a readable name and shown in Finder
    @Override public Response reveal(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String which = body.containsKey(Keys.WHAT) ? Util.str(body, Keys.WHAT) : "final";
        Path target = switch (which) {
            case "final" -> Util.truthy(reel, Keys.FINAL) ? Config.ud().resolve(Util.str(reel, Keys.FINAL)) : VideoDao.dir(reel);
            case "downloads" -> VideoDao.downloads(reel);
            default -> VideoDao.dir(reel);
        };
        if (which.equals("downloads")) Files.createDirectories(target);
        if (Files.exists(target)) {
            if (Files.isRegularFile(target)) Desktop.show(target);
            else Desktop.folder(target);
        }
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response markPublished(Request q, Map<String, Object> reel, String platform, String account) {
        return ClipCopies.mark(q, reel, platform, account);
    }
}
