package pixelstudios.addons.filmeditor.reel;

import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.util.Keys;
import pixelstudios.videos.VideoBuild;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.addons.filmeditor.FilmEditor;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.addons.filmeditor.validation.FilmDocCheck;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Media;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Opening and saving a studio video's edit. */
public final class FilmReelOpenSave {
    public static Resp openReel(String rid) throws IOException {
        List<FilmReelDocument.Scene> scenes;
        try { scenes = FilmReelDocument.scenes(rid); }
        catch (IllegalArgumentException e) { return Resp.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Resp.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Path f = FilmEditor.reelDoc(reel);
            boolean saved = Files.isRegularFile(f);
            Map<String, Object> doc = saved ? StoreFiles.readJson(f) : FilmReelDocument.laidOut(reel, scenes);
            List<Object> notes = new ArrayList<>();
            if (saved) {
                String before = Json.write(FilmDocCheck.clean(doc));
                follow(doc, scenes, notes);
                FilmReelVoices.addVoices(doc, reel, notes);   // (2026-12-08) voices the video has now that the edit never had
                FilmReelDocument.untangle(doc);   // an edit from before 2026-12-08 may have two pieces at once on a track
                if (!before.equals(Json.write(FilmDocCheck.clean(doc)))) StoreFiles.writeJson(f, FilmDocCheck.clean(doc));   // a new scene is pointed out once; new voices kept
            }
            List<Object> vb = new ArrayList<>();   // (2026-12-08) every voice of every scene, for the bin's 🎙 Voices
            {
                Map<String, Object> project = Records.project(reel);
                List<Map<String, Object>> rd = FilmReelDocument.ready(reel);
                List<VideoBuild.Part> pts = new ArrayList<>();
                for (Map<String, Object> c : rd) pts.add(new VideoBuild.Part(Config.UD.resolve(U.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), U.num(c, Keys.DURATION), Brand.effective(project, reel, c), U.map(c.get(Keys.EDIT))));
                Map<String, String> names = new HashMap<>();
                Map<String, Double> lens = new HashMap<>();
                for (FilmReelDocument.Scene s : scenes) { names.put(s.cid(), s.name()); lens.put(s.cid(), s.len()); }
                for (FilmReelVoices.Voc v : FilmReelVoices.voices(rd, pts)) { Map<String, Object> a = Store.AUDIO.get(v.audio());
                    Map<String, Object> e = U.obj(Keys.KEY, v.key(), Keys.AUDIO, v.audio(), Keys.NAME, U.str(a, Keys.NAME), Keys.SCENE, names.getOrDefault(v.cid(), ""), FilmEditorKeys.LEN, U.round3(FilmReelDocument.audioLen(a)), Keys.URL, "user-data/" + U.str(a, Keys.FILE));
                    if (!v.fits()) { e.put(FilmEditorKeys.OUTSIDE, v.t() < 0 ? "trimmed" : "after"); e.put(Keys.AT, U.round3(v.t())); e.put(FilmEditorKeys.SCENE_LEN, U.round3(lens.getOrDefault(v.cid(), 0.0))); }
                    vb.add(e); }
            }
            List<Object> sc = new ArrayList<>();
            for (FilmReelDocument.Scene s : scenes) sc.add(U.obj(Keys.ID, s.cid(), Keys.NAME, s.name(), Keys.URL, FilmEditor.url(s.file()), FilmEditorKeys.LEN, U.round3(s.len()), Keys.SOUND, s.sound()));
            return Resp.ok(U.obj(Keys.DOC, doc, Keys.SCENES, sc, Keys.SAVED, saved, Keys.NOTES, notes, Keys.POST, reel.get(Keys.POST), Keys.FINAL_COMPILED, reel.get(Keys.FINAL_COMPILED),
                    Keys.CATALOG, catalog(doc), FilmEditorKeys.SPACE, "video-" + rid, Keys.VOICES, vb, FilmEditorKeys.SAVES, reel.get(Keys.POST_SAVES) == null ? List.of() : reel.get(Keys.POST_SAVES)));
        }
    }

