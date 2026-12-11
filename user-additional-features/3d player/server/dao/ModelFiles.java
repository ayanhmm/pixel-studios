package pixelstudios.addons.player3d.dao;

import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.addons.player3d.api.Player3dKeys;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/** Where the 3D models are, and a file of theirs read the way a scene carries it. */
public final class ModelFiles {
    private ModelFiles() {}

    public static Path modelsDir() { return CatalogFiles.get().picturesDir().resolve(Player3dKeys.MODELS_FOLDER); }

    /** A file squeezed (gzip) and written as base64: the renderer takes at most 20 MB, and a dressed character is 4 to 6 MB. */
    public static String packed(Path f) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(bytes)) { Files.copy(f, z); }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
