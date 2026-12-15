package pixelstudios.ai.service;

import pixelstudios.util.Keys;
import pixelstudios.ai.Cutout;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.CutoutService;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Transparency;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Remove background: cancelling, the owner's own result, a model on this Mac, or waiting for a site. */
public final class CutoutServiceImpl implements CutoutService {
    /** The answer when the picture was deleted while its background was being removed (review 2026-12-08 #11):
     *  checked under the lock just before saving, so a deleted picture isn't written back. */
    private static final java.util.function.Supplier<Resp> GONE = () -> Resp.err(409, "The picture was deleted meanwhile, so nothing was saved.");

    private static Map<String, Object> find(String id) {
        synchronized (Store.LOCK) { return Store.IMAGES.get(id); }
    }

    private static Resp refusalOf(Map<String, Object> parent) {
        if (parent == null) return Resp.err(404, "No such picture.");
        if (U.truthy(parent, Keys.PARENT)) return Resp.err(400, "That's already a cut-out: remove the background of its main picture.");
        return null;
    }

    @Override public Resp refusal(String id) { return refusalOf(find(id)); }

    @Override public Resp cancel(String id) {
        Map<String, Object> parent = find(id);
        Resp no = refusalOf(parent);
        if (no != null) return no;
        synchronized (Store.LOCK) { if (Store.IMAGES.get(id) != parent) return GONE.get(); parent.remove(Keys.CUTOUT_WAIT); MediaStore.saveImage(parent); }
        return Resp.ok(Library.imageOut(parent));
    }

    @Override public Resp upload(String id, Path upload, String filename, String from) throws IOException {
        Map<String, Object> parent = find(id);
        Resp no = refusalOf(parent);
        if (no != null) return no;
        if (upload == null || !Images.EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose the picture the site gave you.");
        String via = from != null ? from : U.str(U.map(parent.get(Keys.CUTOUT_WAIT)), Keys.SITE);
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent) return GONE.get();
            try { Map<String, Object> k = Cutout.keep(parent, upload, filename, via); return Resp.ok(U.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, k.get(Keys.VARIANT))); }
            catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
        }
    }

    @Override public Resp remove(String id, String via) throws IOException {
        Map<String, Object> parent = find(id);
        Resp no = refusalOf(parent);
        if (no != null) return no;
        Map<String, Object> site = SiteData.allSites().get(via);
        Map<String, Object> local = Models.entry(via, ModelRole.CUTOUT);
        if (site == null && local == null && !Models.installed() && via.startsWith("lm-")) return Resp.err(404, Models.NO_MODELS);   // (2026-12-13) a remover on this Mac, without the locally hosted models add-on
        if (site != null && "background-removal".equals(Config.siteKind(site)) && !Config.siteMedia(site).contains("image"))   // local models are among the sites too
            return Resp.err(400, U.str(site, Keys.NAME) + " removes the background of videos, not pictures: pick one from Connections → Image based → Background removal.");
        if (local != null) return removeHere(id, parent, local, via);
        if (site == null || !"background-removal".equals(Config.siteKind(site))) return Resp.err(400, "Pick a connection from Connections → Image based → Background removal.");
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent) return GONE.get();
            parent.put(Keys.CUTOUT_WAIT, U.obj(Keys.SITE, via, Keys.SINCE, U.now()));
            MediaStore.saveImage(parent);
        }
        return Resp.ok(U.obj(Keys.WAITING, true, Keys.URL, U.str(site, Keys.URL), Keys.IMAGE, Library.imageOut(parent)));
    }

    /** With a remover on this Mac: done at once. */
    private static Resp removeHere(String id, Map<String, Object> parent, Map<String, Object> local, String via) throws IOException {
        Path src = Config.ud().resolve(U.str(parent, Keys.FILE));
        if (U.str(parent, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg")) return Resp.err(400, "It's an SVG drawing: give its shapes no background in the drawing itself.");
        Path tmp = null;
        try {
            byte[] png = Models.call(via, ModelRole.CUTOUT, Files.readAllBytes(src), Cutout.mime(src), 180);
            if (!Boolean.TRUE.equals(Transparency.ofBytes(png))) return Resp.err(502, U.str(local, Keys.NAME) + " answered, but what came back still has its background.");
            tmp = Files.createTempFile("pixel-cutout-", ".png");
            Files.write(tmp, png);
            synchronized (Store.LOCK) { if (Store.IMAGES.get(id) != parent) return GONE.get(); Map<String, Object> k = Cutout.keep(parent, tmp, "cutout.png", via); return Resp.ok(U.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, k.get(Keys.VARIANT))); }
        } catch (IllegalArgumentException e) {
            return Resp.err(400, e.getMessage());
        } catch (IOException e) {
            if (String.valueOf(e.getMessage()).contains("no subject found"))
                return Resp.err(422, U.str(local, Keys.NAME) + " found no single subject in this picture: it cuts out one clear person, animal or object, not a scene (a street, a landscape, a sky). Try a website remover (it opens in a new tab), or another picture.");
            return Resp.err(502, "Removing the background didn't work: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resp.err(500, "Interrupted");
        } finally {
            U.deleteQuietly(tmp);
        }
    }
}
