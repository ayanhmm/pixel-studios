package pixelstudios.web.addons;

import testsupport.helpers.Http;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.regex.Matcher;

import static testsupport.helpers.Check.check;

/** Making test sounds, and looking inside the sounds and pictures the studio makes. */
public final class AudioChecks {
    private AudioChecks() {}

    /** What a WAV file says it is, and its 16-bit samples. */
    public record Wav(int rate, int channels, int width, int frames, short[] samples) {
        /** The loudest sample, as a share of full scale. */
        public double peak() {
            int m = 0;
            for (short v : samples) m = Math.max(m, Math.abs((int) v));
            return m / 32768.0;
        }
    }

    public static Wav wav(byte[] raw) {
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        check(raw.length > 12 && new String(raw, 0, 4, StandardCharsets.US_ASCII).equals("RIFF") && new String(raw, 8, 4, StandardCharsets.US_ASCII).equals("WAVE"), "not a WAV file");
        int rate = 0, channels = 0, width = 0;
        for (int at = 12; at + 8 <= raw.length; ) {
            String id = new String(raw, at, 4, StandardCharsets.US_ASCII);
            int n = b.getInt(at + 4);
            if (id.equals("fmt ")) {
                channels = b.getShort(at + 10);
                rate = b.getInt(at + 12);
                width = b.getShort(at + 22) / 8;
            } else if (id.equals("data")) {
                int len = Math.min(n, raw.length - at - 8);
                short[] s = new short[len / 2];
                for (int i = 0; i < s.length; i++) s[i] = b.getShort(at + 8 + 2 * i);
                return new Wav(rate, channels, width, len / (channels * width), s);
            }
            at += 8 + n + (n & 1);
        }
        throw new AssertionError("a WAV file with no sound in it");
    }

    /** The file the studio serves for a render answer; it must be a WAV. */
    public static byte[] served(String url) {
        Http.Res r = Support.get("/" + url);
        check(r.status() == 200 && r.bytes().length >= 4 && new String(r.bytes(), 0, 4, StandardCharsets.US_ASCII).equals("RIFF"), r.status(), url);
        return r.bytes();
    }

    /** A sine tone file made with ffmpeg. */
    public static Path tone(Path out, String source, Object... more) {
        java.util.List<Object> args = new java.util.ArrayList<>(java.util.List.of("-f", "lavfi", "-i", source));
        args.addAll(java.util.List.of(more));
        args.add(out);
        Media.ffmpeg(args.toArray());
        return out;
    }

    public static byte[] toneBytes(Path out, String source, Object... more) { return Text.bytes(tone(out, source, more)); }

    /** A red square picture. */
    public static Path redPicture(Path out) {
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=400x400", "-frames:v", "1", out);
        return out;
    }

    /** The colour {r, g, b} at a share of a 1080x1920 frame, t seconds in. */
    public static int[] pixel(Path video, double t, double fx, double fy) {
        int w = 1080, h = 1920;
        byte[] raw = Programs.run("ffmpeg", "-v", "error", "-ss", t, "-i", video, "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
        int i = ((int) (fy * h) * w + (int) (fx * w)) * 3;
        check(raw.length >= i + 3, "no frame at", t, video);
        return new int[] {raw[i] & 255, raw[i + 1] & 255, raw[i + 2] & 255};
    }

    /** The mean or max loudness (dB) of a stretch of a file's sound; silent when ffmpeg says nothing. */
    public static double loudness(Path file, String which, double from, double seconds, double silent) {
        String err = Programs.run("ffmpeg", "-v", "info", "-ss", from, "-t", seconds, "-i", file, "-af", "volumedetect", "-f", "null", "-").stderr();
        Matcher m = Text.search(which + "_volume: (-?[\\d.]+|-inf) dB", err);
        return m == null || m.group(1).equals("-inf") ? silent : Double.parseDouble(m.group(1));
    }
}
