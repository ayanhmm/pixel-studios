package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.api.CropBox;
import pixelstudios.catalog.api.ImageDrawingService;
import pixelstudios.catalog.validation.CropBoxValidator;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;

/** A picture's drawing changed on the drawing desk, or cropped. */
public final class ImageDrawingServiceImpl implements ImageDrawingService {
    @Override public Response changeSvg(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> e = Store.IMAGES.get(id);
        if (e == null) return Response.err(404, "No such picture.");
        if (!Util.str(e, Keys.FILE).startsWith("media/images/library/") || !Util.str(e, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") || Util.truthy(e, Keys.LOTTIE))
            return Response.err(400, "Only an SVG in Catalog → Images can be changed on the drawing desk.");
        String svg;
        if (Boolean.TRUE.equals(body.get(CatalogKeys.UNDO))) {   // back to the drawing before the last change
            String prev = Util.str(Util.map(e.get(Keys.EDITED)), CatalogKeys.PREVIOUS);
            if (prev.isEmpty() || !Files.exists(Config.ud().resolve(prev))) return Response.err(400, "There's no earlier drawing to go back to.");
            svg = Files.readString(Config.ud().resolve(prev));
        } else svg = Util.str(body, Keys.SVG);
        try { Images.replaceSvg(e, svg); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        Images.noteRig(e, Config.ud().resolve(Util.str(e, Keys.FILE)));
        LibraryRigs.syncRig(e);
        Transparency.note(e, Config.ud().resolve(Util.str(e, Keys.FILE)));
        e.put(Keys.UPDATED, Util.stamp());
        MediaStore.saveImageAndIndex(e);
        return Response.ok(Library.imageOut(e));
    }

    @Override public Response crop(String id, Map<String, Object> body) throws IOException {
        Map<String, Object> e = Store.IMAGES.get(id);
        if (e == null) return Response.err(404, "No such picture.");
        String bad = CropBoxValidator.error(e, body);
        if (bad != null) return Response.err(400, bad);
        CropBox box = CropBox.of(body);
        try { Images.crop(e, box.x(), box.y(), box.w(), box.h()); }
        catch (IOException | RuntimeException x) { return Response.err(400, "It couldn't be cropped: " + x.getMessage()); }
        MediaStore.saveImageAndIndex(e);
        return Response.ok(Library.imageOut(e));
    }
}
