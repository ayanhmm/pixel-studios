package pixelstudios.ai;

import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.ModelRunner;
import pixelstudios.ai.ModelTests;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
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
 * Routes run outside the lock (a local model takes a moment).
 */
public final class Cutout {
    private Cutout() {}

    static final String TAG = "no background";

    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || p.size() > 4 || !p.get(0).equals("images") || !p.get(2).equals("cutout") || !q.method().equals("POST")) return null;
        String id = p.get(1), action = p.size() == 4 ? p.get(3) : "";
        Map<String, Object> parent;
        synchronized (Store.LOCK) { parent = Store.IMAGES.get(id); }
        if (parent == null) return Resp.err(404, "No such picture.");
        if (U.truthy(parent, "parent")) return Resp.err(400, "That's already a cut-out: remove the background of its main picture.");
        if (action.equals("cancel")) {
            synchronized (Store.LOCK) { if (Store.IMAGES.get(id) != parent) return GONE.get(); parent.remove("cutout_wait"); MediaStore.saveImage(parent); }
            return Resp.ok(Library.imageOut(parent));
        }
        if (action.equals("upload")) {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose the picture the site gave you.");
            String via = q.query().getOrDefault("via", U.str(U.map(parent.get("cutout_wait")), "site"));
            synchronized (Store.LOCK) {
                if (Store.IMAGES.get(id) != parent) return GONE.get(); 
                try { Map<String, Object> k = keep(parent, q.upload(), q.filename(), via); return Resp.ok(U.obj("image", Library.imageOut(parent), "variant", k.get("variant"))); }
                catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
            }
        }
        if (!action.isEmpty()) return null;
        String via = U.str(q.body(), "via");
        Map<String, Object> site = SiteData.allSites().get(via);
        Map<String, Object> local = ModelRunner.entry(via);
        if (site != null && "background-removal".equals(Config.siteKind(site)) && !Config.siteMedia(site).contains("image"))   // local models are among the sites too
            return Resp.err(400, U.str(site, "name") + " removes the background of videos, not pictures: pick one from Connections → Image based → Background removal.");
        if (local != null && U.str(local, "role").equals("cutout")) {
            Path src = Config.UD.resolve(U.str(parent, "file"));
            if (U.str(parent, "file").toLowerCase(Locale.ROOT).endsWith(".svg")) return Resp.err(400, "It's an SVG drawing: give its shapes no background in the drawing itself.");
            Path tmp = null;
            try {
                byte[] png = ModelTests.callRole(via, "cutout", "/cutout", Files.readAllBytes(src), mime(src), 180);
                if (!Boolean.TRUE.equals(Transparency.ofBytes(png))) return Resp.err(502, U.str(local, "name") + " answered, but what came back still has its background.");
                tmp = Files.createTempFile("pixel-cutout-", ".png");
                Files.write(tmp, png);
                synchronized (Store.LOCK) { if (Store.IMAGES.get(id) != parent) return GONE.get(); Map<String, Object> k = keep(parent, tmp, "cutout.png", via); return Resp.ok(U.obj("image", Library.imageOut(parent), "variant", k.get("variant"))); }
            } catch (IllegalArgumentException e) {
                return Resp.err(400, e.getMessage());
            } catch (IOException e) {
                if (String.valueOf(e.getMessage()).contains("no subject found"))
                    return Resp.err(422, U.str(local, "name") + " found no single subject in this picture: it cuts out one clear person, animal or object, not a scene (a street, a landscape, a sky). Try a website remover (it opens in a new tab), or another picture.");
                return Resp.err(502, "Removing the background didn't work: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Resp.err(500, "Interrupted");
            } finally {
                U.deleteQuietly(tmp);
            }
        }
        if (site == null || !"background-removal".equals(Config.siteKind(site))) return Resp.err(400, "Pick a connection from Connections → Image based → Background removal.");
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent) return GONE.get(); 
            parent.put("cutout_wait", U.obj("site", via, "since", U.now()));
            MediaStore.saveImage(parent);
        }
        return Resp.ok(U.obj("waiting", true, "url", U.str(site, "url"), "image", Library.imageOut(parent)));
    }

    /** The answer when the picture was deleted while its background was being removed (review 2026-12-08 #11):
     *  checked under the lock just before saving, so a deleted picture isn't written back. */
    static final java.util.function.Supplier<Resp> GONE = () -> Resp.err(409, "The picture was deleted meanwhile, so nothing was saved.");

    public static String mime(Path f) {
        return switch (FileTypes.ext(f)) { case ".png" -> "image/png"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; default -> "image/jpeg"; };
    }

    /** Keeps a cut-out of parent (from file) as its variant "No background" (2026-12-03; before, a hidden picture
     *  beside it). Returns {id: the picture's, variant: the new variant's id, name, file}. Under the lock. */
    public static Map<String, Object> keep(Map<String, Object> parent, Path file, String filename, String via) throws IOException {
        String name = U.str(parent, "name");
        String saved = Images.save(file, filename, "library", name + " (no background)", 2048);
        String by = removerName(via);
        Map<String, Object> v = Variants.add(parent, Variants.freeName(parent, Variants.NO_BG), saved, by.isBlank() ? "background removal" : "background removal: " + by);   // who made it is its source
        v.put("transparent", true);
        v.put("cutout_by", via);
        parent.remove("cutout_wait");
        Variants.save(parent);
        return U.obj("id", U.str(parent, "id"), "variant", U.str(v, "id"), "name", name, "file", saved);
    }

    static String removerName(String via) {
        Map<String, Object> site = SiteData.allSites().get(via);
        return site != null ? U.str(site, "name") : ModelRunner.entry(via) != null ? U.str(ModelRunner.entry(via), "name") : "";
    }

    /** Cut-outs made before 2026-11-29 (evening) carried the remover's name as a tag: it's their source now. Once, on load. */
    public static void dropRemoverTags() {
        for (Map<String, Object> x : Store.IMAGES.values()) {
            if (!U.truthy(x, "parent")) continue;
            List<Object> tags = new ArrayList<>(U.list(x.get("tags")));
            if (tags.size() < 2 || !tags.contains(TAG)) continue;
            String by = removerName(U.str(x, "cutout_by"));
            boolean changed = tags.removeIf(t -> !TAG.equals(t) && (String.valueOf(t).contains("background remov") || (!by.isBlank() && by.toLowerCase(Locale.ROOT).startsWith(String.valueOf(t)))));
            if (!changed) continue;
            x.put("tags", tags);
            if (!U.str(x, "source").contains(":") && !by.isBlank()) x.put("source", "background removal: " + by);
            MediaStore.saveImage(x);
        }
    }

    /** A picture's newest variant without its background, or null. */
    static Map<String, Object> of(String parentId) {
        Map<String, Object> img = Store.IMAGES.get(parentId), best = null;
        if (img == null) return null;
        for (Map<String, Object> v : Variants.list(img))
            if (U.truthy(v, "cutout_by") && (best == null || U.str(v, "created").compareTo(U.str(best, "created")) > 0)) best = v;
        return best;
    }
}
