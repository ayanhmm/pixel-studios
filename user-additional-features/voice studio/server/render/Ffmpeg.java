package pixelstudios.addons.voicestudio.render;

import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** One ffmpeg command, its log in the error when it fails. */
final class Ffmpeg {
    private Ffmpeg() {}

    static void run(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException(Util.withToolAdvice("ffmpeg: " + Util.head(log.strip(), 400)));
    }
}
