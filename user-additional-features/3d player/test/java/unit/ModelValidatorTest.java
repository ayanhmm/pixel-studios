package addontests.player3d.unit;

import pixelstudios.addons.player3d.validation.ModelValidator;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static testsupport.helpers.Check.eq;

/** Unit tests: an uploaded model file, and the name and poster of a model. */
public final class ModelValidatorTest {
    private ModelValidatorTest() {}

    private static String file(String text, String ext) throws IOException {
        Path f = Files.createTempFile(Config.ud(), "model-", ext);
        try {
            Files.writeString(f, text);
            return ModelValidator.fileError(f, ext);
        } finally { Files.delete(f); }
    }

    public static void run() throws IOException {
        eq(file("glTF....", ".glb"), null);
        eq(file("nope", ".glb"), "That isn't a .glb file (it should start with “glTF”).");
        eq(file("x", ".obj"), "Choose a 3D model file: .glb (one file) or a self-contained .gltf.");
        eq(file("{}", ".gltf"), "That isn't a glTF file.");
        eq(file("{\"asset\":{},\"buffers\":[{\"uri\": \"a.bin\"}]}", ".gltf"), "That .gltf points at other files (textures or a .bin). Save it as one .glb file instead.");
        eq(file("{\"asset\":{},\"buffers\":[{\"uri\":\"data:x\"}]}", ".gltf"), null);

        String png = "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        eq(ModelValidator.formError("Hero", png), null);
        eq(ModelValidator.formError("", png), "Give it a name of at most 80 characters.");
        eq(ModelValidator.formError("Hero", "data:image/jpeg;base64,AAAA"), "The picture must be a PNG (a data: address).");
        eq(ModelValidator.formError("Hero", "data:image/png;base64,!!"), "The picture isn't a PNG.");
        eq(ModelValidator.formError("Hero", "data:image/png;base64,AAAAAAAAAAAA"), "The picture isn't a PNG.");
    }
}
