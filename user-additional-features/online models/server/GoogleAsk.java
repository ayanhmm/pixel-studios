package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Google's Gemini API (2027-01-01), as aistudio.google.com/docs describes it: word timing (gemini-transcribe-1), a judge
 * (gemini-3.8-flash), pictures (Nano Banana), music (Lyria), video (Gemini Omni) through the Interactions API, and embeddings
 * (gemini-embedding-2) through batchEmbedContents. The key goes in x-goog-api-key; "store": false asks Google not to keep it.
 */
final class GoogleAsk {
    private GoogleAsk() {}

    /** The API revision the docs' examples send. */
    static final String REVISION = "2026-05-20";

    static Answer ask(Asked q) throws InterruptedException {
        Map<String, String> h = Map.of("x-goog-api-key", q.key(), "Api-Revision", REVISION);
        try {
            return switch (q.role()) {
                case TIMING -> timing(q, h);
                case SCORE -> {
                    Map<String, Object> ask = q.ask();
                    List<Object> input = new ArrayList<>(List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, Judge.prompt(ask))));
                    String file = Judge.base64(ask), mime = Util.str(ask, Keys.MIME);
                    if (!file.isEmpty()) input.add(Util.obj(Keys.TYPE, kindOf(mime), "mime_type", mime, "data", file));
                    Net.Res r = interact(q, h, input, null, null);
                    yield r.status() == 200 ? Judge.score(Util.obj(Keys.NAME, q.name()), text(r)) : q.refused(r);
                }
                case EMBEDDER -> {
                    List<Object> asks = new ArrayList<>();
                    for (Object t : Util.list(q.ask().get("texts")))
                        asks.add(Util.obj(Keys.MODEL, "models/" + q.model(), "content", Util.obj("parts", List.of(Util.obj(Keys.TEXT, String.valueOf(t))))));
                    Net.Res r = Calls.postJson(q.address() + "/models/" + q.model() + ":batchEmbedContents", h, Util.obj("requests", asks), q.timeout());
                    if (r.status() != 200) yield q.refused(r);
                    List<Object> vectors = new ArrayList<>();
                    for (Map<String, Object> e : Util.maps(Calls.json(r).get("embeddings"))) vectors.add(e.get("values"));
                    yield vectors.isEmpty() ? Answer.no(502, q.company() + " answered without numbers.") : Answer.json(Util.obj("vectors", vectors));
                }
                case IMAGE -> {
                    Map<String, Object> ask = q.ask();
                    Map<String, Object> format = Util.obj(Keys.TYPE, "image", "mime_type", "image/png", "aspect_ratio", ratio(Util.num(ask, Keys.WIDTH), Util.num(ask, Keys.HEIGHT), PICTURE_RATIOS), "image_size", "1K");
                    Net.Res r = interact(q, h, List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, Util.str(ask, Keys.PROMPT))), format, null);
                    yield r.status() == 200 ? made(q, r, "image", "image/png") : q.refused(r);
                }
                case MUSIC -> {
                    Map<String, Object> ask = q.ask();
                    Net.Res r = interact(q, h, List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, Made.musicPrompt(ask))), Util.obj(Keys.TYPE, "audio"), null);
                    yield r.status() == 200 ? made(q, r, "audio", "audio/wav") : q.refused(r);
                }
                case VIDEO_MAKER -> {
                    Map<String, Object> ask = q.ask();
                    List<Object> input = new ArrayList<>();
                    String image = Util.str(ask, Keys.IMAGE);
                    if (!image.isEmpty()) input.add(Util.obj(Keys.TYPE, "image", "mime_type", Made.mimeOf(image), "data", image.replaceFirst("^data:[^,]*,", "")));
                    input.add(Util.obj(Keys.TYPE, "text", Keys.TEXT, Made.videoPrompt(ask)));
                    Map<String, Object> format = Util.obj(Keys.TYPE, "video", "resolution", Util.str(ask, "resolution").isEmpty() ? "720p" : Util.str(ask, "resolution"),
                            "aspect_ratio", Util.str(ask, "aspect").equals("16:9") ? "16:9" : "9:16");
                    Net.Res r = interact(q, h, input, format, null);
                    yield r.status() == 200 ? made(q, r, "video", "video/mp4") : q.refused(r);
                }
                default -> Answer.no(400, q.name() + " can't do that.");
            };
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, q.company() + " answered in a way the studio can't read.");
        }
    }

    private static Answer timing(Asked q, Map<String, String> h) throws Net.PubError {
        Map<String, Object> mode = Util.obj(Keys.TYPE, "verbatim", "timestamp_granularities", List.of("word"));
        Map<String, Object> config = Util.obj("mode", mode);
        String lang = q.headers().getOrDefault("X-Language", "");
        if (lang.matches("[a-z]{2}(-[A-Z]{2})?")) config.put("language_codes", List.of(lang));
        String type = q.type() == null || q.type().isBlank() || q.type().startsWith("application/") ? "audio/wav" : q.type();
        Net.Res r = interact(q, h, List.of(Util.obj(Keys.TYPE, "audio", "mime_type", type, "data", Calls.b64(q.data()))), null, Util.obj("transcription_config", config));
        if (r.status() != 200) return q.refused(r);
        List<Object> words = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        for (Map<String, Object> c : blocks(r)) {
            if (!Util.str(c, Keys.TYPE).equals("text")) continue;
            all.append(Util.str(c, Keys.TEXT));
            for (Map<String, Object> a : Util.maps(c.get("annotations")))
                if (Util.str(a, Keys.TYPE).equals("word_info"))
                    words.add(Util.obj("word", Util.str(a, Keys.TEXT), "start", seconds(Util.str(a, "start_offset")), "end", seconds(Util.str(a, "end_offset"))));
        }
        if (words.isEmpty() && !all.toString().isBlank()) return Answer.no(502, q.company() + " answered without word timings: it can't time captions.");
        return Answer.json(Util.obj(Keys.WORDS, words, Keys.TEXT, all.toString().strip()));
    }

    private static Net.Res interact(Asked q, Map<String, String> h, List<Object> input, Map<String, Object> format, Map<String, Object> config) throws Net.PubError {
        Map<String, Object> body = new LinkedHashMap<>(Util.obj(Keys.MODEL, q.model(), "store", false, "input", input));
        if (format != null) body.put("response_format", format);
        if (config != null) body.put("generation_config", config);
        return Calls.postJson(q.address() + "/interactions", h, body, q.timeout());
    }

    /** The content blocks of the answer's model_output steps. */
    static List<Map<String, Object>> blocks(Net.Res r) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> step : Util.maps(Calls.json(r).get("steps")))
            if (Util.str(step, Keys.TYPE).equals("model_output")) out.addAll(Util.maps(step.get("content")));
        return out;
    }

    private static String text(Net.Res r) {
        StringBuilder s = new StringBuilder();
        for (Map<String, Object> c : blocks(r)) if (Util.str(c, Keys.TYPE).equals("text")) s.append(Util.str(c, Keys.TEXT));
        return s.toString();
    }

    /** The last block of this kind (image, audio, video), decoded. */
    private static Answer made(Asked q, Net.Res r, String kind, String type) {
        Map<String, Object> last = null;
        for (Map<String, Object> c : blocks(r)) if (Util.str(c, Keys.TYPE).equals(kind) && !Util.str(c, "data").isEmpty()) last = c;
        if (last == null) return Answer.no(502, q.company() + " answered without " + (kind.equals("image") ? "a picture" : kind.equals("audio") ? "a sound" : "a video") + ". Try again, or change the words.");
        String mime = Util.str(last, "mime_type");
        return Answer.made(Calls.unb64(Util.str(last, "data")), mime.isEmpty() ? type : mime);
    }

    static String kindOf(String mime) { return mime.startsWith("video/") ? "video" : mime.startsWith("audio/") ? "audio" : "image"; }

    /** "0.100s" → 0.1. */
    static double seconds(String s) {
        try { return Double.parseDouble(s.replaceAll("s$", "")); } catch (NumberFormatException e) { return 0; }
    }

    static final List<String> PICTURE_RATIOS = List.of("1:1", "3:4", "4:3", "9:16", "16:9", "2:3", "3:2", "4:5", "5:4", "21:9");

    /** The listed ratio nearest to width:height. */
    static String ratio(double w, double h, List<String> ratios) {
        if (w <= 0 || h <= 0) return ratios.get(0);
        String best = ratios.get(0);
        double want = w / h, gap = Double.MAX_VALUE;
        for (String r : ratios) {
            String[] p = r.split(":");
            double g = Math.abs(Math.log(Double.parseDouble(p[0]) / Double.parseDouble(p[1]) / want));
            if (g < gap) { gap = g; best = r; }
        }
        return best;
    }
}
