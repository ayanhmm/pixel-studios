package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.ai.LocalModels;
import pixelstudios.store.Store;
import pixelstudios.util.U;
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
    static List<Object> align(List<VoiceLines.Piece> pcs, List<double[]> spans, List<Object> heard) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < pcs.size() && i < spans.size(); i++) {
            String text = Voice.PAUSE.matcher(pcs.get(i).text()).replaceAll(" ").strip();
            if (text.isEmpty()) continue;
            String[] ws = text.split("\\s+");
            double s0 = spans.get(i)[0], s1 = spans.get(i)[1];
            List<Map<String, Object>> here = new ArrayList<>();
            for (Object o : heard) {
                Map<String, Object> w = U.map(o);
                double mid = (U.num(w, Keys.START) + U.num(w, Keys.END)) / 2;
                if (mid >= s0 && mid < s1) here.add(w);
            }
            if (here.size() == ws.length) {
                for (int k = 0; k < ws.length; k++) out.add(U.obj(Keys.WORD, ws[k], Keys.START, U.round3(U.num(here.get(k), Keys.START)), Keys.END, U.round3(U.num(here.get(k), Keys.END))));
                continue;
            }
            double a = here.isEmpty() ? s0 : Math.max(s0, U.num(here.get(0), Keys.START)), b = here.isEmpty() ? s1 : Math.min(s1, U.num(here.get(here.size() - 1), Keys.END));
            if (b - a < 0.05 * ws.length) { a = s0; b = s1; }
            double total = 0;
            for (String w : ws) total += weight(w);
            double t = a;
            for (String w : ws) {
                double d = (b - a) * weight(w) / total;
                out.add(U.obj(Keys.WORD, w, Keys.START, U.round3(t), Keys.END, U.round3(t + d)));
                t += d;
            }
        }
        return out;
    }
    static double weight(String w) { return 1 + w.replaceAll("[\\p{P}\\p{S}]", "").codePointCount(0, w.replaceAll("[\\p{P}\\p{S}]", "").length()); }

    /** The word-timing model for a project's voices: its pick (timing_model: a model's id, "none" for none), else the first. */
    static Map<String, Object> timingModel(String pick) {
        if ("none".equals(pick)) return null;
        synchronized (Store.LOCK) {
            Map<String, Object> own = pick == null || pick.isEmpty() ? null : LocalModels.ALL.get(pick);
            if (own != null && U.str(own, Keys.ROLE).equals("timing")) return new LinkedHashMap<>(own);
            for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, Keys.ROLE).equals("timing")) return new LinkedHashMap<>(x);
        }
        return null;
    }

    static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + (long) U.num(e, Keys.PORT) + path)).timeout(Duration.ofSeconds(300)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        return Voice.CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    static void ffmpeg(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException("ffmpeg: " + log.strip());
    }
}
