package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** The Test of an own online model: one small request of its role, and what came back, in words or to see and hear. */
final class OwnTest {
    private OwnTest() {}

    private static final int WAIT = 120;

    /** How a test request is asked: of his own model, or of a company's. */
    interface Ask { Answer ask(ModelRole role, byte[] data, String type, Map<String, String> headers, int timeout) throws InterruptedException; }

    static Response run(Map<String, Object> own, String key, String text) throws InterruptedException {
        return run(ModelRole.of(Util.str(own, Keys.ROLE)), Util.list(own.get(Keys.VOICES)), text,
                (role, data, type, headers, timeout) -> OwnAsk.ask(own, key, role, data, type, headers, timeout));
    }

    /** One small request of a role, asked the given way. Only roles whose test request is small are tested (not video, music, clips). */
    static Response run(ModelRole role, List<Object> voices, String text, Ask asker) throws InterruptedException {
        String words = text.isBlank() ? "Hello! This is a test from Pixel Studios." : Util.cut(text.strip(), OnlineModels.LONGEST);
        byte[] ask;
        String type = "application/json";
        switch (role) {
            case VOICE -> ask = json(Util.obj(Keys.TEXT, words, Keys.VOICE, voices.isEmpty() ? "" : String.valueOf(voices.get(0))));
            case TIMING -> { ask = silence(); type = "audio/wav"; }
            case IMAGE -> ask = json(Util.obj(Keys.PROMPT, text.isBlank() ? "A red apple on a wooden table" : words, Keys.WIDTH, 512, Keys.HEIGHT, 512));
            case SCORE -> ask = json(Util.obj(Keys.KIND, "text", Keys.TITLE, "Test", Keys.DESCRIPTION, "", Keys.TEXT, words));
            case CUTOUT -> { ask = picture(); type = "image/png"; }
            case EMBEDDER -> ask = json(Util.obj("texts", List.of(words)));
            case RENDER -> ask = json(Util.obj("html", "<!doctype html><body style=\"margin:0;background:#123\"></body>", Keys.WIDTH, 320, Keys.HEIGHT, 180, "fps", 10, "duration", 1));
            default -> { return Response.err(400, "It can't be tested."); }
        }
        Answer a = asker.ask(role, ask, type, Map.of("X-Language", "en"), WAIT);
        if (a.statusCode() != 200) return Response.err(a.statusCode(), a.error());
        return Response.ok(shown(role, a));
    }

    /** What the pop-up shows: a sound to hear, a picture to see, or what it answered. */
    private static Map<String, Object> shown(ModelRole role, Answer a) {
        String said = new String(a.body(), StandardCharsets.UTF_8);
        try {
            return switch (role) {
                case VOICE -> Util.obj(Keys.AUDIO, "data:" + a.type() + ";base64," + b64(a.body()));
                case IMAGE, CUTOUT -> {
                    if (a.type().startsWith("image/")) yield Util.obj(Keys.IMAGE, "data:" + a.type() + ";base64," + b64(a.body()));
                    List<Object> pics = Util.list(Util.map(Json.parse(said)).get(Keys.IMAGES));
                    yield pics.isEmpty() ? Util.obj(Keys.SAID, "It answered, but without a picture.") : Util.obj(Keys.IMAGE, "data:image/png;base64," + pics.get(0));
                }
                case TIMING -> Util.obj(Keys.SAID, "It answered with word timings (" + Util.list(Util.map(Json.parse(said)).get(Keys.WORDS)).size() + " words in a second of silence).");
                case EMBEDDER -> {
                    List<Object> v = Util.list(Util.map(Json.parse(said)).get("vectors"));
                    yield Util.obj(Keys.SAID, v.isEmpty() ? "It answered without a list of numbers." : "It answered with a list of " + Util.list(v.get(0)).size() + " numbers.");
                }
                case SCORE -> Util.obj(Keys.SAID, "It answered: " + Util.cut(said.strip(), 300));
                case RENDER -> Util.obj(Keys.SAID, "It answered with " + (a.type().startsWith("video/") ? "a video" : a.type()) + " (" + Math.max(1, a.body().length / 1024) + " KB).");
                default -> Util.obj(Keys.SAID, "It answered.");
            };
        } catch (RuntimeException e) { return Util.obj(Keys.SAID, "It answered, but not in a way the studio can read."); }
    }

    private static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

    private static byte[] json(Object o) { return Json.write(o).getBytes(StandardCharsets.UTF_8); }

    /** One second of silence: a 16 kHz, 16-bit mono WAV. */
    static byte[] silence() {
        int rate = 16000, size = rate * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + size).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII))
                .putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(size);
        return b.array();
    }

    /** A small picture with something in the middle to cut out. */
    static byte[] picture() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(Color.WHITE); g.fillRect(0, 0, 64, 64);
        g.setColor(new Color(200, 40, 40)); g.fillOval(16, 16, 32, 32);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try { ImageIO.write(img, "png", out); } catch (IOException e) { throw new IllegalStateException(e); }
        return out.toByteArray();
    }
}
