package pixelstudios.addons.filmeditor.service;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import pixelstudios.http.Response;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.Bin;
import pixelstudios.store.Records;
import pixelstudios.videos.Media;
import pixelstudios.videos.VideoBuild;
import pixelstudios.config.Config;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmScene;
import pixelstudios.addons.filmeditor.api.ReelEditService;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.validation.FilmDocumentCheck;
import pixelstudios.addons.filmeditor.reel.FilmReelDocument;
import pixelstudios.addons.filmeditor.reel.FilmReelVoices;
import pixelstudios.addons.filmeditor.reel.FilmTracks;
import pixelstudios.addons.filmeditor.reel.FilmReelFollow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Opening and saving a studio video's edit. */
public final class ReelEditServiceImpl implements ReelEditService {
    @Override public Response open(String rid) throws IOException {
        List<FilmScene> scenes;
        try { scenes = FilmReelDocument.scenes(rid); }
        catch (IllegalArgumentException e) { return Response.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Response.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            Path f = FilmDao.reelDoc(reel);
            boolean saved = Files.isRegularFile(f);
            Map<String, Object> doc = saved ? FilmDao.read(f) : FilmReelDocument.laidOut(reel, scenes);
            List<Object> notes = new ArrayList<>();
            if (saved) {
                String before = Json.write(FilmDocumentCheck.clean(doc));
                FilmReelFollow.follow(doc, scenes, notes);
                FilmReelVoices.addVoices(doc, reel, notes);   // (2026-12-08) voices the video has now that the edit never had
                FilmTracks.untangle(doc);   // an edit from before 2026-12-08 may have two pieces at once on a track
                if (!before.equals(Json.write(FilmDocumentCheck.clean(doc)))) FilmDao.write(f, FilmDocumentCheck.clean(doc));   // a new scene is pointed out once; new voices kept
            }
            List<Object> vb = new ArrayList<>();   // (2026-12-08) every voice of every scene, for the bin's 🎙 Voices
            {
                Map<String, Object> project = Records.project(reel);
                List<Map<String, Object>> rd = FilmReelDocument.ready(reel);
                List<VideoBuild.Part> pts = new ArrayList<>();
                for (Map<String, Object> c : rd) pts.add(new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION), Brand.effective(project, reel, c), Util.map(c.get(Keys.EDIT))));
                Map<String, String> names = new HashMap<>();
                Map<String, Double> lens = new HashMap<>();
                for (FilmScene s : scenes) { names.put(s.cid(), s.name()); lens.put(s.cid(), s.len()); }
                for (FilmReelVoices.Voc v : FilmReelVoices.voices(rd, pts)) { Map<String, Object> a = Store.AUDIO.get(v.audio());
                    Map<String, Object> e = Util.obj(Keys.KEY, v.key(), Keys.AUDIO, v.audio(), Keys.NAME, Util.str(a, Keys.NAME), Keys.SCENE, names.getOrDefault(v.cid(), ""), FilmEditorKeys.LEN, Util.round3(FilmReelDocument.audioLen(a)), Keys.URL, "user-data/" + Util.str(a, Keys.FILE));
                    if (!v.fits()) { e.put(FilmEditorKeys.OUTSIDE, v.t() < 0 ? "trimmed" : "after"); e.put(Keys.AT, Util.round3(v.t())); e.put(FilmEditorKeys.SCENE_LEN, Util.round3(lens.getOrDefault(v.cid(), 0.0))); }
                    vb.add(e); }
            }
            List<Object> sc = new ArrayList<>();
            for (FilmScene s : scenes) sc.add(Util.obj(Keys.ID, s.cid(), Keys.NAME, s.name(), Keys.URL, FilmDao.url(s.file()), FilmEditorKeys.LEN, Util.round3(s.len()), Keys.SOUND, s.sound()));
            return Response.ok(Util.obj(Keys.DOC, doc, Keys.SCENES, sc, Keys.SAVED, saved, Keys.NOTES, notes, Keys.POST, reel.get(Keys.POST), Keys.FINAL_COMPILED, reel.get(Keys.FINAL_COMPILED),
                    Keys.CATALOG, FilmReelFollow.catalog(doc), FilmEditorKeys.SPACE, "video-" + rid, Keys.VOICES, vb, FilmEditorKeys.SAVES, reel.get(Keys.POST_SAVES) == null ? List.of() : reel.get(Keys.POST_SAVES)));
        }
    }

    @Override public Response save(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            Map<String, Object> doc = Util.map(body.get(Keys.DOC));
            String bad = FilmDocumentCheck.error(doc, "video-" + rid, true);
            if (bad != null) return Response.err(400, bad);
            FilmTracks.untangle(doc);   // (2026-12-08) the page never makes overlaps; one sent anyway goes on another track
            FilmDao.write(FilmDao.reelDoc(reel), FilmDocumentCheck.clean(doc));
            if (Util.truthy(Util.map(reel.get(Keys.POST)), Keys.FILE) && !Util.truthy(Util.map(reel.get(Keys.POST)), Keys.STALE)) { Util.map(reel.get(Keys.POST)).put(Keys.STALE, true); StoreSaves.saveReel(reel); }
            return Response.ok(Util.obj(Keys.SAVED, true));
        }
    }

    @Override public Response forget(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "That video isn't there any more.");
            Path f = FilmDao.reelDoc(reel);
            Map<String, Object> was = Files.isRegularFile(f) ? FilmDao.read(f) : null;
            // (code review 2026-12-08 #7) the edit list goes to Recently deleted (restoring it brings the edit back)
            if (Files.isRegularFile(f)) Bin.put(Keys.FILE, "Post production edit of “" + Util.str(reel, Keys.TITLE) + "”", List.of(f), Util.obj());
            StoreFiles.forget(f);
            return Response.ok(Util.obj(Keys.WAS, was));
        }
    }
}
