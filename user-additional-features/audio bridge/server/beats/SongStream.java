package pixelstudios.addons.audiobridge.beats;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/**
 * Listens to a sound file through ffmpeg: one channel, 11,025 samples a second, read in small pieces straight into an
 * {@link OnsetStrength}, so even a ten-minute song needs only a few kilobytes at a time.
 */
public final class SongStream {
    private SongStream() {}

    /** Why it stopped early: the person pressed Cancel. */
    public static final class Cancelled extends Exception {
        private static final long serialVersionUID = 1L;
        public Cancelled() { super("Cancelled"); }
    }

    /** One sample at a time, from -1 to 1. */
    public interface Samples { void accept(float s); }

    /** Feeds {@code file} into {@code into}, telling {@code heard} the seconds heard so far; stops when {@code stop} says. */
    public static void listen(Path file, OnsetStrength into, DoubleConsumer heard, BooleanSupplier stop) throws IOException, Cancelled {
        read(file, into::accept, n -> heard.accept((double) n / OnsetStrength.RATE), stop);
    }

    /** The loudest moment of each hundredth of a second, 0 to 100: the wave the beat tool draws. */
    public static int[] peaks(Path file) throws IOException {
        int per = OnsetStrength.RATE / PEAKS_A_SECOND;
        int[][] out = {new int[4096]};
        int[] at = {0, 0};   // bucket, samples in it
        float[] loud = {0};
        try {
            read(file, s -> {
                loud[0] = Math.max(loud[0], Math.abs(s));
                if (++at[1] == per) {
                    if (at[0] == out[0].length) out[0] = java.util.Arrays.copyOf(out[0], at[0] * 2);
                    out[0][at[0]++] = Math.min(100, Math.round(loud[0] * 100));
                    at[1] = 0; loud[0] = 0;
                }
            }, n -> {}, () -> false);
        } catch (Cancelled e) {
            throw new IOException("Stopped", e);
        }
        return java.util.Arrays.copyOf(out[0], at[0]);
    }

    public static final int PEAKS_A_SECOND = 100;

    private static void read(Path file, Samples into, java.util.function.LongConsumer heard, BooleanSupplier stop) throws IOException, Cancelled {
        Process p = new ProcessBuilder(List.of("ffmpeg", "-v", "error", "-nostdin", "-i", file.toString(), "-vn", "-ac", "1",
                "-ar", String.valueOf(OnsetStrength.RATE), "-f", "s16le", "-")).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (InputStream in = p.getInputStream()) {
            byte[] buf = new byte[16384];
            int carry = -1, n, count = 0;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                int i = 0;
                if (carry >= 0) { into.accept((short) ((buf[0] << 8) | carry) / 32768f); carry = -1; i = 1; total++; }
                for (; i + 1 < n; i += 2, total++) into.accept((short) ((buf[i + 1] << 8) | (buf[i] & 0xff)) / 32768f);
                if (i < n) carry = buf[i] & 0xff;
                if (++count % 8 == 0) {
                    if (stop.getAsBoolean()) throw new Cancelled();
                    heard.accept(total);
                }
            }
            if (p.waitFor() != 0 && total == 0) throw new IOException("ffmpeg couldn't read this sound.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Cancelled();
        } finally {
            p.destroyForcibly();
        }
    }
}
