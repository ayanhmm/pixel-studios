package pixelstudios.addons.onlinemodels;

import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;

/**
 * A chat model used as a judge (2027-01-01): the studio's scoring request {kind, title, description, text, file, mime} put as
 * one question, and its answer given back as words with a number in them, which the studio reads like any scorer's.
 */
final class Judge {
    private Judge() {}

    /** The largest file sent to be judged. */
    static final long LARGEST = 20L * 1024 * 1024;

    static String prompt(Map<String, Object> q) {
        String kind = Util.str(q, Keys.KIND).isEmpty() ? "piece" : Util.str(q, Keys.KIND);
        return "Score this " + kind + " from 0 to 100 for how well it matches what it should be, and how good it is."
                + "\nWhat it should be: " + Util.str(q, Keys.TEXT)
                + "\nAnswer with the score first, as a number alone on the first line, then one sentence on why.";
    }

    /** The file to be judged, in base64, when it is in the studio's data and small enough; else "". */
    static String base64(Map<String, Object> q) {
        String file = Util.str(q, Keys.FILE);
        if (file.isEmpty()) return "";
        Path p = Path.of(file).toAbsolutePath().normalize();
        try {
            if (!Util.inside(p, Config.ud().toAbsolutePath().normalize()) || !Files.isRegularFile(p) || Files.size(p) > LARGEST) return "";
            return Base64.getEncoder().encodeToString(Files.readAllBytes(p));
        } catch (IOException e) { return ""; }
    }

    /** The file, only when it is a picture. */
    static String picture(Map<String, Object> q) { return Util.str(q, Keys.MIME).startsWith("image/") ? base64(q) : ""; }

    static Answer score(Map<String, Object> own, String said) {
        return said.isBlank() ? Answer.no(502, Util.str(own, Keys.NAME) + " answered without a score.") : Answer.made(said.strip().getBytes(StandardCharsets.UTF_8), "text/plain");
    }
}
