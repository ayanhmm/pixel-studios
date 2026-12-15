package pixelstudios.addons.filmeditor.reel;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmLimits;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The tracks of an edit: making one, and never two pieces at once on one. */
public final class FilmTracks {
    private FilmTracks() {}

    static String kindOf(Map<String, Object> doc, String track) {
        for (Map<String, Object> t : U.maps(doc.get(Keys.TRACKS))) if (U.str(t, Keys.ID).equals(track)) return U.str(t, Keys.KIND);
        return "";
    }

    static String newTrackId(Map<String, Object> doc, String kind) {
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> t : U.maps(doc.get(Keys.TRACKS))) ids.add(U.str(t, Keys.ID));
        int n = 1;
        while (ids.contains(kind.charAt(0) + "" + n)) n++;
        return kind.charAt(0) + "" + n;
    }

    /** (2026-12-08, owner: "placing one video on another in the same track … should not be the case") Never two pieces at
     *  once on one track: a piece that overlaps one before it on its track moves to the next track of its kind that's
     *  free there (a new one is added under a sound track, or above a video track, named after it). It plays the same:
     *  sounds mix as before, and on video the later piece is drawn over the earlier one either way. Returns whether
     *  anything moved. */
    public static boolean untangle(Map<String, Object> doc) {
        List<Object> tracks = new ArrayList<>(U.list(doc.get(Keys.TRACKS)));
        List<Map<String, Object>> items = U.maps(doc.get(Keys.ITEMS));
        boolean moved = false;
        for (int ti = 0; ti < tracks.size(); ti++) {
            Map<String, Object> t = U.map(tracks.get(ti));
            String id = U.str(t, Keys.ID), kind = U.str(t, Keys.KIND);
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (U.str(it, Keys.TRACK).equals(id)) on.add(it);
            on.sort((x, y) -> Double.compare(U.num(x, Keys.AT), U.num(y, Keys.AT)));
            List<Map<String, Object>> kept = new ArrayList<>();
            for (Map<String, Object> it : on) {
                if (!overlaps(kept, it)) { kept.add(it); continue; }
                Map<String, Object> to = null;   // the nearest other track of its kind (below a sound track, above a video track) free there
                int step = "video".equals(kind) ? -1 : 1;
                for (int j = ti + step; j >= 0 && j < tracks.size(); j += step) {
                    Map<String, Object> u = U.map(tracks.get(j));
                    if (!kind.equals(U.str(u, Keys.KIND)) || U.truthy(u, Keys.LOCK) || U.truthy(u, FilmEditorKeys.DUCK) != U.truthy(t, FilmEditorKeys.DUCK)) continue;   // never quieter or louder than where it was
                    List<Map<String, Object>> there = new ArrayList<>();
                    for (Map<String, Object> y : items) if (U.str(y, Keys.TRACK).equals(U.str(u, Keys.ID))) there.add(y);
                    if ("voice".equals(U.str(it, Keys.ROLE))) {   // a voice goes on a voice track (not Sound effects or Music)
                        boolean allVoices = there.stream().allMatch(y -> "voice".equals(U.str(y, Keys.ROLE)));
                        if (!allVoices || (there.isEmpty() && !U.str(u, Keys.NAME).toLowerCase(Locale.ROOT).contains("voice"))) continue;
                    }
                    if (!overlaps(there, it)) { to = u; break; }
                }
                if (to == null) {
                    if (tracks.size() >= FilmLimits.MAX_TRACKS) { kept.add(it); continue; }   // no room for another track: left as it is
                    doc.put(Keys.TRACKS, tracks);
                    to = track(newTrackId(doc, kind), kind, U.cut(U.str(t, Keys.NAME), 34) + " 2");
                    tracks.add("video".equals(kind) ? ti : ti + 1, to);
                    if ("video".equals(kind)) ti++;   // this track moved down one
                }
                it.put(Keys.TRACK, U.str(to, Keys.ID));
                moved = true;
            }
        }
        doc.put(Keys.TRACKS, tracks);
        return moved;
    }

    static boolean overlaps(List<Map<String, Object>> on, Map<String, Object> it) {
        double a = U.num(it, Keys.AT), b = a + U.num(it, FilmEditorKeys.LEN);
        for (Map<String, Object> y : on) if (y != it && U.num(y, Keys.AT) < b - 0.01 && U.num(y, Keys.AT) + U.num(y, FilmEditorKeys.LEN) > a + 0.01) return true;
        return false;
    }

    public static Map<String, Object> track(String id, String kind, String name) { return U.obj(Keys.ID, id, Keys.KIND, kind, Keys.NAME, name); }
}
