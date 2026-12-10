package pixelstudios.addons.filmeditor.reel;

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
                for (Map<String, Object> c : rd) pts.add(new VideoBuild.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit"))));
                Map<String, String> names = new HashMap<>();
                Map<String, Double> lens = new HashMap<>();
                for (FilmReelDocument.Scene s : scenes) { names.put(s.cid(), s.name()); lens.put(s.cid(), s.len()); }
                for (FilmReelVoices.Voc v : FilmReelVoices.voices(rd, pts)) { Map<String, Object> a = Store.AUDIO.get(v.audio());
                    Map<String, Object> e = U.obj("key", v.key(), "audio", v.audio(), "name", U.str(a, "name"), "scene", names.getOrDefault(v.cid(), ""), "len", U.round3(FilmReelDocument.audioLen(a)), "url", "user-data/" + U.str(a, "file"));
                    if (!v.fits()) { e.put("outside", v.t() < 0 ? "trimmed" : "after"); e.put("at", U.round3(v.t())); e.put("scene_len", U.round3(lens.getOrDefault(v.cid(), 0.0))); }
                    vb.add(e); }
            }
            List<Object> sc = new ArrayList<>();
            for (FilmReelDocument.Scene s : scenes) sc.add(U.obj("id", s.cid(), "name", s.name(), "url", FilmEditor.url(s.file()), "len", U.round3(s.len()), "sound", s.sound()));
            return Resp.ok(U.obj("doc", doc, "scenes", sc, "saved", saved, "notes", notes, "post", reel.get("post"), "final_compiled", reel.get("final_compiled"),
                    "catalog", catalog(doc), "space", "video-" + rid, "voices", vb, "saves", reel.get("post_saves") == null ? List.of() : reel.get("post_saves")));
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
        for (Object o : U.list(doc.get("scenes_seen"))) seen.add(String.valueOf(o));
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            String cid = U.str(U.map(it.get("src")), "scene");
            if (!cid.isEmpty()) b.append(U.str(it, "id")).append(':').append(U.round3(U.num(it, "src_len"))).append(':').append(seen.contains(cid) && !now.contains(cid)).append(';');
        }
        return b.toString();
    }

    public static void follow(Map<String, Object> doc, List<FilmReelDocument.Scene> scenes, List<Object> notes) {
        Map<String, FilmReelDocument.Scene> by = new LinkedHashMap<>();
        for (FilmReelDocument.Scene s : scenes) by.put(s.cid(), s);
        Set<String> said = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            String cid = U.str(U.map(it.get("src")), "scene");
            if (cid.isEmpty()) continue;
            FilmReelDocument.Scene s = by.get(cid);
            if (s == null) { it.put("missing", true); if (said.add(cid)) notes.add("A scene on the timeline (" + U.str(it, "name") + ") isn't in the video any more: it's left out."); continue; }
            it.remove("missing");
            if (Math.abs(U.num(it, "src_len") - s.len()) > 0.02) {
                double sp = FilmExportJob.speed(it), in = Math.min(U.num(it, "in"), Math.max(0, s.len() - 0.1));
                it.put("in", U.round3(in));
                it.put("len", U.round3(Math.max(0.1, Math.min(U.num(it, "len"), (s.len() - in) / sp))));
                it.put("src_len", U.round3(s.len()));
                it.put("changed", true);
                if (said.add(cid)) notes.add("“" + s.name() + "” changed since you edited it: its piece kept its place and trims where they still fit.");
            }
        }
        // (2026-12-08) scenes added to the video since (a new or duplicated scene): said once, never put in by themselves
        Set<String> placed = new HashSet<>(), seen = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) placed.add(U.str(U.map(it.get("src")), "scene"));
        boolean known = doc.get("scenes_seen") instanceof List;
        for (Object o : U.list(doc.get("scenes_seen"))) seen.add(String.valueOf(o));
        List<String> fresh = new ArrayList<>();
        for (FilmReelDocument.Scene s : scenes) if (known && !seen.contains(s.cid()) && !placed.contains(s.cid())) fresh.add("“" + s.name() + "”");
        if (!fresh.isEmpty()) notes.add("New in the video since you edited it: " + String.join(", ", fresh) + ". Add " + (fresh.size() == 1 ? "it" : "them") + " from 🎬 Scenes.");
        List<Object> all = new ArrayList<>();
        for (FilmReelDocument.Scene s : scenes) all.add(s.cid());
        doc.put("scenes_seen", all);
    }

    public static Map<String, Object> catalog(Map<String, Object> doc) {   // names and addresses of the Catalog things it uses
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            Map<String, Object> src = U.map(it.get("src"));
            for (String k : List.of("audio", "image", "video")) {
                String id = U.str(src, k);
                Map<String, Object> e = id.isEmpty() ? null : (k.equals("audio") ? Store.AUDIO : k.equals("image") ? Store.IMAGES : Store.VIDEOS).get(id);
                if (e != null) out.put(k + ":" + id, U.obj("name", U.str(e, "name"), "url", "user-data/" + U.str(e, "file"), "duration", U.num(e, "duration")));
            }
        }
        return out;
    }

    public static Resp saveReel(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Map<String, Object> doc = U.map(body.get("doc"));
            String bad = FilmDocCheck.error(doc, "video-" + rid, true);
            if (bad != null) return Resp.err(400, bad);
            FilmReelDocument.untangle(doc);   // (2026-12-08) the page never makes overlaps; one sent anyway goes on another track
            StoreFiles.writeJson(FilmEditor.reelDoc(reel), FilmDocCheck.clean(doc));
            if (U.truthy(U.map(reel.get("post")), "file") && !U.truthy(U.map(reel.get("post")), "stale")) { U.map(reel.get("post")).put("stale", true); StoreSaves.saveReel(reel); }
            return Resp.ok(U.obj("saved", true));
        }
    }

    public static Resp forgetReel(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Resp.err(404, "That video isn't there any more.");
            Path f = FilmEditor.reelDoc(reel);
            Map<String, Object> was = Files.isRegularFile(f) ? StoreFiles.readJson(f) : null;
            // (code review 2026-12-08 #7) the edit list goes to Recently deleted (restoring it brings the edit back)
            if (Files.isRegularFile(f)) Bin.put("file", "Post production edit of “" + U.str(reel, "title") + "”", List.of(f), U.obj());
            StoreFiles.forget(f);
            return Resp.ok(U.obj("was", was));
        }
    }
}
