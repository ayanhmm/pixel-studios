package pixelstudios.addons.player3d.service;

import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.addons.player3d.api.StageService;
import pixelstudios.addons.player3d.validation.ModelValidator;
import pixelstudios.addons.player3d.validation.StageValidator;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * 3D scenes (2026-12-26): kept in the {@code scene3d} of a picture. Its file is one moment of it, so everything that knows pictures shows it, and a
 * studio without the 3D player uses that picture. Changed scenes keep the same file, because the cards of videos point at it.
 */
public final class StageServiceImpl implements StageService {
    @Override public Response set(Map<String, Object> body) throws IOException {
        String picture = Util.str(body, Keys.PICTURE), bad = StageValidator.error(body.get("scene"));
        if (bad == null && !picture.isEmpty()) bad = ModelValidator.pictureError(picture);
        if (bad != null) return Response.err(400, bad);
        synchronized (Store.LOCK) {
            Map<String, Object> image = Store.IMAGES.get(Util.str(body, Keys.ID));
            if (image == null) return Response.err(404, "No such picture.");
            if (Util.truthy(image, Keys.MODEL)) return Response.err(400, "A 3D scene goes on a picture, not on a 3D model.");
            if (!picture.isEmpty()) {
                if (!Util.truthy(image, Player3dKeys.SCENE3D)) return Response.err(400, "Only a 3D scene's own picture can be drawn again.");
                draw(image, picture);
            }
            image.put(Player3dKeys.SCENE3D, Util.map(body.get("scene")));
            MediaStore.saveImageAndIndex(image);
            return Response.ok(Library.imageOut(image));
        }
    }

    /** The new picture in the same file (written beside it first, so a stop halfway leaves the old one). */
    private static void draw(Map<String, Object> image, String picture) throws IOException {
        Path file = Config.ud().resolve(Util.str(image, Keys.FILE)).normalize();
        if (!file.startsWith(CatalogFiles.get().picturesDir().normalize()) || !Files.isRegularFile(file)) throw new IOException("its picture isn't in the library any more");
        Path beside = file.resolveSibling(file.getFileName() + ".part");
        Files.write(beside, ModelValidator.png(picture));
        Files.move(beside, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
