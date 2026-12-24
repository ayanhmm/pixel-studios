package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Word timings. */
final class VoiceTiming {
    /** The scene's own words with the times they're spoken. Whisper is used only for timing: what it writes can be wrong
     *  (Hinglish comes back in Urdu script or misspelt), so the words are always the script's. Within each piece (where it
     *  sits in the joined voice is known): when whisper heard as many words as the piece has, each takes its time; else the
     *  piece's words are spread over what whisper heard there (first start to last end), by length; with nothing heard,
     *  over the whole piece. */
    static List<Object> align(List<VoiceLines.Piece> pcs, List<double[]> spans, List<Object> heard) { return align(pcs, spans, heard, List.of()); }

    /** The least share of a piece's talking whisper must have heard for its times to be believed. */
    static final double HEARD_ENOUGH = 0.6;

    /** speech: where the joined voice really has sound (SpeechAlign.speech). (2026-12-24) When whisper heard only a small
     *  stretch of it, the piece's words go over where it speaks: all of a line's words sat in its first second. */
    static List<Object> align(List<VoiceLines.Piece> pcs, List<double[]> spans, List<Object> heard, List<double[]> speech) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < pcs.size() && i < spans.size(); i++) {
            String text = Voice.PAUSE.matcher(pcs.get(i).text()).replaceAll(" ").strip();
            if (text.isEmpty()) continue;
            String[] ws = text.split("\\s+");
            double s0 = spans.get(i)[0], s1 = spans.get(i)[1];
            List<Map<String, Object>> here = new ArrayList<>();
            for (Object o : heard) {
                Map<String, Object> w = Util.map(o);
                double mid = (Util.num(w, Keys.START) + Util.num(w, Keys.END)) / 2;
                if (mid >= s0 && mid < s1) here.add(w);
            }
            double[] talk = speechWithin(speech, s0, s1);
            double got = here.isEmpty() ? 0 : Util.num(here.get(here.size() - 1), Keys.END) - Util.num(here.get(0), Keys.START);
            boolean missed = talk != null && got < HEARD_ENOUGH * (talk[1] - talk[0]);
            if (here.size() == ws.length && !missed) {
                for (int k = 0; k < ws.length; k++) out.add(Util.obj(Keys.WORD, ws[k], Keys.START, Util.round3(Util.num(here.get(k), Keys.START)), Keys.END, Util.round3(Util.num(here.get(k), Keys.END))));
                continue;
            }
            double a = here.isEmpty() ? s0 : Math.max(s0, Util.num(here.get(0), Keys.START)), b = here.isEmpty() ? s1 : Math.min(s1, Util.num(here.get(here.size() - 1), Keys.END));
            if (missed) { a = talk[0]; b = talk[1]; }
            else if (b - a < 0.05 * ws.length) { a = s0; b = s1; }
            double total = 0;
            for (String w : ws) total += weight(w);
            double t = a;
            for (String w : ws) {
                double d = (b - a) * weight(w) / total;
                out.add(Util.obj(Keys.WORD, w, Keys.START, Util.round3(t), Keys.END, Util.round3(t + d)));
                t += d;
            }
        }
        return out;
    }
    /** From the first sound to the last of a voice's stretches inside [s0, s1]; null when there are none. */
    private static double[] speechWithin(List<double[]> speech, double s0, double s1) {
        double a = Double.MAX_VALUE, b = -1;
        for (double[] x : speech) {
            double from = Math.max(s0, x[0]), to = Math.min(s1, x[1]);
            if (to - from > 0.05) { a = Math.min(a, from); b = Math.max(b, to); }
        }
        return b > a ? new double[] {a, b} : null;
    }
    static double weight(String w) { return 1 + w.replaceAll("[\\p{P}\\p{S}]", "").codePointCount(0, w.replaceAll("[\\p{P}\\p{S}]", "").length()); }

    /** The word-timing model for a project's voices: its pick (timing_model: a model's id, "none" for none), else the first. */
    static Map<String, Object> timingModel(String pick) {
        if ("none".equals(pick)) return null;
        return Models.pick(pick, ModelRole.TIMING);
    }

    /** Asks a voice or word-timing model on this Mac (the locally hosted models add-on runs it). */
    static HttpResponse<byte[]> post(Map<String, Object> e, ModelRole role, byte[] data, String type, Map<String, String> headers) throws IOException, InterruptedException {
        return Models.ask(e, role, data, type, headers, 300);
    }

    static void ffmpeg(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException(Util.withToolAdvice("ffmpeg: " + log.strip()));
    }
}
