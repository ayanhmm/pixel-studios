package addontests.player3d.unit;

import pixelstudios.addons.player3d.dao.ModelFiles;
import pixelstudios.addons.player3d.service.ModelServiceImpl;
import pixelstudios.addons.player3d.service.SceneEmbedderImpl;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Util;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: where the models are, adding one that wasn't uploaded, and a scene with no 3D character. */
public final class ModelServiceTest {
    private ModelServiceTest() {}

    public static void run() throws IOException {
        eq(ModelFiles.modelsDir().toString(), CatalogDao.picturesDir().resolve("models").toString());
        Files.createDirectories(ModelFiles.modelsDir());
        Path glb = Files.createTempFile(ModelFiles.modelsDir(), "unit-", ".glb");
        try {
            Files.writeString(glb, "glTF unit");
            byte[] back = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(ModelFiles.packed(glb)))).readAllBytes();
            eq(new String(back, StandardCharsets.UTF_8), "glTF unit", "packed is gzip in base64");

            ModelServiceImpl models = new ModelServiceImpl();
            eq((long) models.add(Util.obj("name", "x", "file", "not/there.glb")).status(), 400L);
            eq((long) models.add(Util.obj("name", "", "file", pixelstudios.store.dao.UserData.relative(glb))).status(), 400L);
            check(Files.isRegularFile(glb), "a refused form leaves the upload");
            eq((long) models.list().status(), 200L);

            String plain = "<div>no 3D here</div>";
            eq(new SceneEmbedderImpl().expand(plain), plain);
        } finally { Files.deleteIfExists(glb); }
    }
}
