package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Util;
import java.nio.file.Path;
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

    /** @deprecated (2026-12-16) kept (a read-only copy) so older code still compiles: use {@link pixelstudios.util.FileTypes#AUDIO_EXT}. */
    @Deprecated public static final Set<String> AUDIO_EXT = Set.copyOf(pixelstudios.util.FileTypes.AUDIO_EXT);


    public static Path audioDir() { return CatalogDao.audioDir(); }
    public static Path imageDir() { return CatalogDao.imageEntriesDir(); }

    public static List<Object> list(Map<String, Map<String, Object>> m) {
        List<Object> out = new ArrayList<>(m.values());
        out.sort((a, b) -> Util.str(Util.map(b), Keys.CREATED).compareTo(Util.str(Util.map(a), Keys.CREATED)));   // newest first
        return out;
    }

    public static Map<String, Object> audioOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put(Keys.URL, "user-data/" + Util.str(a, Keys.FILE));
        SoundTriggers.Triggers t = SoundTriggers.dictionary().triggersOf(a);
        if (!t.own() && !t.words().isEmpty()) o.put(CatalogKeys.BUILT_IN_TRIGGERS, t.words());   // (2026-12-11) what suggests it when it has no own trigger words
        withScoreAndSources(o, a);
        return o;
    }

    public static Map<String, Object> imageOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put(Keys.URL, "user-data/" + Util.str(a, Keys.FILE));
        o.put(Keys.KIND, !Util.str(a, Keys.LOTTIE).isEmpty() ? "lottie" : Util.str(a, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");   // an animation (its picture is its still), drawn in code, or a picture
        if (!Util.str(a, Keys.LOTTIE).isEmpty()) o.put(CatalogKeys.LOTTIE_URL, "user-data/" + Util.str(a, Keys.LOTTIE));
        if (!o.containsKey(Keys.TAGS)) o.put(Keys.TAGS, List.of());
        if (!Variants.list(a).isEmpty()) o.put(Keys.VARIANTS, Variants.out(a));   // (2026-12-03) its other versions, each with its url
        var warnings = ImageWarnings.of(a);   // (2026-12-18) e.g. a rigged picture with no eyes: shown on its card, its ✎ Edit and the videos that use it
        if (!warnings.isEmpty()) o.put(CatalogKeys.WARNINGS, warnings);
        withScoreAndSources(o, a);
        return o;
    }

    /** (2026-12-17) its source tags (older saves: its one source) and its accuracy, the average of its scores on 0 to 100 (none: unscored). */
    public static void withScoreAndSources(Map<String, Object> o, Map<String, Object> a) {
        o.put(CatalogKeys.SOURCES, Sources.of(a));
        Double v = Accuracy.value(a, null);
        if (v != null) o.put(CatalogKeys.ACCURACY_SCORE, v); else o.remove(CatalogKeys.ACCURACY_SCORE);
    }

    public static double r4(double v) { return Math.round(v * 10000) / 10000.0; }
}
