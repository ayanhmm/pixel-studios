package pixelstudios.ai.service;

import pixelstudios.util.Keys;
import pixelstudios.ai.Cutout;
import pixelstudios.ai.CutoutVersions;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.CutoutService;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Transparency;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Remove background: cancelling, the owner's own result, a model on this Mac, or waiting for a site. */
public final class CutoutServiceImpl implements CutoutService {
    /** The answer when the picture was deleted while its background was being removed (review 2026-12-08 #11):
     *  checked under the lock just before saving, so a deleted picture isn't written back. */
    private static final java.util.function.Supplier<Response> GONE = () -> Response.err(409, "The picture was deleted meanwhile, so nothing was saved.");

    private static Map<String, Object> find(String id) {
        synchronized (Store.LOCK) { return Store.IMAGES.get(id); }
    }

    private static Response refusalOf(Map<String, Object> parent) {
        if (parent == null) return Response.err(404, "No such picture.");
        if (Util.truthy(parent, Keys.PARENT)) return Response.err(400, "That's already a cut-out: remove the background of its main picture.");
        return null;
    }

    @Override public Response refusal(String id) { return refusalOf(find(id)); }

    @Override public Response cancel(String id) {
        Map<String, Object> parent = find(id);
        Response no = refusalOf(parent);
        if (no != null) return no;
        synchronized (Store.LOCK) { if (Store.IMAGES.get(id) != parent) return GONE.get(); parent.remove(Keys.CUTOUT_WAIT); MediaStore.saveImage(parent); }
        return Response.ok(Library.imageOut(parent));
    }

    @Override public Response upload(String id, Path upload, String filename, String from) throws IOException {
        Map<String, Object> parent = find(id);
        Response no = refusalOf(parent);
        if (no != null) return no;
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose the picture the site gave you.");
        String via = from != null ? from : Util.str(Util.map(parent.get(Keys.CUTOUT_WAIT)), Keys.SITE);
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent) return GONE.get();
            try { Map<String, Object> k = Cutout.keep(parent, upload, filename, via); return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, k.get(Keys.VARIANT))); }
            catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        }
    }

    @Override public Response remove(String id, String via) throws IOException { return remove(id, via, null); }

    @Override public Response clean(String id, Map<String, Object> body) throws IOException { return CutoutCleanups.answer(id, body); }

    @Override public Response brushed(String id, Path upload, String variant, String strength) throws IOException { return CutoutCleanups.brushed(id, upload, variant, strength); }

    @Override public Response remove(String id, String via, Object clean) throws IOException {
        Map<String, Object> parent = find(id);
        Response no = refusalOf(parent);
        if (no != null) return no;
        Map<String, Object> site = SiteData.allSites().get(via);
        Map<String, Object> local = Models.entry(via, ModelRole.CUTOUT);
        if (site == null && local == null && !Models.installed() && via.startsWith("lm-")) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) a remover on this Mac, without the locally hosted models add-on
        if (site != null && "background-removal".equals(Config.siteKind(site)) && !Config.siteMedia(site).contains("image"))   // local models are among the sites too
            return Response.err(400, Util.str(site, Keys.NAME) + " removes the background of videos, not pictures: pick one from Connections → Image based → Background removal.");
        if (local != null) return removeHere(id, parent, local, via, Cutout.strengthOf(clean));
        if (site == null || !"background-removal".equals(Config.siteKind(site))) return Response.err(400, "Pick a connection from Connections → Image based → Background removal.");
        synchronized (Store.LOCK) {
            if (Store.IMAGES.get(id) != parent) return GONE.get();
            parent.put(Keys.CUTOUT_WAIT, Util.obj(Keys.SITE, via, Keys.SINCE, Util.now()));
            MediaStore.saveImage(parent);
        }
        return Response.ok(Util.obj(Keys.WAITING, true, Keys.URL, Util.str(site, Keys.URL), Keys.IMAGE, Library.imageOut(parent)));
    }

    /** With a remover on this Mac: done at once. */
    private static Response removeHere(String id, Map<String, Object> parent, Map<String, Object> local, String via, int strength) throws IOException {
        Path src = Config.ud().resolve(Util.str(parent, Keys.FILE));
        if (Util.str(parent, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg")) return Response.err(400, "It's an SVG drawing: give its shapes no background in the drawing itself.");
        Path tmp = null;
        try {
            byte[] png = Models.call(via, ModelRole.CUTOUT, Files.readAllBytes(src), Cutout.mime(src), 180);
            if (!Boolean.TRUE.equals(Transparency.ofBytes(png))) return Response.err(502, Util.str(local, Keys.NAME) + " answered, but what came back still has its background.");
            tmp = Files.createTempFile("pixel-cutout-", ".png");
            Files.write(tmp, png);
            CutoutVersions.Cleaned cleaned = null;
            String why = "";
            if (strength >= 0) {   // (2026-12-29) Clean after removal: outside the lock, against the picture it was cut from
                try { cleaned = CutoutVersions.run(src, tmp, strength, 0); } catch (IllegalArgumentException e) { why = e.getMessage(); }
            }
            synchronized (Store.LOCK) {
                if (Store.IMAGES.get(id) != parent) return GONE.get();
                Map<String, Object> k = Cutout.keep(parent, tmp, "cutout.png", via, cleaned, src, strength);
                Map<String, Object> out = Util.obj(Keys.IMAGE, Library.imageOut(parent), Keys.VARIANT, k.get(Keys.VARIANT));
                if (strength >= 0) out.put(Keys.CLEANED, CutoutCleanups.said(cleaned, why));
                return Response.ok(out);
            }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } catch (IOException e) {
            if (String.valueOf(e.getMessage()).contains("no subject found"))
                return Response.err(422, Util.str(local, Keys.NAME) + " found no single subject in this picture: it cuts out one clear person, animal or object, not a scene (a street, a landscape, a sky). Try a website remover (it opens in a new tab), or another picture.");
            return Response.err(502, "Removing the background didn't work: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }
}
