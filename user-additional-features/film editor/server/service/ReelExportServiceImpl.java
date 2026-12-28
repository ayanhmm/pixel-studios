package pixelstudios.addons.filmeditor.service;

import pixelstudios.util.Desktop;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Probe;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.Bin;
import pixelstudios.store.Records;
import pixelstudios.store.dao.UserData;
import pixelstudios.videos.Model;
import pixelstudios.videos.Captions;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.SceneMusic;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.config.Config;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.FilmScene;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.RenderJob;
import pixelstudios.addons.filmeditor.api.ReelExportService;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.addons.filmeditor.export.FilmRender;
import pixelstudios.addons.filmeditor.reel.FilmReelDocument;
import pixelstudios.addons.filmeditor.reel.FilmReelFollow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exporting a studio video's edit, and the saved versions. */
public final class ReelExportServiceImpl implements ReelExportService {
    @Override public Response export(String rid) throws IOException { return renderReel(rid, null); }

    /** (2026-12-08, owner: "add a save option to the post production … visible on the clips editor > timeline > post
     *  production video, after the Final video"; he chose: keep versions, each can be deleted) POST
     *  /film-editor/reel/&lt;rid&gt;/save {name?}: the edit made into a video of its own, kept as a version
     *  (reel.post_saves, newest first: {id, name, file, duration, built}) in the video's post-production-saves/ folder.
     *  The Final video doesn't change. */
    @Override public Response saveVersion(String rid, Map<String, Object> body) throws IOException {
        String name = Util.str(body, Keys.NAME).strip();
        if (name.length() > 80) return Response.err(400, "Its name is at most 80 characters.");
        return renderReel(rid, name);
    }

