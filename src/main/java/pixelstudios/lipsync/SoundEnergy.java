package pixelstudios.lipsync;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * (2026-12-15, owner) Where a voice really has sound. Whisper's word ends often run on into the pause after a sentence, so
 * a mouth that follows them keeps moving over silence. This reads a WAV voice's loudness (one value per 10 ms) and finds
 * the last moment of sound inside a time window; the mouth is made to stop there. Plain Java (javax.sound); an audio it
 * can't read gives no answer and the word's own end is used.
 */
public final class SoundEnergy {
    /** The loudness of each 10 ms frame (RMS, 0 to 1) and the level below which a frame counts as silence. */
    public final double[] frames;
    public final double floor;
    static final double FRAME = 0.01;
    /** A frame is sound when it is louder than this share of the voice's usual speaking level (about -26 dB). */
    static final double RELATIVE = 0.05;
    /** Sound must last this many frames in a row (30 ms) to count: a click or a breath doesn't. */
    static final int HOLD = 3;

    SoundEnergy(double[] frames) {
        this.frames = frames;
        double[] loud = Arrays.stream(frames).filter(v -> v > 1e-4).sorted().toArray();
        double usual = loud.length == 0 ? 0 : loud[(int) Math.min(loud.length - 1, Math.floor(loud.length * 0.9))];
        this.floor = Math.max(usual * RELATIVE, 0.002);
    }

    /** The loudness of a WAV file (null when it can't be read, or isn't PCM). */
    public static SoundEnergy read(Path wav) {
        try {
            if (wav == null || !Files.isRegularFile(wav) || Files.size(wav) > 80_000_000L) return null;
            try (AudioInputStream in0 = AudioSystem.getAudioInputStream(wav.toFile())) {
                AudioFormat f = in0.getFormat();
                AudioInputStream in = in0;
                if (f.getEncoding() != AudioFormat.Encoding.PCM_SIGNED || f.getSampleSizeInBits() != 16 || f.isBigEndian())
                    in = AudioSystem.getAudioInputStream(new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.getSampleRate(), 16, f.getChannels(), f.getChannels() * 2, f.getSampleRate(), false), in0);
                return of(in.readAllBytes(), in.getFormat().getChannels(), in.getFormat().getSampleRate());
            }
        } catch (Exception e) {   // not a WAV, or unreadable
            return null;
        }
    }

    /** The loudness of little-endian 16-bit samples. */
    static SoundEnergy of(byte[] pcm, int channels, float rate) {
        int step = Math.max(1, channels) * 2, per = Math.max(1, (int) Math.round(rate * FRAME)), n = pcm.length / step, count = n / per;
        double[] out = new double[count];
        for (int k = 0; k < count; k++) {
            double sum = 0;
            for (int i = k * per; i < (k + 1) * per; i++) {
                double mix = 0;
                for (int c = 0; c < Math.max(1, channels); c++) { int o = i * step + c * 2; mix += (short) ((pcm[o] & 0xff) | (pcm[o + 1] << 8)) / 32768.0; }
                mix /= Math.max(1, channels);
                sum += mix * mix;
            }
            out[k] = Math.sqrt(sum / per);
        }
        return new SoundEnergy(out);
    }

    /** How long after the window's start (seconds) the last sound in [start, end] ends: 0 when the window is silent. */
    public double soundLength(double start, double end) {
        int a = Math.max(0, (int) Math.floor(start / FRAME)), b = Math.min(frames.length, (int) Math.ceil(end / FRAME));
        int run = 0;
        for (int k = b - 1; k >= a; k--) {
            run = frames[k] > floor ? run + 1 : 0;
            if (run >= HOLD) return Math.max(0, Math.min(end - start, Math.round((k + run) * FRAME * 1000) / 1000.0 - start));   // the sound ends where its run ends
        }
        return 0;
    }
}
