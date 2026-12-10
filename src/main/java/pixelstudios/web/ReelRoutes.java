package pixelstudios.web;

import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.addons.AddOnData;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Clips;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Brand;
import pixelstudios.imports.Import;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.projects.ToProject;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Videos and their clips. */
public final class ReelRoutes {
    /** The answer to New/Edit project: the project, with recropping false (nothing already made changes: its videos
     *  kept the shape, crop and watermark they had) and videos_kept (how many existing videos kept their settings). */
    public static Map<String, Object> projectAnswer(Map<String, Object> p, int kept) {
        Map<String, Object> out = new LinkedHashMap<>(p);
        out.put("recropping", false);
        out.put("videos_kept", kept);
        return out;
    }

    // ------------------------------------------------------------ videos (reels) and their clips

    public static Resp reels(Req q) throws IOException {
        Map<String, Object> body = q.body();
        List<String> parts = q.parts();
        if (q.is("POST", "reels")) {
            Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
            if (project == null) return Resp.err(400, "Unknown project_id");
            String badText = ProjectValidator.reelTextError(body, true);
            if (badText != null) return Resp.err(400, badText + ".");
            String title = U.str(body, "title").strip();
            if (title.isEmpty()) title = "Untitled reel";
            String stage = body.containsKey("stage") ? U.str(body, "stage") : "making";
            if (!List.of("script", "making").contains(stage)) return Resp.err(400, "stage must be 'script' or 'making'");
            List<Object> scenes = U.list(body.get(body.containsKey("scenes") ? "scenes" : "prompts"));
            String badScene = Scenes.scenesError(scenes, body.get("images"));
            if (badScene == null) badScene = Scenes.videoError(body);
            if (badScene == null) badScene = SceneListsValidator.error(body, true);
            if (badScene != null) return Resp.err(400, badScene);
            String rid = U.newId("r");
            Map<String, Object> publish = new LinkedHashMap<>();
            for (String p : Store.PLATFORMS) publish.put(p, new LinkedHashMap<>());
            List<Object> clips = new ArrayList<>();
            for (Object prompt : scenes) clips.add(Scenes.clipFrom(prompt));
            Map<String, Object> reel = U.obj("id", rid, "folder", U.slug(title, "reel") + "--" + rid.substring(2), "project", project.get("id"),
                    "title", title, "stage", stage, "created", U.stamp(), "clips", clips, "final", "",
                    "script", body.get("script") == null ? "" : U.str(body, "script"), "publish", publish);
            for (String k : List.of("source_url", "credit")) if (body.containsKey(k)) reel.put(k, U.str(body, k).strip());   // clipping projects
            Scenes.applyVideo(reel, body);   // language, voice, subtitles, template, music mood, scene maker and camera
            SceneElementFields.applyLists(reel, body, true);
            Scenes.linkStory(reel, body.get("images"));   // its characters, places and things, matched to each scene
            AudioMix.assignPicks(project, reel);   // the next music and thumbnail picture from the project's pools
            Store.REELS.put(rid, reel);
            for (Map<String, Object> c : U.maps(clips)) StoreSaves.saveClip(reel, c);
            StoreSaves.saveReel(reel);
            StoreSaves.saveScript(reel);
            return Resp.ok(Model.reelOut(reel));
        }
        if (parts.size() < 2 || !parts.get(0).equals("reels")) return null;
        Map<String, Object> reel = Store.REELS.get(parts.get(1));
        if (reel == null) return Resp.err(404, "Reel not found");
        List<String> sub = parts.subList(2, parts.size());
        Resp thumb = Extras.thumbRoute(q, reel, sub);
        if (thumb == null) thumb = Captions.captionRoute(q, reel, sub);
        if (thumb == null) thumb = Story.route(q, reel, sub);
        if (thumb == null) thumb = ToProject.route(q, reel, sub);   // (2026-12-08) a video's card moved to its project
        if (thumb == null) thumb = Import.route(q, reel, sub);   // the whole video as one JSON document (⤓ Import, ⤒ Export)
        if (thumb != null) return thumb;
        if (sub.isEmpty() && q.method().equals("POST")) {
            String badText = ProjectValidator.reelTextError(body, false);
            if (badText != null) return Resp.err(400, badText + ".");
            if (body.get("stage") != null && !List.of("script", "making").contains(U.str(body, "stage")))
                return Resp.err(400, "stage must be 'script' or 'making'");
            if (body.get("crop") != null) {   // one crop for every clip of this video ("the same size"), null = the project's
                String bad = Model.cropError(U.map(body.get("crop")));
                if (bad != null) return Resp.err(400, "Crop: " + bad);
            }
            String badMark = Brand.error(body.get("brand"));
            if (badMark != null) return Resp.err(400, "Watermark: " + badMark);
            String badAudio = AudioMix.audioError(body.get("audio"));
            if (badAudio != null) return Resp.err(400, "Audio: " + badAudio);
            String badBg = AudioMix.backgroundError(body.get("background_music"));
            if (badBg != null) return Resp.err(400, "Background music: " + badBg);
            String badVideo = Scenes.videoError(body);
            if (badVideo == null) badVideo = SceneListsValidator.error(body, true);
            if (badVideo != null) return Resp.err(400, badVideo);
            // (code review 2026-12-08 #12) every check before the first change: a refused edit changes nothing
            for (String f : AddOnData.videoFields()) if (body.containsKey(f) && body.get(f) != null) {   // (2026-12-09) an add-on's own field of a video (the cover maker's cover)
                String badF = AddOnData.videoFieldError(f, body.get(f));
                if (badF != null) return Resp.err(400, badF);
            }
            if (body.containsKey("captions") && body.get("captions") != null && !List.of("none", "site").contains(U.str(body, "captions")))
                return Resp.err(400, "captions must be \"none\", \"site\" or null (the project's choice)");
            if (body.get("posted") != null) {
                Object pv = body.get("posted");
                Map<String, Object> pm = U.map(pv);
                String where = U.str(pm, "where").strip(), url = U.str(pm, "url").strip();
                if (!(pv instanceof Map) || where.length() > 60 || (!url.isEmpty() && !url.matches("https?://\\S{3,500}"))) return Resp.err(400, "posted is {where?: at most 60 characters, url?: https://…} or null");
            }
            Map<String, Object> soundWas = Records.effective(Records.project(reel), reel);
            Scenes.applyVideo(reel, body);
            Map<String, Object> soundNow = Records.effective(Records.project(reel), reel);   // (2026-12-02) a louder or levelled voice: build again
            if (U.truthy(reel, "final") && (!String.valueOf(soundWas.get("voice_volume")).equals(String.valueOf(soundNow.get("voice_volume"))) || !String.valueOf(soundWas.get("loudness")).equals(String.valueOf(soundNow.get("loudness"))))) reel.put("final_stale", true);
            SceneElementFields.applyLists(reel, body, true);   // more templates for this video, and its own sound
            if (body.containsKey("captions")) { if (body.get("captions") == null) reel.remove("captions"); else reel.put("captions", body.get("captions")); }
            if (body.containsKey("posted")) {   // posted somewhere by hand (another app or account): {where?, url?} or null
                Object pv = body.get("posted");
                if (pv == null) reel.remove("posted");
                else {
                    Map<String, Object> pm = U.map(pv);
                    String where = U.str(pm, "where").strip(), url = U.str(pm, "url").strip();   // checked above
                    Map<String, Object> was = U.map(reel.get("posted"));
                    reel.put("posted", U.obj("at", U.truthy(was, "at") ? U.str(was, "at") : U.stamp(), "where", where, "url", url));
                }
            }
            for (String k : List.of("title", "stage", "source_url", "credit")) if (body.containsKey(k)) reel.put(k, body.get(k));
            for (String f : AddOnData.videoFields()) if (body.containsKey(f)) { if (body.get(f) == null) reel.remove(f); else reel.put(f, body.get(f) instanceof List<?> l ? new ArrayList<Object>(l.stream().map(x -> (Object) U.clean(U.map(x))).toList()) : U.clean(U.map(body.get(f)))); }   // (a design: not a reason to build again)
            for (String k : List.of("crop", "brand", "audio", "background_music")) if (body.containsKey(k)) {
                if (body.get(k) == null) reel.remove(k); else reel.put(k, body.get(k));
                if (U.truthy(reel, "final")) reel.put("final_stale", true);
            }
            StoreSaves.saveReel(reel);
            if (body.containsKey("script")) {
                reel.put("script", body.get("script") == null ? "" : U.str(body, "script"));
                StoreSaves.saveScript(reel);
            }
            return Resp.ok(Model.reelOut(reel));
        }
        if (sub.isEmpty() && q.method().equals("DELETE")) {
            Store.REELS.remove(U.str(reel, "id"));
            List<Path> files = new ArrayList<>(List.of(Store.reelDir(reel))), siteDirs = new ArrayList<>();
            try (var sites = Files.newDirectoryStream(Config.UD.resolve("downloads"), Files::isDirectory)) {
                for (Path siteDir : sites) {   // its originals, under whichever site
                    Path d = siteDir.resolve(U.str(reel, "folder"));
                    if (Files.isDirectory(d)) { files.add(d); siteDirs.add(siteDir); }
                }
            } catch (IOException ignored) { /* nothing downloaded */ }
            files.addAll(AddOnData.reelFiles(reel));   // (2026-12-08) add-ons' own files of it (the film editor's uploads and frames)
            Bin.put("video", U.str(reel, "title"), files, U.obj("id", U.str(reel, "id"), "folder", U.str(reel, "folder"), "project", U.str(reel, "project")));   // into Recently deleted
            for (Path siteDir : siteDirs)
                try (var rest = Files.list(siteDir)) { if (rest.findAny().isEmpty()) Files.deleteIfExists(siteDir); } catch (IOException ignored) { /* stays */ }   // that site has no reels left
            return Resp.ok(U.obj("ok", true));
        }
        return Clips.route(q, reel, sub);
    }
}