    /** (Ayan's choice) a scene rebuilt since the edit was made keeps its place and trims where they still fit; a scene
     *  that's gone is marked so (left out of the export). */
    /** Each scene piece's length of its scene (follow changes it when the scene was remade), and the scenes on the timeline
     *  that the editor saw when it opened (scenes_seen) but the video hasn't got now. A scene already gone when it opened
     *  isn't counted: the editor showed it as left out. */
    public static String sceneState(Map<String, Object> doc, List<FilmReelDocument.Scene> scenes) {
        Set<String> now = new HashSet<>(), seen = new HashSet<>();
        for (FilmReelDocument.Scene s : scenes) now.add(s.cid());
        for (Object o : U.list(doc.get(FilmEditorKeys.SCENES_SEEN))) seen.add(String.valueOf(o));
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> it : U.maps(doc.get(Keys.ITEMS))) {
            String cid = U.str(U.map(it.get(Keys.SRC)), Keys.SCENE);
            if (!cid.isEmpty()) b.append(U.str(it, Keys.ID)).append(':').append(U.round3(U.num(it, FilmEditorKeys.SRC_LEN))).append(':').append(seen.contains(cid) && !now.contains(cid)).append(';');
        }
        return b.toString();
    }

    public static void follow(Map<String, Object> doc, List<FilmReelDocument.Scene> scenes, List<Object> notes) {
        Map<String, FilmReelDocument.Scene> by = new LinkedHashMap<>();
        for (FilmReelDocument.Scene s : scenes) by.put(s.cid(), s);
        Set<String> said = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get(Keys.ITEMS))) {
            String cid = U.str(U.map(it.get(Keys.SRC)), Keys.SCENE);
            if (cid.isEmpty()) continue;
            FilmReelDocument.Scene s = by.get(cid);
            if (s == null) { it.put(Keys.MISSING, true); if (said.add(cid)) notes.add("A scene on the timeline (" + U.str(it, Keys.NAME) + ") isn't in the video any more: it's left out."); continue; }
            it.remove(Keys.MISSING);
            if (Math.abs(U.num(it, FilmEditorKeys.SRC_LEN) - s.len()) > 0.02) {
                double sp = FilmExportJob.speed(it), in = Math.min(U.num(it, FilmEditorKeys.IN), Math.max(0, s.len() - 0.1));
                it.put(FilmEditorKeys.IN, U.round3(in));
                it.put(FilmEditorKeys.LEN, U.round3(Math.max(0.1, Math.min(U.num(it, FilmEditorKeys.LEN), (s.len() - in) / sp))));
                it.put(FilmEditorKeys.SRC_LEN, U.round3(s.len()));
                it.put(Keys.CHANGED, true);
                if (said.add(cid)) notes.add("“" + s.name() + "” changed since you edited it: its piece kept its place and trims where they still fit.");
            }
        }
        // (2026-12-08) scenes added to the video since (a new or duplicated scene): said once, never put in by themselves
        Set<String> placed = new HashSet<>(), seen = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get(Keys.ITEMS))) placed.add(U.str(U.map(it.get(Keys.SRC)), Keys.SCENE));
        boolean known = doc.get(FilmEditorKeys.SCENES_SEEN) instanceof List;
        for (Object o : U.list(doc.get(FilmEditorKeys.SCENES_SEEN))) seen.add(String.valueOf(o));
        List<String> fresh = new ArrayList<>();
        for (FilmReelDocument.Scene s : scenes) if (known && !seen.contains(s.cid()) && !placed.contains(s.cid())) fresh.add("“" + s.name() + "”");
        if (!fresh.isEmpty()) notes.add("New in the video since you edited it: " + String.join(", ", fresh) + ". Add " + (fresh.size() == 1 ? "it" : "them") + " from 🎬 Scenes.");
        List<Object> all = new ArrayList<>();
        for (FilmReelDocument.Scene s : scenes) all.add(s.cid());
        doc.put(FilmEditorKeys.SCENES_SEEN, all);
    }

    public static Map<String, Object> catalog(Map<String, Object> doc) {   // names and addresses of the Catalog things it uses
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> it : U.maps(doc.get(Keys.ITEMS))) {
            Map<String, Object> src = U.map(it.get(Keys.SRC));
            for (String k : List.of("audio", "image", "video")) {
                String id = U.str(src, k);
                Map<String, Object> e = id.isEmpty() ? null : (k.equals("audio") ? Store.AUDIO : k.equals("image") ? Store.IMAGES : Store.VIDEOS).get(id);
                if (e != null) out.put(k + ":" + id, U.obj(Keys.NAME, U.str(e, Keys.NAME), Keys.URL, "user-data/" + U.str(e, Keys.FILE), Keys.DURATION, U.num(e, Keys.DURATION)));
            }
        }
        return out;
    }

    public static Resp saveReel(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Map<String, Object> doc = U.map(body.get(Keys.DOC));
            String bad = FilmDocCheck.error(doc, "video-" + rid, true);
            if (bad != null) return Resp.err(400, bad);
            FilmReelDocument.untangle(doc);   // (2026-12-08) the page never makes overlaps; one sent anyway goes on another track
            StoreFiles.writeJson(FilmEditor.reelDoc(reel), FilmDocCheck.clean(doc));
            if (U.truthy(U.map(reel.get(Keys.POST)), Keys.FILE) && !U.truthy(U.map(reel.get(Keys.POST)), Keys.STALE)) { U.map(reel.get(Keys.POST)).put(Keys.STALE, true); StoreSaves.saveReel(reel); }
            return Resp.ok(U.obj(Keys.SAVED, true));
        }
    }

    public static Resp forgetReel(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Path f = FilmEditor.reelDoc(reel);
            Map<String, Object> was = Files.isRegularFile(f) ? StoreFiles.readJson(f) : null;
            // (code review 2026-12-08 #7) the edit list goes to Recently deleted (restoring it brings the edit back)
            if (Files.isRegularFile(f)) Bin.put(Keys.FILE, "Post production edit of “" + U.str(reel, Keys.TITLE) + "”", List.of(f), U.obj());
            StoreFiles.forget(f);
            return Resp.ok(U.obj(Keys.WAS, was));
        }
    }
}
