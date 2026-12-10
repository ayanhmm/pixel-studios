package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Checks an edit the page sends. */
final class FilmDocCheck {
    // ------------------------------------------------------------ checking a doc
    /** Why this edit list can't be kept, or null. space: where its brought-in files and stills are. */
    static String error(Map<String, Object> doc, String space, boolean reel) {
        if (doc.isEmpty()) return "Send the edit list as doc.";
        if (U.str(doc, "name").length() > 120) return "Its name is at most 120 characters.";
        if (!reel && (!(doc.get("w") instanceof Number) || !(doc.get("h") instanceof Number) || U.num(doc, "w") < 64 || U.num(doc, "w") > 3840 || U.num(doc, "h") < 64 || U.num(doc, "h") > 3840))
            return "Its size is w × h, 64 to 3840 pixels.";
        if (doc.get("end_fade") != null && !inRange(doc.get("end_fade"), 0, 5)) return "end_fade is 0 to 5 s.";
        List<Map<String, Object>> tracks = U.maps(doc.get("tracks")), items = U.maps(doc.get("items")), media = U.maps(doc.get("media"));
        if (tracks.isEmpty() || tracks.size() > FilmEditor.MAX_TRACKS) return "It has 1 to " + FilmEditor.MAX_TRACKS + " tracks.";
        if (items.size() > FilmEditor.MAX_ITEMS) return "At most " + FilmEditor.MAX_ITEMS + " pieces on the timeline.";
        if (media.size() > FilmEditor.MAX_MEDIA) return "At most " + FilmEditor.MAX_MEDIA + " files brought in.";
        Map<String, String> kinds = new LinkedHashMap<>();
        for (Map<String, Object> t : tracks) {
            if (!U.str(t, "id").matches("[a-z0-9-]{1,20}") || kinds.containsKey(U.str(t, "id"))) return "Each track has its own id (a-z, 0-9, -).";
            if (!List.of("video", "audio").contains(U.str(t, "kind"))) return "A track's kind is video or audio.";
            if (U.str(t, "name").length() > 40) return "A track's name is at most 40 characters.";
            String tn = "Track “" + U.cut(U.str(t, "name"), 40) + "”";
            if (t.get("volume") != null && !inRange(t.get("volume"), 0, 200)) return tn + ": its volume is 0 to 200 %.";
            if (t.get("opacity") != null && (!"video".equals(U.str(t, "kind")) || !inRange(t.get("opacity"), 0, 100))) return tn + ": opacity is 0 to 100 %, on a video track.";
            if (t.get("color") != null && !FilmEditor.COLORS.contains(U.str(t, "color"))) return tn + ": its colour is " + String.join(", ", FilmEditor.COLORS) + ".";
            if (t.get("size") != null && !FilmEditor.SIZES.contains(U.str(t, "size"))) return tn + ": its size is small or big.";
            kinds.put(U.str(t, "id"), U.str(t, "kind"));
        }
        Set<String> mediaIds = new HashSet<>();
        for (Map<String, Object> x : media) {
            if (!U.str(x, "id").matches("m-[0-9a-f]{6}") || U.str(x, "file").contains("/") || U.str(x, "file").startsWith(".") || !Files.isRegularFile(FilmEditor.space(space).resolve("media").resolve(U.str(x, "file"))))
                return "A file brought in (" + U.str(x, "name") + ") isn't there any more.";
            mediaIds.add(U.str(x, "id"));
        }
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> it : items) {
            String where = "“" + U.cut(U.str(it, "name"), 40) + "”";
            if (!U.str(it, "id").matches("[a-z0-9-]{1,24}") || !ids.add(U.str(it, "id"))) return "Each piece has its own id.";
            String kind = kinds.get(U.str(it, "track"));
            if (kind == null) return where + " is on a track that isn't there.";
            for (String k : List.of("at", "in", "len")) if (!(it.get(k) instanceof Number) || U.num(it, k) < 0 || U.num(it, k) > FilmEditor.MAX_SECONDS) return where + ": " + k + " is 0 to " + (int) FilmEditor.MAX_SECONDS + " s.";
            if (U.num(it, "len") < 0.04) return where + " is too short (at least 0.04 s).";
            if (it.get("speed") != null && !inRange(it.get("speed"), 0.25, 4)) return where + ": speed is 0.25 to 4.";
            if (it.get("volume") != null && !inRange(it.get("volume"), 0, 200)) return where + ": volume is 0 to 200 %.";
            for (String k : List.of("fade_in", "fade_out")) if (it.get(k) != null && !inRange(it.get(k), 0, 30)) return where + ": " + k + " is 0 to 30 s.";
            if (it.get("fit") != null && !List.of("fit", "fill").contains(U.str(it, "fit"))) return where + ": fit is fit or fill.";
            if (U.str(it, "name").length() > 80) return where + ": its name is at most 80 characters.";
            String pe = FilmPlacement.placeError(it, kind);   // (2026-12-08)
            if (pe != null) return where + ": " + pe + ".";
            Map<String, Object> src = U.map(it.get("src"));
            if (src.size() != 1) return where + " needs one source.";
            String k = src.keySet().iterator().next(), v = U.str(src, k);
            String what;   // picture (video tracks only), sound (sound tracks only) or video (either: on a sound track, its sound)
            switch (k) {
                case "scene" -> { if (!reel) return where + ": scenes are only in a studio video."; what = "video"; }
                case "audio" -> { if (!Store.AUDIO.containsKey(v)) return where + ": its sound isn't in Catalog → Audios any more."; what = "sound"; }
                case "image" -> { if (!Store.IMAGES.containsKey(v)) return where + ": its picture isn't in Catalog → Images any more."; what = "picture"; }
                case "video" -> { if (!Store.VIDEOS.containsKey(v)) return where + ": its video isn't in Catalog → Videos any more."; what = "video"; }
                case "media" -> { if (!mediaIds.contains(v)) return where + ": its file isn't among the files brought in."; String mk = U.str(mediaOf(doc, v), "kind"); what = mk.equals("audio") ? "sound" : mk.equals("image") ? "picture" : "video"; }
                case "frame" -> { if (!v.matches("fr-[0-9a-f]{8}\\.png") || !Files.isRegularFile(FilmEditor.space(space).resolve("frames").resolve(v))) return where + ": its still isn't there any more."; what = "picture"; }
                default -> { return where + ": a source is scene, audio, image, video, media or frame."; }
            }
            if (what.equals("picture") && !kind.equals("video")) return where + " is a picture: it goes on a video track.";
            if (what.equals("sound") && !kind.equals("audio")) return where + " is a sound: it goes on a sound track.";
        }
        return null;
    }

    static boolean inRange(Object v, double lo, double hi) { return v instanceof Number n && n.doubleValue() >= lo - 1e-9 && n.doubleValue() <= hi + 1e-9; }

    static Map<String, Object> mediaOf(Map<String, Object> doc, String id) {
        for (Map<String, Object> x : U.maps(doc.get("media"))) if (U.str(x, "id").equals(id)) return x;
        return U.obj();
    }

    /** Only what's kept (what the page adds for itself, like "changed" and "missing", is dropped). */
    static Map<String, Object> clean(Map<String, Object> doc) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("name", "w", "h", "loudness", "end_fade")) if (doc.get(k) != null) out.put(k, doc.get(k));
        for (String k : List.of("scenes_seen", "voices_seen"))   // (2026-12-08) what's been seen of the video: scenes, and voices
            if (doc.get(k) instanceof List<?> l) { List<Object> ids = new ArrayList<>(); for (Object o : l) if (o instanceof String x && x.length() <= 80 && ids.size() < FilmEditor.MAX_ITEMS) ids.add(x); out.put(k, ids); }
        List<Object> tr = new ArrayList<>();
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) {
            Map<String, Object> y = U.obj("id", t.get("id"), "kind", t.get("kind"), "name", U.str(t, "name"));
            for (String k : List.of("mute", "lock", "hide", "duck", "sync")) if (U.truthy(t, k)) y.put(k, true);
            if (t.get("volume") instanceof Number n && Math.abs(n.doubleValue() - 100) > 1e-6) y.put("volume", U.round3(n.doubleValue()));   // 100 is left out: as before
            if (t.get("opacity") instanceof Number n && n.doubleValue() < 100 - 1e-6) y.put("opacity", U.round3(n.doubleValue()));
            for (String k : List.of("color", "size")) if (!U.str(t, k).isEmpty()) y.put(k, U.str(t, k));
            tr.add(y);
        }
        List<Object> its = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            Map<String, Object> y = new LinkedHashMap<>();
            for (String k : List.of("id", "track", "src", "name", "at", "in", "len", "speed", "volume", "fade_in", "fade_out", "fit", "group", "role", "src_len", "box", "crop", "shape", "round"))
                if (it.get(k) != null && !"".equals(it.get(k))) y.put(k, it.get(k) instanceof Double d ? U.round3(d) : it.get(k));
            for (String k : List.of("mute", "loop")) if (U.truthy(it, k)) y.put(k, true);
            its.add(y);
        }
        out.put("tracks", tr);
        out.put("items", its);
        List<Object> md = new ArrayList<>();
        for (Map<String, Object> x : U.maps(doc.get("media"))) md.add(U.obj("id", x.get("id"), "file", x.get("file"), "name", U.str(x, "name"), "kind", U.str(x, "kind"), "duration", U.num(x, "duration"), "sound", U.truthy(x, "sound")));
        out.put("media", md);
        return out;
    }
}
