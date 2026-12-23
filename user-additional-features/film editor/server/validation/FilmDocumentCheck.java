package pixelstudios.addons.filmeditor.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.store.Store;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmLimits;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Checks an edit the page sends. */
public final class FilmDocumentCheck {
    // ------------------------------------------------------------ checking a doc
    /** Why this edit list can't be kept, or null. space: where its brought-in files and stills are. */
    public static String error(Map<String, Object> doc, String space, boolean reel) {
        if (doc.isEmpty()) return "Send the edit list as doc.";
        if (Util.str(doc, Keys.NAME).length() > 120) return "Its name is at most 120 characters.";
        if (!reel && (!(doc.get(Keys.W) instanceof Number) || !(doc.get(Keys.H) instanceof Number) || Util.num(doc, Keys.W) < 64 || Util.num(doc, Keys.W) > 3840 || Util.num(doc, Keys.H) < 64 || Util.num(doc, Keys.H) > 3840))
            return "Its size is w × h, 64 to 3840 pixels.";
        if (doc.get(FilmEditorKeys.END_FADE) != null && !inRange(doc.get(FilmEditorKeys.END_FADE), 0, 5)) return "end_fade is 0 to 5 s.";
        List<Map<String, Object>> tracks = Util.maps(doc.get(Keys.TRACKS)), items = Util.maps(doc.get(Keys.ITEMS)), media = Util.maps(doc.get(Keys.MEDIA));
        if (tracks.isEmpty() || tracks.size() > FilmLimits.MAX_TRACKS) return "It has 1 to " + FilmLimits.MAX_TRACKS + " tracks.";
        if (items.size() > FilmLimits.MAX_ITEMS) return "At most " + FilmLimits.MAX_ITEMS + " pieces on the timeline.";
        if (media.size() > FilmLimits.MAX_MEDIA) return "At most " + FilmLimits.MAX_MEDIA + " files brought in.";
        Map<String, String> kinds = new LinkedHashMap<>();
        for (Map<String, Object> t : tracks) {
            if (!Util.str(t, Keys.ID).matches("[a-z0-9-]{1,20}") || kinds.containsKey(Util.str(t, Keys.ID))) return "Each track has its own id (a-z, 0-9, -).";
            if (!List.of("video", "audio").contains(Util.str(t, Keys.KIND))) return "A track's kind is video or audio.";
            if (Util.str(t, Keys.NAME).length() > 40) return "A track's name is at most 40 characters.";
            String tn = "Track “" + Util.cut(Util.str(t, Keys.NAME), 40) + "”";
            if (t.get(Keys.VOLUME) != null && !inRange(t.get(Keys.VOLUME), 0, 200)) return tn + ": its volume is 0 to 200 %.";
            if (t.get(Keys.OPACITY) != null && (!"video".equals(Util.str(t, Keys.KIND)) || !inRange(t.get(Keys.OPACITY), 0, 100))) return tn + ": opacity is 0 to 100 %, on a video track.";
            if (t.get(Keys.COLOR) != null && !FilmLimits.COLORS.contains(Util.str(t, Keys.COLOR))) return tn + ": its colour is " + String.join(", ", FilmLimits.COLORS) + ".";
            if (t.get(Keys.SIZE) != null && !FilmLimits.SIZES.contains(Util.str(t, Keys.SIZE))) return tn + ": its size is small or big.";
            kinds.put(Util.str(t, Keys.ID), Util.str(t, Keys.KIND));
        }
        Set<String> mediaIds = new HashSet<>();
        for (Map<String, Object> x : media) {
            if (!Util.str(x, Keys.ID).matches("m-" + Util.ID_TAIL) || Util.str(x, Keys.FILE).contains("/") || Util.str(x, Keys.FILE).startsWith(".") || !Files.isRegularFile(FilmDao.media(space).resolve(Util.str(x, Keys.FILE))))
                return "A file brought in (" + Util.str(x, Keys.NAME) + ") isn't there any more.";
            mediaIds.add(Util.str(x, Keys.ID));
        }
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> it : items) {
            String where = "“" + Util.cut(Util.str(it, Keys.NAME), 40) + "”";
            if (!Util.str(it, Keys.ID).matches("[a-z0-9-]{1,24}") || !ids.add(Util.str(it, Keys.ID))) return "Each piece has its own id.";
            String kind = kinds.get(Util.str(it, Keys.TRACK));
            if (kind == null) return where + " is on a track that isn't there.";
            for (String k : List.of("at", "in", "len")) if (!(it.get(k) instanceof Number) || Util.num(it, k) < 0 || Util.num(it, k) > FilmLimits.MAX_SECONDS) return where + ": " + k + " is 0 to " + (int) FilmLimits.MAX_SECONDS + " s.";
            if (Util.num(it, FilmEditorKeys.LEN) < 0.04) return where + " is too short (at least 0.04 s).";
            if (it.get(Keys.SPEED) != null && !inRange(it.get(Keys.SPEED), 0.25, 4)) return where + ": speed is 0.25 to 4.";
            if (it.get(Keys.VOLUME) != null && !inRange(it.get(Keys.VOLUME), 0, 200)) return where + ": volume is 0 to 200 %.";
            for (String k : List.of("fade_in", "fade_out")) if (it.get(k) != null && !inRange(it.get(k), 0, 30)) return where + ": " + k + " is 0 to 30 s.";
            if (it.get(Keys.FIT) != null && !List.of("fit", "fill").contains(Util.str(it, Keys.FIT))) return where + ": fit is fit or fill.";
            if (Util.str(it, Keys.NAME).length() > 80) return where + ": its name is at most 80 characters.";
            String pe = FilmPlaceCheck.placeError(it, kind);   // (2026-12-08)
            if (pe != null) return where + ": " + pe + ".";
            Map<String, Object> src = Util.map(it.get(Keys.SRC));
            if (src.size() != 1) return where + " needs one source.";
            String k = src.keySet().iterator().next(), v = Util.str(src, k);
            String what;   // picture (video tracks only), sound (sound tracks only) or video (either: on a sound track, its sound)
            switch (k) {
                case "scene" -> { if (!reel) return where + ": scenes are only in a studio video."; what = "video"; }
                case "audio" -> { if (!Store.AUDIO.containsKey(v)) return where + ": its sound isn't in Catalog → Audios any more."; what = "sound"; }
                case "image" -> { if (!Store.IMAGES.containsKey(v)) return where + ": its picture isn't in Catalog → Images any more."; what = "picture"; }
                case "video" -> { if (!Store.VIDEOS.containsKey(v)) return where + ": its video isn't in Catalog → Videos any more."; what = "video"; }
                case "media" -> { if (!mediaIds.contains(v)) return where + ": its file isn't among the files brought in."; String mk = Util.str(mediaOf(doc, v), Keys.KIND); what = mk.equals("audio") ? "sound" : mk.equals("image") ? "picture" : "video"; }
                case "frame" -> { if (!v.matches("fr-[0-9a-f]{8}\\.png") || !Files.isRegularFile(FilmDao.frames(space).resolve(v))) return where + ": its still isn't there any more."; what = "picture"; }
                default -> { return where + ": a source is scene, audio, image, video, media or frame."; }
            }
            if (what.equals("picture") && !kind.equals("video")) return where + " is a picture: it goes on a video track.";
            if (what.equals("sound") && !kind.equals("audio")) return where + " is a sound: it goes on a sound track.";
        }
        return null;
    }

    public static boolean inRange(Object v, double lo, double hi) { return v instanceof Number n && n.doubleValue() >= lo - 1e-9 && n.doubleValue() <= hi + 1e-9; }

    public static Map<String, Object> mediaOf(Map<String, Object> doc, String id) {
        for (Map<String, Object> x : Util.maps(doc.get(Keys.MEDIA))) if (Util.str(x, Keys.ID).equals(id)) return x;
        return Util.obj();
    }

    /** Only what's kept (what the page adds for itself, like "changed" and "missing", is dropped). */
    public static Map<String, Object> clean(Map<String, Object> doc) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("name", "w", "h", "loudness", "end_fade")) if (doc.get(k) != null) out.put(k, doc.get(k));
        for (String k : List.of("scenes_seen", "voices_seen"))   // (2026-12-08) what's been seen of the video: scenes, and voices
            if (doc.get(k) instanceof List<?> l) { List<Object> ids = new ArrayList<>(); for (Object o : l) if (o instanceof String x && x.length() <= 80 && ids.size() < FilmLimits.MAX_ITEMS) ids.add(x); out.put(k, ids); }
        List<Object> tr = new ArrayList<>();
        for (Map<String, Object> t : Util.maps(doc.get(Keys.TRACKS))) {
            Map<String, Object> y = Util.obj(Keys.ID, t.get(Keys.ID), Keys.KIND, t.get(Keys.KIND), Keys.NAME, Util.str(t, Keys.NAME));
            for (String k : List.of("mute", "lock", "hide", "duck", "sync")) if (Util.truthy(t, k)) y.put(k, true);
            if (t.get(Keys.VOLUME) instanceof Number n && Math.abs(n.doubleValue() - 100) > 1e-6) y.put(Keys.VOLUME, Util.round3(n.doubleValue()));   // 100 is left out: as before
            if (t.get(Keys.OPACITY) instanceof Number n && n.doubleValue() < 100 - 1e-6) y.put(Keys.OPACITY, Util.round3(n.doubleValue()));
            for (String k : List.of("color", "size")) if (!Util.str(t, k).isEmpty()) y.put(k, Util.str(t, k));
            tr.add(y);
        }
        List<Object> its = new ArrayList<>();
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) {
            Map<String, Object> y = new LinkedHashMap<>();
            for (String k : List.of("id", "track", "src", "name", "at", "in", "len", "speed", "volume", "fade_in", "fade_out", "fit", "group", "role", "src_len", "box", "crop", "shape", "round"))
                if (it.get(k) != null && !"".equals(it.get(k))) y.put(k, it.get(k) instanceof Double d ? Util.round3(d) : it.get(k));
            for (String k : List.of("mute", "loop")) if (Util.truthy(it, k)) y.put(k, true);
            its.add(y);
        }
        out.put(Keys.TRACKS, tr);
        out.put(Keys.ITEMS, its);
        List<Object> md = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(doc.get(Keys.MEDIA))) md.add(Util.obj(Keys.ID, x.get(Keys.ID), Keys.FILE, x.get(Keys.FILE), Keys.NAME, Util.str(x, Keys.NAME), Keys.KIND, Util.str(x, Keys.KIND), Keys.DURATION, Util.num(x, Keys.DURATION), Keys.SOUND, Util.truthy(x, Keys.SOUND)));
        out.put(Keys.MEDIA, md);
        return out;
    }
}
