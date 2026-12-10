package pixelstudios.addons.filmeditor.export;

import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.addons.filmeditor.FilmEditor;
import pixelstudios.addons.filmeditor.projects.FilmProjects;
import pixelstudios.addons.filmeditor.reel.FilmReelDocument;
import pixelstudios.addons.filmeditor.reel.FilmReelOpenSave;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rendering with ffmpeg, and the saved versions. */
public final class FilmExport {
    public static void run(FilmExportJob.Job j, String key) {
        U.Run r;
        try { r = U.runLines(j.cmd(), (line) -> {
            if (line.startsWith("out_time_us=")) {
                try { long us = Long.parseLong(line.substring(12).strip()); if (us >= 0) FilmEditor.PROGRESS.put(key, U.obj("state", "working", "now", "Exporting", "percent", Math.min(99.0, 100 * us / 1e6 / j.total()))); }
                catch (NumberFormatException ignored) { /* N/A at the start */ }
            }
        });
        } finally { for (Path t : j.temps()) U.deleteQuietly(t); }   // (2026-12-08) its shape masks
        if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 600));
    }

    public static Resp exportReel(String rid) throws IOException { return renderReel(rid, null); }

    /** (2026-12-08, Ayan: "add a save option to the post production … visible on the clips editor > timeline > post
     *  production video, after the Final video"; he chose: keep versions, each can be deleted) POST
     *  /film-editor/reel/&lt;rid&gt;/save {name?}: the edit made into a video of its own, kept as a version
     *  (reel.post_saves, newest first: {id, name, file, duration, built}) in the video's post-production-saves/ folder.
     *  The Final video doesn't change. */
    public static Resp saveVersion(String rid, Map<String, Object> body) throws IOException {
        String name = U.str(body, "name").strip();
        if (name.length() > 80) return Resp.err(400, "Its name is at most 80 characters.");
        return renderReel(rid, name);
    }

    /** DELETE /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;: a saved version into Recently deleted (restoring it puts it back in the list). */
    public static Resp deleteVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            List<Object> list = new ArrayList<>(U.list(reel.get("post_saves")));
            Map<String, Object> gone = null;
            for (Object o : list) if (U.str(U.map(o), "id").equals(id)) gone = U.map(o);
            if (gone == null) return Resp.err(404, "That saved version isn't there any more.");
            list.remove(gone);
            if (list.isEmpty()) reel.remove("post_saves"); else reel.put("post_saves", list);
            StoreSaves.saveReel(reel);
            Bin.put("post-save", "“" + U.str(gone, "name") + "” (post production of “" + U.str(reel, "title") + "”)", List.of(Config.UD.resolve(U.str(gone, "file"))), U.obj("reel", rid, "save", new LinkedHashMap<>(gone)));
            return Resp.ok(U.obj("reel", Model.reelOut(reel)));
        }
    }

    /** POST /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;/reveal: shown in Finder. */
    public static Resp revealVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            for (Object o : U.list(reel == null ? null : reel.get("post_saves")))
                if (U.str(U.map(o), "id").equals(id)) { U.run("open", "-R", Config.UD.resolve(U.str(U.map(o), "file")).toString()); return Resp.ok(U.obj("ok", true)); }
        }
        return Resp.err(404, "That saved version isn't there any more.");
    }

    /** The edit made into a video: the Final video (saveName null: ⬇ Export) or a saved version (💾 Save). */
    static Resp renderReel(String rid, String saveName) throws IOException {
        String key = "reel:" + rid;
        if (FilmEditor.PROGRESS.containsKey(key) || !FilmEditor.BUSY.add(key)) return Resp.err(409, "It's already busy (getting scenes ready or exporting).");
        try { return renderReel(rid, saveName, key); } finally { FilmEditor.BUSY.remove(key); }
    }

    static Resp renderReel(String rid, String saveName, String key) throws IOException {
        List<FilmReelDocument.Scene> scenes;
        try { scenes = FilmReelDocument.scenes(rid); }
        catch (IllegalArgumentException e) { return Resp.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Resp.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        Map<String, Object> doc;
        Map<String, FilmExportJob.Src> srcs;
        Path out, tmp;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Path f = FilmEditor.reelDoc(reel);
            doc = Files.isRegularFile(f) ? StoreFiles.readJson(f) : FilmReelDocument.laidOut(reel, scenes);
            // (code review 2026-12-08 #19) a scene remade or taken out since the editor opened: say so, rather than
            // exporting something different from the preview
            String was = FilmReelOpenSave.sceneState(doc, scenes);
            List<Object> notes = new ArrayList<>();
            FilmReelOpenSave.follow(doc, scenes, notes);
            if (!was.equals(FilmReelOpenSave.sceneState(doc, scenes))) {
                List<String> said = new ArrayList<>();
                for (Object n : notes) if (!String.valueOf(n).startsWith("New in the video")) said.add(String.valueOf(n));
                return Resp.err(409, "The video changed since the editor opened" + (said.isEmpty() ? "" : " (" + String.join(" ", said) + ")") + ": close the editor and open it again to see it, then export.");
            }
            Map<String, Path> files = new LinkedHashMap<>();
            for (FilmReelDocument.Scene s : scenes) files.put(s.cid(), s.file());
            if (saveName == null) {
                out = VideoDao.dir(reel).resolve("post-production.mp4");
                tmp = VideoDao.dir(reel).resolve(".post-production-" + U.hex(3) + ".making.mp4");
            } else {
                Path dir = VideoDao.dir(reel).resolve("post-production-saves");
                Files.createDirectories(dir);
                String n = U.slug(saveName.isEmpty() ? "version" : saveName, "version");
                out = dir.resolve(n + "-" + U.hex(3) + ".mp4");
                tmp = dir.resolve(".making-" + U.hex(3) + ".mp4");
            }
            srcs = FilmExportJob.sources(doc, "video-" + rid, files);
        }
        FilmExportJob.Job job;
        try { job = FilmExportJob.job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Resp.err(500, "A shape couldn't be made: " + e.getMessage()); }
        FilmEditor.PROGRESS.put(key, U.obj("state", "working", "now", saveName == null ? "Exporting" : "Saving", "percent", 0.0));
        try { run(job, key); }
        catch (RuntimeException e) { U.deleteQuietly(tmp); return Resp.err(500, (saveName == null ? "The export" : "Saving") + " failed: " + e.getMessage()); }
        finally { FilmEditor.PROGRESS.remove(key); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) { U.deleteQuietly(tmp); return Resp.err(409, "The video was deleted while it was exported."); }
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
            if (saveName != null) {   // a version of its own: the Final video stays as it is
                List<Object> list = new ArrayList<>(U.list(reel.get("post_saves")));
                Map<String, Object> v = U.obj("id", "ps-" + U.hex(3), "name", saveName.isEmpty() ? "Version " + (list.size() + 1) : saveName, "file", UserData.relative(out),
                        "duration", Probe.duration(out), "built", U.stamp());
                list.add(0, v);
                reel.put("post_saves", list);
                StoreSaves.saveReel(reel);
                return Resp.ok(FilmProjects.warned(U.obj("save", v, "reel", Model.reelOut(reel)), FilmExportJob.leftOut(doc, srcs)));
            }
            reel.put("post", U.obj("file", UserData.relative(out), "duration", Probe.duration(out), "built", U.stamp(), "use", true));
            useEdited(reel);
            StoreSaves.saveReel(reel);
            return Resp.ok(FilmProjects.warned(U.obj("post", reel.get("post"), "reel", Model.reelOut(reel)), FilmExportJob.leftOut(doc, srcs)));
        }
    }

    /** The edited video becomes the Final video; the compiled one is kept as final_compiled. Under the lock. */
    static void useEdited(Map<String, Object> reel) {
        Map<String, Object> post = U.map(reel.get("post"));
        if (!U.str(reel, "final").equals(U.str(post, "file"))) {
            if (U.truthy(reel, "final")) reel.put("final_compiled", U.obj("file", reel.get("final"), "duration", reel.get("final_duration"), "built", reel.get("final_built"), "stale", U.truthy(reel, "final_stale")));
            reel.put("final", U.str(post, "file"));
        }
        reel.put("final_duration", U.num(post, "duration"));
        reel.put("final_built", U.str(post, "built"));
        reel.put("final_stale", false);
        if (!U.truthy(reel, "final_format")) reel.put("final_format", Records.projectFormat(Records.project(reel)));
        post.put("use", true);
        post.remove("stale");
        captionsFollow(reel);
    }

    /** A captioned version is current only while the Final video is the one it was made from (its "from"); older ones without it go out of date. */
    static void captionsFollow(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (!U.truthy(cap, "file")) return;
        cap.put("stale", !U.str(cap, "from").equals(Captions.captionSource(reel)));
        reel.put("captioned", cap);
    }

    public static Resp use(String rid, boolean edited) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Map<String, Object> post = U.map(reel.get("post"));
            if (edited) {
                if (!U.truthy(post, "file") || !Files.isRegularFile(Config.UD.resolve(U.str(post, "file")))) return Resp.err(400, "There's no edited video yet: export it first.");
                useEdited(reel);
            } else {
                Map<String, Object> c = U.map(reel.get("final_compiled"));
                if (!U.truthy(c, "file")) return Resp.err(400, "There's no compiled video to go back to: press Compile.");
                reel.put("final", c.get("file"));
                reel.put("final_duration", c.get("duration"));
                reel.put("final_built", c.get("built"));
                reel.put("final_stale", U.truthy(c, "stale"));
                reel.remove("final_compiled");
                post.put("use", false);
                captionsFollow(reel);
            }
            StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("reel", Model.reelOut(reel)));
        }
    }
}
