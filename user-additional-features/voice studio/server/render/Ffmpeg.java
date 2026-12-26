package pixelstudios.addons.voicestudio.render;

import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** One ffmpeg command, its log in the error when it fails. */
final class Ffmpeg {
    private Ffmpeg() {}

    /** What ffmpeg writes as 32-bit samples, as numbers (its messages go to the error when it fails). */
    static float[] samples(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-v", "quiet", "-nostdin"));
        cmd.addAll(args);
        cmd.addAll(List.of("-f", "f32le", "-"));
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        byte[] raw = p.getInputStream().readAllBytes();
        if (p.waitFor() != 0) throw new IOException(Util.withToolAdvice("ffmpeg couldn't read the sound"));
        return SpeechBalance.floats(raw);
    }

    static void run(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException(Util.withToolAdvice("ffmpeg: " + Util.head(log.strip(), 400)));
    }
}
