package pixelstudios.addons.filmeditor.reel;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.store.Store;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmScene;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A saved edit against the video as it is now, and the Catalog things an edit uses. */
public final class FilmReelFollow {
    private FilmReelFollow() {}

    /** (owner's choice) a scene rebuilt since the edit was made keeps its place and trims where they still fit; a scene
     *  that's gone is marked so (left out of the export). */
    /** Each scene piece's length of its scene (follow changes it when the scene was remade), and the scenes on the timeline
     *  that the editor saw when it opened (scenes_seen) but the video hasn't got now. A scene already gone when it opened
     *  isn't counted: the editor showed it as left out. */
    public static String sceneState(Map<String, Object> doc, List<FilmScene> scenes) {
        Set<String> now = new HashSet<>(), seen = new HashSet<>();
        for (FilmScene s : scenes) now.add(s.cid());
        for (Object o : Util.list(doc.get(FilmEditorKeys.SCENES_SEEN))) seen.add(String.valueOf(o));
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) {
            String cid = Util.str(Util.map(it.get(Keys.SRC)), Keys.SCENE);
            if (!cid.isEmpty()) b.append(Util.str(it, Keys.ID)).append(':').append(Util.round3(Util.num(it, FilmEditorKeys.SRC_LEN))).append(':').append(seen.contains(cid) && !now.contains(cid)).append(';');
        }
        return b.toString();
    }

    public static void follow(Map<String, Object> doc, List<FilmScene> scenes, List<Object> notes) {
        Map<String, FilmScene> by = new LinkedHashMap<>();
        for (FilmScene s : scenes) by.put(s.cid(), s);
        Set<String> said = new HashSet<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) {
            String cid = Util.str(Util.map(it.get(Keys.SRC)), Keys.SCENE);
            if (cid.isEmpty()) continue;
            FilmScene s = by.get(cid);
            if (s == null) { it.put(Keys.MISSING, true); if (said.add(cid)) notes.add("A scene on the timeline (" + Util.str(it, Keys.NAME) + ") isn't in the video any more: it's left out."); continue; }
            it.remove(Keys.MISSING);
            if (Math.abs(Util.num(it, FilmEditorKeys.SRC_LEN) - s.len()) > 0.02) {
                double sp = FilmExportJob.speed(it), in = Math.min(Util.num(it, FilmEditorKeys.IN), Math.max(0, s.len() - 0.1));
                it.put(FilmEditorKeys.IN, Util.round3(in));
                it.put(FilmEditorKeys.LEN, Util.round3(Math.max(0.1, Math.min(Util.num(it, FilmEditorKeys.LEN), (s.len() - in) / sp))));
                it.put(FilmEditorKeys.SRC_LEN, Util.round3(s.len()));
                it.put(Keys.CHANGED, true);
                if (said.add(cid)) notes.add("“" + s.name() + "” changed since you edited it: its piece kept its place and trims where they still fit.");
            }
        }
        // (2026-12-08) scenes added to the video since (a new or duplicated scene): said once, never put in by themselves
        Set<String> placed = new HashSet<>(), seen = new HashSet<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) placed.add(Util.str(Util.map(it.get(Keys.SRC)), Keys.SCENE));
        boolean known = doc.get(FilmEditorKeys.SCENES_SEEN) instanceof List;
        for (Object o : Util.list(doc.get(FilmEditorKeys.SCENES_SEEN))) seen.add(String.valueOf(o));
        List<String> fresh = new ArrayList<>();
        for (FilmScene s : scenes) if (known && !seen.contains(s.cid()) && !placed.contains(s.cid())) fresh.add("“" + s.name() + "”");
        if (!fresh.isEmpty()) notes.add("New in the video since you edited it: " + String.join(", ", fresh) + ". Add " + (fresh.size() == 1 ? "it" : "them") + " from 🎬 Scenes.");
        List<Object> all = new ArrayList<>();
        for (FilmScene s : scenes) all.add(s.cid());
        doc.put(FilmEditorKeys.SCENES_SEEN, all);
    }

    public static Map<String, Object> catalog(Map<String, Object> doc) {   // names and addresses of the Catalog things it uses
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) {
            Map<String, Object> src = Util.map(it.get(Keys.SRC));
            for (String k : List.of("audio", "image", "video")) {
                String id = Util.str(src, k);
                Map<String, Object> e = id.isEmpty() ? null : (k.equals("audio") ? Store.AUDIO : k.equals("image") ? Store.IMAGES : Store.VIDEOS).get(id);
                if (e != null) out.put(k + ":" + id, Util.obj(Keys.NAME, Util.str(e, Keys.NAME), Keys.URL, "user-data/" + Util.str(e, Keys.FILE), Keys.DURATION, Util.num(e, Keys.DURATION)));
            }
        }
        return out;
    }
}
