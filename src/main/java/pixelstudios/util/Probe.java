package pixelstudios.util;

import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;

/** What ffprobe says about a media file. */
public final class Probe {
    private Probe() {}

    public static String probe(Path p, String entries, String stream) {
        List<String> cmd = new ArrayList<>(List.of("ffprobe", "-v", "error"));
        if (stream != null) cmd.addAll(List.of("-select_streams", stream));
        cmd.addAll(List.of("-show_entries", entries, "-of", "csv=p=0", p.toString()));
        return Util.run(cmd, null).outText();
    }
    public static double duration(Path p) {
        try { return Util.round3(Double.parseDouble(probe(p, "format=duration", null))); } catch (NumberFormatException e) { return 0.0; }
    }
}
