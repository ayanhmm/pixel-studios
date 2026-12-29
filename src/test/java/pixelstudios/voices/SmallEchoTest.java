package pixelstudios.voices;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-29): a very small echo no longer makes a voice fail. Its decays were written with two decimals, so
 *  a reverb just above 0.01 gave ffmpeg "0.00", which it refuses; normal echoes are written exactly as before. */
public final class SmallEchoTest {
    private SmallEchoTest() {}

    public static void run() throws Exception {
        sameAsBefore();
        neverZero();
        throughFfmpeg();
    }

    /** The echoes everyone uses keep their exact filter, so they sound the same. */
    static void sameAsBefore() {
        for (double r : new double[] {0.3, 0.5, 1.0, 0.05})
            eq(VoiceMaker.echo(r), String.format(java.util.Locale.ROOT, "aecho=0.8:0.88:60|110:%.2f|%.2f", 0.35 * r, 0.22 * r));
    }

    /** Just above the 0.01 cut-off and at about 0.02: no decay is 0. */
    static void neverZero() {
        for (double r : new double[] {0.0101, 0.011, 0.015, 0.02, 0.022}) {
            String f = VoiceMaker.echo(r);
            for (String d : f.substring(f.lastIndexOf(':') + 1).split("\\|")) check(Double.parseDouble(d) > 0, f);
        }
        eq(VoiceMaker.decay(0.0044), "0.0044");
    }

    /** A real ffmpeg takes each one, small and normal. */
    static void throughFfmpeg() throws Exception {
        Path dir = Files.createTempDirectory("pixel-echo-"), in = dir.resolve("in.wav");
        try {
            VoiceTiming.ffmpeg(List.of("-f", "lavfi", "-i", "sine=frequency=440:duration=0.6", "-ac", "1", in.toString()));
            for (double r : new double[] {0.0101, 0.02, 0.4, 1.0}) {
                Path out = dir.resolve("out-" + r + ".wav");
                VoiceMaker.shape(in, out, new VoiceLines.Piece("x", 1, 0, 0, r, 0));
                check(Files.size(out) > 1000, "no sound made with a reverb of " + r);
            }
        } finally {
            try (var s = Files.walk(dir)) { s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
    }
}
