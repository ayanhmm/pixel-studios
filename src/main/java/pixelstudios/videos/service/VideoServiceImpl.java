package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.addons.AddOnData;
import pixelstudios.http.Response;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.templates.CameraMoves;
import pixelstudios.store.Bin;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ScriptService;
import pixelstudios.videos.api.VideoService;
import pixelstudios.videos.validation.VideoBodyValidator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Making, changing and removing videos (reels). */
public final class VideoServiceImpl implements VideoService {
    private final ScriptService script = new ScriptServiceImpl();

    @Override public Map<String, Object> find(String id) { return Store.REELS.get(id); }

    @Override public Response create(Map<String, Object> body) throws IOException {
        Map<String, Object> project = Store.PROJECTS.get(Util.str(body, Keys.PROJECT_ID));
        if (project == null) return Response.err(400, "Unknown project_id");
        String bad = VideoBodyValidator.newError(body);
        if (bad != null) return Response.err(400, bad);
        String title = Util.str(body, Keys.TITLE).strip();
        if (title.isEmpty()) title = "Untitled reel";
        String stage = body.containsKey(Keys.STAGE) ? Util.str(body, Keys.STAGE) : "making";
        List<Object> scenes = Util.list(body.get(body.containsKey(Keys.SCENES) ? "scenes" : "prompts"));
        String rid = Util.newId("r");
        Map<String, Object> publish = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) publish.put(p, new LinkedHashMap<>());
        List<Object> clips = new ArrayList<>();
        for (Object prompt : scenes) clips.add(Scenes.clipFrom(prompt));
        Map<String, Object> reel = Util.obj(Keys.ID, rid, Keys.FOLDER, Util.slug(title, "reel") + "--" + rid.substring(2), Keys.PROJECT, project.get(Keys.ID),
                Keys.TITLE, title, Keys.STAGE, stage, Keys.CREATED, Util.stamp(), Keys.CLIPS, clips, Keys.FINAL, "",
                Keys.SCRIPT, body.get(Keys.SCRIPT) == null ? "" : Util.str(body, Keys.SCRIPT), Keys.PUBLISH, publish);
        for (String k : List.of("source_url", "credit")) if (body.containsKey(k)) reel.put(k, Util.str(body, k).strip());   // clipping projects
        Scenes.applyVideo(reel, body);   // language, voice, subtitles, template, music mood, scene maker and camera
        for (Map<String, Object> c : Util.maps(clips)) CameraMoves.start(c, Records.effective(project, reel));
        SceneElementFields.applyLists(reel, body, true);
        Scenes.linkStory(reel, body.get(Keys.IMAGES));   // its characters, places and things, matched to each scene
        AudioMix.assignPicks(project, reel);   // the next music and thumbnail picture from the project's pools
        reel.put(Keys.SCRIPT, SceneScript.now(reel));   // (2026-12-31) the script and the scenes say the same from the start
        Store.putReel(rid, reel);
        for (Map<String, Object> c : Util.maps(clips)) StoreSaves.saveClip(reel, c);
        StoreSaves.saveReel(reel);
        StoreSaves.saveScript(reel);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response update(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String bad = VideoBodyValidator.editError(body);
        if (bad != null) return Response.err(400, bad);
        if (body.containsKey(Keys.SCRIPT)) { Response no = script.refused(reel, body); if (no != null) return no; }   // before anything changes
        Map<String, Object> soundWas = Records.effective(Records.project(reel), reel);
        Scenes.applyVideo(reel, body);
        Map<String, Object> soundNow = Records.effective(Records.project(reel), reel);   // (2026-12-02) a louder or levelled voice: build again
        if (Util.truthy(reel, Keys.FINAL))
            for (String k : java.util.List.of(Keys.VOICE_VOLUME, Keys.LOUDNESS, Keys.EQUALISER, Keys.AUTO_DUCKING))   // (2026-12-18) and a changed equaliser or auto-ducking
                if (!String.valueOf(soundWas.get(k)).equals(String.valueOf(soundNow.get(k)))) reel.put(Keys.FINAL_STALE, true);
        SceneElementFields.applyLists(reel, body, true);   // more templates for this video, and its own sound
        if (body.containsKey(Keys.CAPTIONS)) { if (body.get(Keys.CAPTIONS) == null) reel.remove(Keys.CAPTIONS); else reel.put(Keys.CAPTIONS, body.get(Keys.CAPTIONS)); }
        if (body.containsKey(VideoKeys.POSTED)) {   // posted somewhere by hand (another app or account): {where?, url?} or null
            Object pv = body.get(VideoKeys.POSTED);
            if (pv == null) reel.remove(VideoKeys.POSTED);
            else {
                Map<String, Object> pm = Util.map(pv);
                String where = Util.str(pm, Keys.WHERE).strip(), url = Util.str(pm, Keys.URL).strip();   // checked above
                Map<String, Object> was = Util.map(reel.get(VideoKeys.POSTED));
                reel.put(VideoKeys.POSTED, Util.obj(Keys.AT, Util.truthy(was, Keys.AT) ? Util.str(was, Keys.AT) : Util.stamp(), Keys.WHERE, where, Keys.URL, url));
            }
        }
        pixelstudios.catalog.Alerts.apply(reel, body);   // (2026-12-29) which of its alerts are off, and the owner's own
        for (String k : List.of("title", "stage", "source_url", "credit")) if (body.containsKey(k)) reel.put(k, body.get(k));
        for (String f : AddOnData.videoFields()) if (body.containsKey(f)) { if (body.get(f) == null) reel.remove(f); else reel.put(f, body.get(f) instanceof List<?> l ? new ArrayList<Object>(l.stream().map(x -> (Object) Util.clean(Util.map(x))).toList()) : Util.clean(Util.map(body.get(f)))); }   // (a design: not a reason to build again)
        for (String k : List.of("crop", "brand", "audio", "background_music")) if (body.containsKey(k)) {
            if (body.get(k) == null) reel.remove(k); else reel.put(k, body.get(k));
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
        }
        if (body.containsKey(VideoKeys.SCENES_SILENT) && Boolean.TRUE.equals(body.get(VideoKeys.SCENES_SILENT)) != AudioMix.scenesSilent(reel)) {   // (2026-12-31)
            if (Boolean.TRUE.equals(body.get(VideoKeys.SCENES_SILENT))) reel.put(VideoKeys.SCENES_SILENT, true); else reel.remove(VideoKeys.SCENES_SILENT);
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
        }
        StoreSaves.saveReel(reel);
        if (body.containsKey(Keys.SCRIPT)) {
            script.write(reel, body);   // (2026-12-31) and its scenes say what it says
            StoreSaves.saveReel(reel);
        }
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response delete(Map<String, Object> reel) throws IOException {
        Store.removeReel(Util.str(reel, Keys.ID));
        List<Path> files = new ArrayList<>(List.of(VideoDao.dir(reel))), siteDirs = new ArrayList<>();
        try (var sites = Files.newDirectoryStream(VideoDao.downloadsRoot(), Files::isDirectory)) {
            for (Path siteDir : sites) {   // its originals, under whichever site
                Path d = siteDir.resolve(Util.str(reel, Keys.FOLDER));
                if (Files.isDirectory(d)) { files.add(d); siteDirs.add(siteDir); }
            }
        } catch (IOException ignored) { /* nothing downloaded */ }
        files.addAll(AddOnData.reelFiles(reel));   // (2026-12-08) add-ons' own files of it (the film editor's uploads and frames)
        Bin.put(Keys.VIDEO, Util.str(reel, Keys.TITLE), files, Util.obj(Keys.ID, Util.str(reel, Keys.ID), Keys.FOLDER, Util.str(reel, Keys.FOLDER), Keys.PROJECT, Util.str(reel, Keys.PROJECT)));   // into Recently deleted
        for (Path siteDir : siteDirs)
            try (var rest = Files.list(siteDir)) { if (rest.findAny().isEmpty()) Files.deleteIfExists(siteDir); } catch (IOException ignored) { /* stays */ }   // that site has no reels left
        return Response.ok(Util.obj(Keys.OK, true));
    }
}