    /** DELETE /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;: a saved version into Recently deleted (restoring it puts it back in the list). */
    @Override public Response deleteVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            List<Object> list = new ArrayList<>(Util.list(reel.get(Keys.POST_SAVES)));
            Map<String, Object> gone = null;
            for (Object o : list) if (Util.str(Util.map(o), Keys.ID).equals(id)) gone = Util.map(o);
            if (gone == null) return Response.err(404, "That saved version isn't there any more.");
            list.remove(gone);
            if (list.isEmpty()) reel.remove(Keys.POST_SAVES); else reel.put(Keys.POST_SAVES, list);
            StoreSaves.saveReel(reel);
            Bin.put("post-save", "“" + Util.str(gone, Keys.NAME) + "” (post production of “" + Util.str(reel, Keys.TITLE) + "”)", List.of(Config.ud().resolve(Util.str(gone, Keys.FILE))), Util.obj(Keys.REEL, rid, Keys.SAVE, new LinkedHashMap<>(gone)));
            return Response.ok(Util.obj(Keys.REEL, Model.reelOut(reel)));
        }
    }

    /** POST /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;/reveal: shown in Finder. */
    @Override public Response revealVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            for (Object o : Util.list(reel == null ? null : reel.get(Keys.POST_SAVES)))
                if (Util.str(Util.map(o), Keys.ID).equals(id)) { Desktop.show(Config.ud().resolve(Util.str(Util.map(o), Keys.FILE))); return Response.ok(Util.obj(Keys.OK, true)); }
        }
        return Response.err(404, "That saved version isn't there any more.");
    }

    /** The edit made into a video: the Final video (saveName null: ⬇ Export) or a saved version (💾 Save). */
    private Response renderReel(String rid, String saveName) throws IOException {
        String key = "reel:" + rid;
        if (FilmProgress.PROGRESS.containsKey(key) || !FilmProgress.claim(key)) return Response.err(409, "It's already busy (getting scenes ready or exporting).");
        try { return renderReel(rid, saveName, key); } finally { FilmProgress.release(key); }
    }

    private Response renderReel(String rid, String saveName, String key) throws IOException {
        List<FilmScene> scenes;
        try { scenes = FilmReelDocument.scenes(rid); }
        catch (IllegalArgumentException e) { return Response.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Response.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        Map<String, Object> doc;
        Map<String, PieceSource> srcs;
        Path out, tmp;
        String eqFilters;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            Path f = FilmDao.reelDoc(reel);
            doc = Files.isRegularFile(f) ? FilmDao.read(f) : FilmReelDocument.laidOut(reel, scenes);
            // (code review 2026-12-08 #19) a scene remade or taken out since the editor opened: say so, rather than
            // exporting something different from the preview
            String was = FilmReelFollow.sceneState(doc, scenes);
            List<Object> notes = new ArrayList<>();
            FilmReelFollow.follow(doc, scenes, notes);
            if (!was.equals(FilmReelFollow.sceneState(doc, scenes))) {
                List<String> said = new ArrayList<>();
                for (Object n : notes) if (!String.valueOf(n).startsWith("New in the video")) said.add(String.valueOf(n));
                return Response.err(409, "The video changed since the editor opened" + (said.isEmpty() ? "" : " (" + String.join(" ", said) + ")") + ": close the editor and open it again to see it, then export.");
            }
            Map<String, Path> files = new LinkedHashMap<>();
            for (FilmScene s : scenes) files.put(s.cid(), s.file());
            if (saveName == null) {
                out = VideoFiles.get().dir(reel).resolve("post-production.mp4");
                tmp = VideoFiles.get().dir(reel).resolve(".post-production-" + Util.hex(3) + ".making.mp4");
            } else {
                Path dir = VideoFiles.get().dir(reel).resolve("post-production-saves");
                Files.createDirectories(dir);
                String n = Util.slug(saveName.isEmpty() ? "version" : saveName, "version");
                out = dir.resolve(n + "-" + Util.hex(3) + ".mp4");
                tmp = dir.resolve(".making-" + Util.hex(3) + ".mp4");
            }
            srcs = FilmExportJob.sources(doc, "video-" + rid, files);
            // (2026-12-18) the video's equaliser (its Setup → Voice), as Compile puts it on: a video finished here keeps it
            eqFilters = AudioMix.equaliserFilters(Records.effective(Records.project(reel), reel));
        }
        RenderJob job;
        try { job = FilmExportJob.job(doc, srcs, tmp, eqFilters); } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Response.err(500, "A shape couldn't be made: " + e.getMessage()); }
        FilmProgress.put(key, Util.obj(Keys.STATE, "working", Keys.NOW, saveName == null ? "Exporting" : "Saving", Keys.PERCENT, 0.0));
        try { FilmRender.run(job, key); }
        catch (RuntimeException e) { Util.deleteQuietly(tmp); return Response.err(500, (saveName == null ? "The export" : "Saving") + " failed: " + e.getMessage()); }
        finally { FilmProgress.remove(key); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) { Util.deleteQuietly(tmp); return Response.err(409, "The video was deleted while it was exported."); }
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
            if (saveName != null) {   // a version of its own: the Final video stays as it is
                List<Object> list = new ArrayList<>(Util.list(reel.get(Keys.POST_SAVES)));
                Map<String, Object> v = Util.obj(Keys.ID, "ps-" + Util.hex(3), Keys.NAME, saveName.isEmpty() ? "Version " + (list.size() + 1) : saveName, Keys.FILE, UserData.relative(out),
                        Keys.DURATION, Probe.duration(out), Keys.BUILT, Util.stamp());
                list.add(0, v);
                reel.put(Keys.POST_SAVES, list);
                StoreSaves.saveReel(reel);
                return Response.ok(FilmProjectServiceImpl.warned(Util.obj(Keys.SAVE, v, Keys.REEL, Model.reelOut(reel)), FilmExportJob.leftOut(doc, srcs)));
            }
            reel.put(Keys.POST, Util.obj(Keys.FILE, UserData.relative(out), Keys.DURATION, Probe.duration(out), Keys.BUILT, Util.stamp(), Keys.USE, true));
            useEdited(reel);
            StoreSaves.saveReel(reel);
            return Response.ok(FilmProjectServiceImpl.warned(Util.obj(Keys.POST, reel.get(Keys.POST), Keys.REEL, Model.reelOut(reel)), FilmExportJob.leftOut(doc, srcs)));
        }
    }

    /** The edited video becomes the Final video; the compiled one is kept as final_compiled. Under the lock. */
    private static void useEdited(Map<String, Object> reel) {
        Map<String, Object> post = Util.map(reel.get(Keys.POST));
        if (!Util.str(reel, Keys.FINAL).equals(Util.str(post, Keys.FILE))) {
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_COMPILED, Util.obj(Keys.FILE, reel.get(Keys.FINAL), Keys.DURATION, reel.get(Keys.FINAL_DURATION), Keys.BUILT, reel.get(Keys.FINAL_BUILT), Keys.STALE, Util.truthy(reel, Keys.FINAL_STALE), VideoKeys.FINAL_MUSIC, Util.str(reel, VideoKeys.FINAL_MUSIC)));
            reel.put(Keys.FINAL, Util.str(post, Keys.FILE));
        }
        reel.put(Keys.FINAL_DURATION, Util.num(post, Keys.DURATION));
        reel.put(Keys.FINAL_BUILT, Util.str(post, Keys.BUILT));
        reel.put(Keys.FINAL_STALE, false);
        reel.put(VideoKeys.FINAL_MUSIC, SceneMusic.said(reel));   // (2026-12-28) current with its Audio cards as they are
        if (!Util.truthy(reel, Keys.FINAL_FORMAT)) reel.put(Keys.FINAL_FORMAT, Records.projectFormat(Records.project(reel)));
        post.put(Keys.USE, true);
        post.remove(Keys.STALE);
        captionsFollow(reel);
    }

    /** A captioned version is current only while the Final video is the one it was made from (its "from"); older ones without it go out of date. */
    private static void captionsFollow(Map<String, Object> reel) {
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        if (!Util.truthy(cap, Keys.FILE)) return;
        cap.put(Keys.STALE, !Util.str(cap, Keys.FROM).equals(Captions.captionSource(reel)));
        reel.put(Keys.CAPTIONED, cap);
    }

    @Override public Response use(String rid, boolean edited) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            Map<String, Object> post = Util.map(reel.get(Keys.POST));
            if (edited) {
                if (!Util.truthy(post, Keys.FILE) || !Files.isRegularFile(Config.ud().resolve(Util.str(post, Keys.FILE)))) return Response.err(400, "There's no edited video yet: export it first.");
                useEdited(reel);
            } else {
                Map<String, Object> c = Util.map(reel.get(Keys.FINAL_COMPILED));
                if (!Util.truthy(c, Keys.FILE)) return Response.err(400, "There's no compiled video to go back to: press Compile.");
                reel.put(Keys.FINAL, c.get(Keys.FILE));
                reel.put(Keys.FINAL_DURATION, c.get(Keys.DURATION));
                reel.put(Keys.FINAL_BUILT, c.get(Keys.BUILT));
                reel.put(Keys.FINAL_STALE, Util.truthy(c, Keys.STALE));
                reel.put(VideoKeys.FINAL_MUSIC, Util.str(c, VideoKeys.FINAL_MUSIC));
                reel.remove(Keys.FINAL_COMPILED);
                post.put(Keys.USE, false);
                captionsFollow(reel);
            }
            StoreSaves.saveReel(reel);
            return Response.ok(Util.obj(Keys.REEL, Model.reelOut(reel)));
        }
    }
}
