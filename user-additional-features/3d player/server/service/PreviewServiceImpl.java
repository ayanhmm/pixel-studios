package pixelstudios.addons.player3d.service;

import pixelstudios.addons.player3d.api.PreviewService;
import pixelstudios.addons.player3d.validation.ModelValidator;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The preview picture of a 3D model (2026-12-26): a picture file of its own beside the poster, named in the picture's {@code preview}. The
 * poster stays as it is, because scenes take the model's place and proportions from it.
 */
public final class PreviewServiceImpl implements PreviewService {
    @Override public Response set(Map<String, Object> body) throws IOException {
        String picture = Util.str(body, Keys.PICTURE);
        String bad = picture.isEmpty() ? null : ModelValidator.pictureError(picture);
        if (bad != null) return Response.err(400, bad);
        synchronized (Store.LOCK) {
            Map<String, Object> model = Store.IMAGES.get(Util.str(body, Keys.ID));
            if (model == null || !Util.truthy(model, Keys.MODEL)) return Response.err(404, "No such 3D model.");
            String was = Util.str(model, Keys.PREVIEW), name = Util.str(model, Keys.NAME);
            if (picture.isEmpty()) model.remove(Keys.PREVIEW); else model.put(Keys.PREVIEW, UserData.relative(written(name, picture)));
            MediaStore.saveImageAndIndex(model);
            drop(was, name);   // after the new record is saved
            return Response.ok(Library.imageOut(model));
        }
    }

    private static Path written(String name, String picture) throws IOException {
        Path folder = CatalogFiles.get().libraryPictures(), out = folder.resolve(Util.slug(name, "model") + "-preview-" + Util.hex(3) + ".png");
        Files.createDirectories(folder);
        return Files.write(out, ModelValidator.png(picture));
    }

    /** The preview it had goes to Recently deleted (only a file in the pictures folder). */
    private static void drop(String was, String name) {
        if (was.isEmpty()) return;
        Path file = Config.ud().resolve(was).normalize();
        if (file.startsWith(CatalogFiles.get().libraryPictures().normalize()) && Files.isRegularFile(file)) Bin.put(Keys.FILE, "Earlier preview picture of “" + name + "”", List.of(file), Util.obj());
    }
}
