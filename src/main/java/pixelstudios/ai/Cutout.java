package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Remove background: a picture in Catalog → Images cut out of its background by a connection from Connections →
 * Background removal, kept as a new picture beside it.
 *
 * <p>The cut-out keeps its parent's name, is marked {@code hidden: true} (so lists and pickers show only the parent;
 * Catalog → Images shows it with "Show hidden"), {@code parent: <id>}, {@code cutout_by: <connection id>},
 * {@code transparent: true}, and the tags "no background" and the connection's name (lower case).
 *
 * <ul>
 *   <li>A locally hosted remover (role cutout): done at once, {@code POST /images/<id>/cutout {via}} → {image}.</li>
 *   <li>A website or open API: the owner uses it in its own page; the studio waits for the next picture downloaded from
 *       it ({@code cutout_wait: {site, since}} on the parent, picked up by the downloads watcher) → {waiting, url}.
 *       Or the owner adds the result by hand: {@code POST /images/<id>/cutout/upload} (raw file). {@code …/cutout/cancel}
 *       stops waiting.</li>
 * </ul>
 * The requests are answered by {@code ai.service.CutoutServiceImpl}.
 */
public final class Cutout {
    private Cutout() {}

    static final String TAG = "no background";

    public static String mime(Path f) {
        return switch (FileTypes.ext(f)) { case ".png" -> "image/png"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; default -> "image/jpeg"; };
    }

    /** Keeps a cut-out of parent (from file) as its variant "No background" (2026-12-03; before, a hidden picture
     *  beside it). Returns {id: the picture's, variant: the new variant's id, name, file}. Under the lock. */
    public static Map<String, Object> keep(Map<String, Object> parent, Path file, String filename, String via) throws IOException {
        String name = Util.str(parent, Keys.NAME);
        String saved = Images.save(file, filename, "library", name + " (no background)", 2048);
        String by = removerName(via);
        Map<String, Object> v = Variants.add(parent, Variants.freeName(parent, Variants.NO_BG), saved, by.isBlank() ? "background removal" : "background removal: " + by);   // who made it is its source
        v.put(Keys.TRANSPARENT, true);
        v.put(Keys.CUTOUT_BY, via);
        parent.remove(Keys.CUTOUT_WAIT);
        Variants.save(parent);
        return Util.obj(Keys.ID, Util.str(parent, Keys.ID), Keys.VARIANT, Util.str(v, Keys.ID), Keys.NAME, name, Keys.FILE, saved);
    }

    /** (2026-12-29) The same, cleaned: the uncleaned cut-out (raw) is kept beside the cleaned one in the same variant.
     *  cleaned null: as {@link #keep}. Under the lock. */
    public static Map<String, Object> keep(Map<String, Object> parent, Path raw, String filename, String via, CutoutVersions.Cleaned cleaned, Path original, int strength) throws IOException {
        Map<String, Object> k = keep(parent, raw, filename, via);
        if (cleaned == null) return k;
        Map<String, Object> v = Variants.byId(parent, Util.str(k, Keys.VARIANT));
        Path t = CutoutVersions.temp(cleaned.png());
        try { CutoutVersions.keep(parent, v, t, original, strength, cleaned.result(), false); } finally { Util.deleteQuietly(t); }
        k.put(Keys.FILE, Util.str(v, Keys.FILE));
        return k;
    }

    /** The strength asked for in a {@code clean} setting ({@code true} or {strength}), or -1 for none (no clean-up). */
    public static int strengthOf(Object clean) {
        if (clean instanceof Map<?, ?> m) { Map<String, Object> c = Util.map(m); return c.get(AiKeys.STRENGTH) instanceof Number n ? (int) Math.max(0, Math.min(100, Math.round(n.doubleValue()))) : CutoutClean.STRENGTH; }
        return Boolean.TRUE.equals(clean) ? CutoutClean.STRENGTH : -1;
    }

    static String removerName(String via) {
        Map<String, Object> site = SiteData.allSites().get(via);
        return site != null ? Util.str(site, Keys.NAME) : Models.name(via);
    }

    /** Cut-outs made before 2026-11-29 (evening) carried the remover's name as a tag: it's their source now. Once, on load. */
    public static void dropRemoverTags() {
        for (Map<String, Object> x : Store.IMAGES.values()) {
            if (!Util.truthy(x, Keys.PARENT)) continue;
            List<Object> tags = new ArrayList<>(Util.list(x.get(Keys.TAGS)));
            if (tags.size() < 2 || !tags.contains(TAG)) continue;
            String by = removerName(Util.str(x, Keys.CUTOUT_BY));
            boolean changed = tags.removeIf(t -> !TAG.equals(t) && (String.valueOf(t).contains("background remov") || (!by.isBlank() && by.toLowerCase(Locale.ROOT).startsWith(String.valueOf(t)))));
            if (!changed) continue;
            x.put(Keys.TAGS, tags);
            if (!Util.str(x, Keys.SOURCE).contains(":") && !by.isBlank()) x.put(Keys.SOURCE, "background removal: " + by);
            MediaStore.saveImage(x);
        }
    }

    /** A picture's newest variant without its background, or null. */
    static Map<String, Object> of(String parentId) {
        Map<String, Object> img = Store.IMAGES.get(parentId), best = null;
        if (img == null) return null;
        for (Map<String, Object> v : Variants.list(img))
            if (Util.truthy(v, Keys.CUTOUT_BY) && (best == null || Util.str(v, Keys.CREATED).compareTo(Util.str(best, Keys.CREATED)) > 0)) best = v;
        return best;
    }
}
