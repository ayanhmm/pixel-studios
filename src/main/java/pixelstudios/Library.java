package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The owner's own media in Connections, and what's added to a finished video after the clips are joined.
 *
 * <ul>
 *   <li><b>Audio</b> (Catalog → Audios): music and voiceovers, user-data/media/audio/&lt;id&gt;.json with the file in
 *       user-data/media/audio/files/. A video may get audio tracks at Build: {@code reel.audio = {clip_volume, tracks: [{id,
 *       volume, start, offset, loop}]}} (volumes in %, start = when it comes in, offset = where in the track it starts).</li>
 *   <li><b>Images</b> (Catalog → Images): pictures uploaded, or thumbnails kept for later, user-data/media/image-library/&lt;id&gt;.json
 *       with the picture in images/library/. Thumbnails can be made from them.</li>
 *   <li><b>Captioned version</b>: the finished video sent to a caption site and brought back with burned-in captions,
 *       {@code reel.captioned = {file, site, status: waiting | ready, use, stale, from}} (from: the Final video it was made from, "final|final_built", 2026-12-08). When it's ready and current, it's what's posted.</li>
 * </ul>
 */
public final class Library {
    private Library() {}

    public static final Set<String> AUDIO_EXT = Set.of(".mp3", ".m4a", ".wav", ".aac", ".ogg", ".flac");

    public static Path audioDir() { return Layout.dir("audio"); }
    public static Path imageDir() { return Layout.dir("image-library"); }

    static List<Object> list(Map<String, Map<String, Object>> m) {
        List<Object> out = new ArrayList<>(m.values());
        out.sort((a, b) -> U.str(U.map(b), "created").compareTo(U.str(U.map(a), "created")));   // newest first
        return out;
    }

    static Map<String, Object> audioOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        return o;
    }

    static Map<String, Object> imageOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        o.put("kind", !U.str(a, "lottie").isEmpty() ? "lottie" : U.str(a, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");   // an animation (its picture is its still), drawn in code, or a picture
        if (!U.str(a, "lottie").isEmpty()) o.put("lottie_url", "user-data/" + U.str(a, "lottie"));
        if (!o.containsKey("tags")) o.put("tags", List.of());
        if (!Variants.list(a).isEmpty()) o.put("variants", Variants.out(a));   // (2026-12-03) its other versions, each with its url
        return o;
    }

    static double r4(double v) { return Math.round(v * 10000) / 10000.0; }
}
