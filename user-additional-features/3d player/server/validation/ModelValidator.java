package pixelstudios.addons.player3d.validation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.regex.Pattern;

/** Checks an uploaded model file, and what is sent to add it as a picture. */
public final class ModelValidator {
    private ModelValidator() {}

    static final long MAX_MODEL = 60_000_000;
    private static final String POSTER_PREFIX = "data:image/png;base64,";

    /** Why this uploaded file (its name ending in ext) can't be kept, or null. */
    public static String fileError(Path upload, String ext) throws IOException {
        if (!ext.equals(".glb") && !ext.equals(".gltf")) return "Choose a 3D model file: .glb (one file) or a self-contained .gltf.";
        if (Files.size(upload) > MAX_MODEL) return "That model is over 60 MB.";
        byte[] head = new byte[4];
        try (var in = Files.newInputStream(upload)) { in.read(head); }
        if (ext.equals(".glb") && !new String(head, StandardCharsets.ISO_8859_1).equals("glTF")) return "That isn't a .glb file (it should start with “glTF”).";
        if (ext.equals(".gltf")) {
            String text = Files.readString(upload);
            if (!text.contains("\"asset\"")) return "That isn't a glTF file.";
            java.util.regex.Matcher m = Pattern.compile("\"uri\"\\s*:\\s*\"(?!data:)").matcher(text);
            if (m.find()) return "That .gltf points at other files (textures or a .bin). Save it as one .glb file instead.";
        }
        return null;
    }

    /** Why a model can't have this name and poster (a data: PNG), or null. */
    public static String formError(String title, String poster) {
        if (title.isEmpty() || title.length() > 80) return "Give it a name of at most 80 characters.";
        return pictureError(poster);
    }

    /** Why this can't be a model's poster or preview picture (a data: PNG), or null. */
    public static String pictureError(String picture) {
        if (!picture.startsWith(POSTER_PREFIX) || picture.length() > 14_000_000) return "The picture must be a PNG (a data: address).";
        byte[] png = png(picture);
        return png == null || png.length < 8 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G' ? "The picture isn't a PNG." : null;
    }

    /** The bytes of a poster that starts as a data: PNG, or null when they can't be read. */
    public static byte[] png(String poster) {
        try { return Base64.getDecoder().decode(poster.substring(POSTER_PREFIX.length())); } catch (IllegalArgumentException e) { return null; }
    }
}
