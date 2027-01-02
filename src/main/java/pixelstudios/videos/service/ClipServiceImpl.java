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
import pixelstudios.videos.SceneBeats;
import pixelstudios.videos.DraggingScenes;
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
        for (var e : Util.map(body.get(SceneBeats.KEY)).entrySet()) {   // (2027-01-02) after its voice times: they are part of what it was measured with
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            SceneBeats.put(reel, c, Util.map(e.getValue()));
            StoreSaves.saveClip(reel, c);
        }
        return Response.ok(Util.obj(Keys.OK, true, Keys.CLIPS, by.size()));
    }

    /** (2027-01-02) {scenes: [scene id…]}: each that still drags ends sooner (DraggingScenes, checked again now). */
    @Override public Response trimEnds(Map<String, Object> reel, Map<String, Object> body) {
        List<Object> ids = Util.list(body.get("scenes"));
        if (ids.isEmpty() || ids.size() > Scenes.MAX_SCENES) return Response.err(400, "scenes is a list of the scenes' ids to trim");
        List<Object> done = new ArrayList<>(), skipped = new ArrayList<>();
        for (Object o : ids) {
            Map<String, Object> c = Records.findClip(reel, String.valueOf(o));
            if (c == null) return Response.err(400, "no scene " + o);
            Map<String, Object> r = DraggingScenes.trim(reel, c);
            (r.containsKey("reason") ? skipped : done).add(r);
        }
        return Response.ok(Util.obj("trimmed", done, "skipped", skipped));
    }

    /** (2027-01-02) {scenes: [{id, length, auto}]}: their lengths put back (the undo of a trim). */
    @Override public Response sceneLengths(Map<String, Object> reel, Map<String, Object> body) {
        List<Map<String, Object>> list = Util.maps(body.get("scenes"));
        if (list.isEmpty() || list.size() > Scenes.MAX_SCENES) return Response.err(400, "scenes is a list of {id, length, auto}");
        for (Map<String, Object> x : list) {
            if (Records.findClip(reel, Util.str(x, Keys.ID)) == null) return Response.err(400, "no scene " + Util.str(x, Keys.ID));
            if (!(x.get(Keys.LENGTH) instanceof Number n) || n.doubleValue() < 0.5 || n.doubleValue() > 600) return Response.err(400, "a scene's length is 0.5–600 s");
            if (x.get("auto") != null && !(x.get("auto") instanceof Boolean)) return Response.err(400, "auto is true or false");
        }
        for (Map<String, Object> x : list) DraggingScenes.set(reel, Records.findClip(reel, Util.str(x, Keys.ID)), Util.round3(Util.num(x, Keys.LENGTH)), Boolean.TRUE.equals(x.get("auto")));
        return Response.ok(Util.obj(Keys.OK, true));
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
