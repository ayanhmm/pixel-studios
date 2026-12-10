package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.addons.AddOnData;
import pixelstudios.http.Resp;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Bin;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.U;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Model;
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
    @Override public Map<String, Object> find(String id) { return Store.REELS.get(id); }

    @Override public Resp create(Map<String, Object> body) throws IOException {
        Map<String, Object> project = Store.PROJECTS.get(U.str(body, Keys.PROJECT_ID));
        if (project == null) return Resp.err(400, "Unknown project_id");
        String bad = VideoBodyValidator.newError(body);
        if (bad != null) return Resp.err(400, bad);
        String title = U.str(body, Keys.TITLE).strip();
        if (title.isEmpty()) title = "Untitled reel";
        String stage = body.containsKey(Keys.STAGE) ? U.str(body, Keys.STAGE) : "making";
        List<Object> scenes = U.list(body.get(body.containsKey(Keys.SCENES) ? "scenes" : "prompts"));
        String rid = U.newId("r");
        Map<String, Object> publish = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) publish.put(p, new LinkedHashMap<>());
        List<Object> clips = new ArrayList<>();
        for (Object prompt : scenes) clips.add(Scenes.clipFrom(prompt));
        Map<String, Object> reel = U.obj(Keys.ID, rid, Keys.FOLDER, U.slug(title, "reel") + "--" + rid.substring(2), Keys.PROJECT, project.get(Keys.ID),
                Keys.TITLE, title, Keys.STAGE, stage, Keys.CREATED, U.stamp(), Keys.CLIPS, clips, Keys.FINAL, "",
                Keys.SCRIPT, body.get(Keys.SCRIPT) == null ? "" : U.str(body, Keys.SCRIPT), Keys.PUBLISH, publish);
        for (String k : List.of("source_url", "credit")) if (body.containsKey(k)) reel.put(k, U.str(body, k).strip());   // clipping projects
        Scenes.applyVideo(reel, body);   // language, voice, subtitles, template, music mood, scene maker and camera
        SceneElementFields.applyLists(reel, body, true);
        Scenes.linkStory(reel, body.get(Keys.IMAGES));   // its characters, places and things, matched to each scene
        AudioMix.assignPicks(project, reel);   // the next music and thumbnail picture from the project's pools
        Store.REELS.put(rid, reel);
        for (Map<String, Object> c : U.maps(clips)) StoreSaves.saveClip(reel, c);
        StoreSaves.saveReel(reel);
        StoreSaves.saveScript(reel);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp update(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String bad = VideoBodyValidator.editError(body);
        if (bad != null) return Resp.err(400, bad);
        Map<String, Object> soundWas = Records.effective(Records.project(reel), reel);
        Scenes.applyVideo(reel, body);
        Map<String, Object> soundNow = Records.effective(Records.project(reel), reel);   // (2026-12-02) a louder or levelled voice: build again
        if (U.truthy(reel, Keys.FINAL) && (!String.valueOf(soundWas.get(Keys.VOICE_VOLUME)).equals(String.valueOf(soundNow.get(Keys.VOICE_VOLUME))) || !String.valueOf(soundWas.get(Keys.LOUDNESS)).equals(String.valueOf(soundNow.get(Keys.LOUDNESS))))) reel.put(Keys.FINAL_STALE, true);
        SceneElementFields.applyLists(reel, body, true);   // more templates for this video, and its own sound
        if (body.containsKey(Keys.CAPTIONS)) { if (body.get(Keys.CAPTIONS) == null) reel.remove(Keys.CAPTIONS); else reel.put(Keys.CAPTIONS, body.get(Keys.CAPTIONS)); }
        if (body.containsKey(VideoKeys.POSTED)) {   // posted somewhere by hand (another app or account): {where?, url?} or null
            Object pv = body.get(VideoKeys.POSTED);
            if (pv == null) reel.remove(VideoKeys.POSTED);
            else {
                Map<String, Object> pm = U.map(pv);
                String where = U.str(pm, Keys.WHERE).strip(), url = U.str(pm, Keys.URL).strip();   // checked above
                Map<String, Object> was = U.map(reel.get(VideoKeys.POSTED));
                reel.put(VideoKeys.POSTED, U.obj(Keys.AT, U.truthy(was, Keys.AT) ? U.str(was, Keys.AT) : U.stamp(), Keys.WHERE, where, Keys.URL, url));
            }
        }
        for (String k : List.of("title", "stage", "source_url", "credit")) if (body.containsKey(k)) reel.put(k, body.get(k));
        for (String f : AddOnData.videoFields()) if (body.containsKey(f)) { if (body.get(f) == null) reel.remove(f); else reel.put(f, body.get(f) instanceof List<?> l ? new ArrayList<Object>(l.stream().map(x -> (Object) U.clean(U.map(x))).toList()) : U.clean(U.map(body.get(f)))); }   // (a design: not a reason to build again)
        for (String k : List.of("crop", "brand", "audio", "background_music")) if (body.containsKey(k)) {
            if (body.get(k) == null) reel.remove(k); else reel.put(k, body.get(k));
            if (U.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
        }
        StoreSaves.saveReel(reel);
        if (body.containsKey(Keys.SCRIPT)) {
            reel.put(Keys.SCRIPT, body.get(Keys.SCRIPT) == null ? "" : U.str(body, Keys.SCRIPT));
            StoreSaves.saveScript(reel);
        }
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp delete(Map<String, Object> reel) throws IOException {
        Store.REELS.remove(U.str(reel, Keys.ID));
        List<Path> files = new ArrayList<>(List.of(VideoDao.dir(reel))), siteDirs = new ArrayList<>();
        try (var sites = Files.newDirectoryStream(VideoDao.downloadsRoot(), Files::isDirectory)) {
            for (Path siteDir : sites) {   // its originals, under whichever site
                Path d = siteDir.resolve(U.str(reel, Keys.FOLDER));
                if (Files.isDirectory(d)) { files.add(d); siteDirs.add(siteDir); }
            }
        } catch (IOException ignored) { /* nothing downloaded */ }
        files.addAll(AddOnData.reelFiles(reel));   // (2026-12-08) add-ons' own files of it (the film editor's uploads and frames)
        Bin.put(Keys.VIDEO, U.str(reel, Keys.TITLE), files, U.obj(Keys.ID, U.str(reel, Keys.ID), Keys.FOLDER, U.str(reel, Keys.FOLDER), Keys.PROJECT, U.str(reel, Keys.PROJECT)));   // into Recently deleted
        for (Path siteDir : siteDirs)
            try (var rest = Files.list(siteDir)) { if (rest.findAny().isEmpty()) Files.deleteIfExists(siteDir); } catch (IOException ignored) { /* stays */ }   // that site has no reels left
        return Resp.ok(U.obj(Keys.OK, true));
    }
}
