package pixelstudios;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A scene's voice, made on this Mac with any voice model in Connections (role "voice": goonj, Kokoro, or one added
 * later): POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice {model?, voice?, language?, style?}.
 *
 * <p>Two styles, chosen per project or video ({@code voice_style}, or per call):
 * <ul><li><b>plain</b> (the default): the scene's narration in one go, as the model reads it.
 * <li><b>expressive</b> (opt-in): the narration is spoken <b>line by line</b> (its own {@code lines}, or its narration
 * split at line breaks and sentence ends), each line with an <b>emotion</b> from the project's emotion table: its speed
 * is sent to the model, and its pitch (semitones), volume (dB) and reverb (0–1) are put on afterwards with ffmpeg;
 * {@code intensity} (0–1) scales how strongly. Lines are joined with pauses: each emotion's pause after it, a line's or
 * scene's {@code pause_after}, and {@code [pause 0.6]} markers inside the text.</ul>
 * Either way the voice becomes one WAV in Catalog → Audios (kind voice, filed under its video), the scene's word timings
 * come from Connections' word-timing model when there is one, and the scene keeps {@code voice: {audio, duration,
 * words?, style, model, voice, made, lines}}. Making it again moves the old one to Recently deleted.
 */
final class Voice {
    private Voice() {}

    static final List<String> STYLES = List.of("plain", "expressive");
    /** The emotion table every project starts with: speed (× the model's normal), pitch (semitones), volume (dB),
     *  reverb (0–1) and pause (seconds after a line). A project's own table changes or adds rows. */
    static final Map<String, Object> DEFAULT_EMOTIONS = new LinkedHashMap<>();
    static {
        Object[][] rows = {
            {"neutral", 1.0, 0.0, 0.0, 0.0, 0.25}, {"happy", 1.06, 1.0, 1.0, 0.0, 0.25}, {"excited", 1.12, 2.0, 2.0, 0.0, 0.2},
            {"curious", 1.0, 1.0, 0.0, 0.0, 0.35}, {"calm", 0.92, -0.5, -1.0, 0.1, 0.45}, {"sad", 0.86, -1.5, -2.0, 0.1, 0.6},
            {"serious", 0.95, -1.0, 0.0, 0.0, 0.4}, {"dramatic", 0.9, -1.0, 1.0, 0.25, 0.7}, {"whisper", 0.92, 0.0, -6.0, 0.05, 0.35},
            {"angry", 1.08, -0.5, 3.0, 0.0, 0.2}};
        for (Object[] r : rows) DEFAULT_EMOTIONS.put((String) r[0], U.obj("speed", r[1], "pitch", r[2], "volume", r[3], "reverb", r[4], "pause", r[5]));
    }
    private static final double[][] LIMITS = {{0.5, 2}, {-6, 6}, {-12, 12}, {0, 1}, {0, 3}};
    private static final List<String> COLS = List.of("speed", "pitch", "volume", "reverb", "pause");
    static final Pattern PAUSE = Pattern.compile("\\[\\s*pause\\s+([0-9]*\\.?[0-9]+)\\s*s?\\s*]", Pattern.CASE_INSENSITIVE);
    private static final int SR = 24000;
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // ------------------------------------------------------------ checking what's sent
    /** A project's emotion table: {name: {speed, pitch, volume, reverb, pause}} (null = the default table). */
    static String emotionsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?> m)) return "emotions must be {name: {speed, pitch, volume, reverb, pause}}";
        if (m.size() > 30) return "at most 30 emotions";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String name = String.valueOf(e.getKey());
            if (!name.matches("[a-z][a-z0-9 _-]{0,29}")) return "emotion names are lower-case words (at most 30 characters): '" + name + "'";
            if (!(e.getValue() instanceof Map<?, ?> row)) return "emotion '" + name + "' must be {speed, pitch, volume, reverb, pause}";
            for (int i = 0; i < COLS.size(); i++) {
                Object x = U.map(row).get(COLS.get(i));
                if (x == null) continue;
                if (!(x instanceof Number n) || n.doubleValue() < LIMITS[i][0] || n.doubleValue() > LIMITS[i][1])
                    return "emotion '" + name + "': " + COLS.get(i) + " is " + LIMITS[i][0] + " to " + LIMITS[i][1];
            }
        }
        return null;
    }

    static Map<String, Object> cleanEmotions(Object v) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : U.map(v).entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>(), d = U.map(DEFAULT_EMOTIONS.getOrDefault(e.getKey(), DEFAULT_EMOTIONS.get("neutral")));
            for (String c : COLS) row.put(c, U.map(e.getValue()).get(c) instanceof Number n ? n.doubleValue() : d.get(c));
            out.put(e.getKey(), row);
        }
        return out;
    }

    /** The table that applies: the defaults, with the project's own rows over them. */
    static Map<String, Object> emotions(Map<String, Object> project) {
        Map<String, Object> out = new LinkedHashMap<>(DEFAULT_EMOTIONS);
        if (project != null) out.putAll(U.map(project.get("emotions")));
        return out;
    }

    /** A scene's (or a line's) voice fields: emotion, intensity (0–1), speed (0.5–2), pause_after (0–5 s). */
    static String fieldsError(Map<String, Object> m, String where) {
        if (m.get("emotion") != null && !(m.get("emotion") instanceof String s && s.length() <= 30)) return where + "emotion is a word (at most 30 characters)";
        if (m.get("intensity") != null && !(m.get("intensity") instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return where + "intensity is 0 to 1";
        if (m.get("speed") != null && !(m.get("speed") instanceof Number n && n.doubleValue() >= 0.5 && n.doubleValue() <= 2)) return where + "speed is 0.5 to 2";
        if (m.get("pause_after") != null && !(m.get("pause_after") instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 5)) return where + "pause_after is 0 to 5 seconds";
        return null;
    }

    static String sceneError(Map<String, Object> body) {
        String bad = fieldsError(body, "");
        if (bad != null || body.get("lines") == null) return bad;
        if (!(body.get("lines") instanceof List<?> ls) || ls.size() > 60) return "lines must be a list of at most 60 {text, emotion?, intensity?, speed?, pause_after?}";
        int n = 0;
        for (Object o : ls) {
            n++;
            if (!(o instanceof Map<?, ?> m) || !(U.map(m).get("text") instanceof String t) || t.isBlank() || t.length() > 600) return "line " + n + " needs text (at most 600 characters)";
            bad = fieldsError(U.map(m), "line " + n + ": ");
            if (bad != null) return bad;
        }
        return null;
    }

    // ------------------------------------------------------------ the lines to speak
    record Piece(String text, double speed, double pitch, double volume, double reverb, double pauseAfter) {}

    /** The narration as pieces to speak, each with its sound, and the pause after it. */
    static List<Piece> pieces(Map<String, Object> clip, Map<String, Object> project, boolean expressive) {
        List<Piece> out = new ArrayList<>();
        if (!expressive) {
            String t = PAUSE.matcher(U.str(clip, "narration")).replaceAll(" ").replaceAll("\\s+", " ").strip();
            if (!t.isEmpty()) out.add(new Piece(t, 1, 0, 0, 0, 0));
            return out;
        }
        Map<String, Object> table = emotions(project);
        List<Map<String, Object>> lines = new ArrayList<>();
        if (!U.list(clip.get("lines")).isEmpty()) for (Object o : U.list(clip.get("lines"))) lines.add(U.map(o));
        else for (String l : splitLines(U.str(clip, "narration"))) lines.add(U.obj("text", l));
        for (int i = 0; i < lines.size(); i++) {
            Map<String, Object> l = lines.get(i);
            String emo = U.str(l, "emotion").isBlank() ? U.str(clip, "emotion") : U.str(l, "emotion");
            Map<String, Object> e = U.map(table.getOrDefault(emo.toLowerCase(Locale.ROOT).strip(), table.get("neutral")));
            double k = l.get("intensity") instanceof Number n ? n.doubleValue() : clip.get("intensity") instanceof Number n2 ? n2.doubleValue() : 1;
            double baseSpeed = l.get("speed") instanceof Number n ? n.doubleValue() : clip.get("speed") instanceof Number n2 ? n2.doubleValue() : 1;
            double speed = baseSpeed * (1 + (U.num(e, "speed") - 1) * k);
            double after = l.get("pause_after") instanceof Number n ? n.doubleValue()
                    : i == lines.size() - 1 ? (clip.get("pause_after") instanceof Number n2 ? n2.doubleValue() : 0) : U.num(e, "pause");
            // [pause 0.6] inside a line: it's spoken in parts, with that pause between them
            Matcher m = PAUSE.matcher(U.str(l, "text"));
            int at = 0;
            List<String[]> parts = new ArrayList<>();
            while (m.find()) { parts.add(new String[]{U.str(l, "text").substring(at, m.start()), m.group(1)}); at = m.end(); }
            parts.add(new String[]{U.str(l, "text").substring(at), null});
            for (int j = 0; j < parts.size(); j++) {
                String t = parts.get(j)[0].replaceAll("\\s+", " ").strip();
                double p = parts.get(j)[1] != null ? Math.min(5, Double.parseDouble(parts.get(j)[1])) : j == parts.size() - 1 ? after : 0;
                if (t.isEmpty()) { if (!out.isEmpty() && p > 0) { Piece q = out.remove(out.size() - 1); out.add(new Piece(q.text(), q.speed(), q.pitch(), q.volume(), q.reverb(), q.pauseAfter() + p)); } continue; }
                out.add(new Piece(t, Math.max(0.5, Math.min(2, speed)), U.num(e, "pitch") * k, U.num(e, "volume") * k, Math.min(1, U.num(e, "reverb") * k), p));
            }
        }
        return out;
    }

    /** Narration as lines: its own line breaks, then each sentence (. ! ? । ॥) on its own. */
    static List<String> splitLines(String text) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\\n+")) {
            List<String> marks = new ArrayList<>();   // [pause 0.6] markers kept whole (their dot isn't a sentence end)
            Matcher pm = PAUSE.matcher(para);
            StringBuilder sb = new StringBuilder();
            while (pm.find()) { marks.add(pm.group()); pm.appendReplacement(sb, "\u0001" + (marks.size() - 1) + "\u0002"); }
            pm.appendTail(sb);
            Matcher m = Pattern.compile("[^.!?।॥]+(?:[.!?।॥]+|$)").matcher(sb.toString());
            while (m.find()) {
                String s = m.group().strip();
                Matcher back = Pattern.compile("\u0001(\\d+)\u0002").matcher(s);
                StringBuilder r = new StringBuilder();
                while (back.find()) back.appendReplacement(r, Matcher.quoteReplacement(marks.get(Integer.parseInt(back.group(1)))));
                back.appendTail(r);
                s = r.toString();
                if (!s.isEmpty() && !PAUSE.matcher(s).replaceAll("").isBlank()) out.add(s);
                else if (!s.isEmpty() && !out.isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + " " + s);
            }
        }
        return out;
    }

    static String cut(String s, int n) { return s.length() <= n ? s : U.head(s, n - 1).strip() + "…"; }

    // ------------------------------------------------------------ making it
    // ------------------------------------------------------------ a project's voices (2026-11-30)
    /** A project's named voices: [{id "pv-…", name, model?, voice?, style?, speed?, language?, default?}] (at most 12). */
    static String voicesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 12) return "voices must be a list of at most 12 {name, model, voice, style, speed, language}";
        int defaults = 0;
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("id", "name", "model", "voice", "style", "speed", "language", "default", "note").contains(k)) return "a voice has id, name, model, voice, style, speed, language, default and note";
            if (U.str(x, "name").isBlank() || U.str(x, "name").length() > 40) return "each voice needs a name of at most 40 characters";
            if (U.truthy(x, "model")) { Map<String, Object> e = LocalModels.entry(U.str(x, "model")); if (e == null || !U.str(e, "role").equals("voice")) return "“" + U.str(x, "name") + "”: its model must be a voice model in Connections"; }
            if (U.str(x, "voice").length() > 60 || U.str(x, "note").length() > 200) return "a voice's voice is at most 60 characters, its note 200";
            if (!U.str(x, "style").isEmpty() && !STYLES.contains(U.str(x, "style"))) return "a voice's style is plain or expressive";
            if (x.get("speed") != null && (!(x.get("speed") instanceof Number n) || n.doubleValue() < 0.5 || n.doubleValue() > 2)) return "a voice's speed is 0.5 to 2";
            if (U.truthy(x, "default")) defaults++;
        }
        return defaults > 1 ? "only one voice can be the default" : null;
    }
    static List<Object> cleanVoices(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.clean(U.map(o));
            x.put("id", U.truthy(x, "id") ? U.str(x, "id") : U.newId("pv"));
            x.put("name", U.str(x, "name").strip());
            if (!U.truthy(x, "default")) x.remove("default");
            out.add(x);
        }
        return out;
    }
    /** The voice a scene speaks with: its own pick (a project voice), "same" (the scene before's, followed back), else
     *  the project's default voice (or its first); null when the project has none (the project's settings are used). */
    static Map<String, Object> voiceOf(Map<String, Object> reel, Map<String, Object> clip) {
        List<Map<String, Object>> vs = U.maps(Model.project(reel).get("voices"));
        if (vs.isEmpty()) return null;
        List<Map<String, Object>> cs = U.maps(reel.get("clips"));
        int at = cs.indexOf(clip);
        String pick = U.str(clip, "voice_pick");
        while (pick.equals("same") && at > 0) { at--; pick = U.str(cs.get(at), "voice_pick"); }
        for (Map<String, Object> v : vs) if (U.str(v, "id").equals(pick)) return v;
        for (Map<String, Object> v : vs) if (U.truthy(v, "default")) return v;
        return vs.get(0);
    }

    static Map<String, Object> modelFor(Map<String, Object> reel, String asked) {
        Map<String, Object> eff = Scenes.effective(Model.project(reel), reel);
        String id = !asked.isBlank() ? asked : U.str(eff, "voice_model");
        if (!id.isBlank()) { Map<String, Object> e = LocalModels.entry(id); return e != null && U.str(e, "role").equals("voice") ? e : null; }
        synchronized (Store.LOCK) { for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, "role").equals("voice")) return new LinkedHashMap<>(x); }
        return null;
    }

    /** The scene's own words with the times they're spoken. Whisper is used only for timing: what it writes can be wrong
     *  (Hinglish comes back in Urdu script or misspelt), so the words are always the script's. Within each piece (where it
     *  sits in the joined voice is known): when whisper heard as many words as the piece has, each takes its time; else the
     *  piece's words are spread over what whisper heard there (first start to last end), by length; with nothing heard,
     *  over the whole piece. */
    static List<Object> align(List<Piece> pcs, List<double[]> spans, List<Object> heard) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < pcs.size() && i < spans.size(); i++) {
            String text = PAUSE.matcher(pcs.get(i).text()).replaceAll(" ").strip();
            if (text.isEmpty()) continue;
            String[] ws = text.split("\\s+");
            double s0 = spans.get(i)[0], s1 = spans.get(i)[1];
            List<Map<String, Object>> here = new ArrayList<>();
            for (Object o : heard) {
                Map<String, Object> w = U.map(o);
                double mid = (U.num(w, "start") + U.num(w, "end")) / 2;
                if (mid >= s0 && mid < s1) here.add(w);
            }
            if (here.size() == ws.length) {
                for (int k = 0; k < ws.length; k++) out.add(U.obj("word", ws[k], "start", r3(U.num(here.get(k), "start")), "end", r3(U.num(here.get(k), "end"))));
                continue;
            }
            double a = here.isEmpty() ? s0 : Math.max(s0, U.num(here.get(0), "start")), b = here.isEmpty() ? s1 : Math.min(s1, U.num(here.get(here.size() - 1), "end"));
            if (b - a < 0.05 * ws.length) { a = s0; b = s1; }
            double total = 0;
            for (String w : ws) total += weight(w);
            double t = a;
            for (String w : ws) {
                double d = (b - a) * weight(w) / total;
                out.add(U.obj("word", w, "start", r3(t), "end", r3(t + d)));
                t += d;
            }
        }
        return out;
    }
    private static double weight(String w) { return 1 + w.replaceAll("[\\p{P}\\p{S}]", "").codePointCount(0, w.replaceAll("[\\p{P}\\p{S}]", "").length()); }
    private static double r3(double x) { return Math.round(x * 1000) / 1000.0; }

    static Map<String, Object> timingModel() {
        synchronized (Store.LOCK) { for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, "role").equals("timing")) return new LinkedHashMap<>(x); }
        return null;
    }

    private static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + (long) U.num(e, "port") + path)).timeout(Duration.ofSeconds(300)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        return CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static void ffmpeg(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException("ffmpeg: " + log.strip());
    }

    /** One spoken piece, made the same shape as the rest (mono, 24 kHz), with its pitch, volume and reverb. */
    static void shape(Path in, Path out, Piece pc) throws IOException, InterruptedException {
        List<String> af = new ArrayList<>(List.of("aresample=" + SR));
        if (Math.abs(pc.pitch()) > 0.01) { double f = Math.pow(2, pc.pitch() / 12); af.add("asetrate=" + Math.round(SR * f)); af.add("aresample=" + SR); af.add(String.format(Locale.ROOT, "atempo=%.4f", 1 / f)); }
        if (Math.abs(pc.volume()) > 0.01) af.add(String.format(Locale.ROOT, "volume=%.2fdB", pc.volume()));
        if (pc.reverb() > 0.01) af.add(String.format(Locale.ROOT, "aecho=0.8:0.88:60|110:%.2f|%.2f", 0.35 * pc.reverb(), 0.22 * pc.reverb()));
        ffmpeg(List.of("-i", in.toString(), "-af", String.join(",", af), "-ac", "1", "-ar", String.valueOf(SR), "-c:a", "pcm_s16le", out.toString()));
    }

    static Api.Resp make(String rid, String cid, Map<String, Object> body) {
        body = new LinkedHashMap<>(body == null ? Map.of() : body);   // the scene's project voice is added to it below
        Map<String, Object> reel, clip, project;
        boolean expressive;
        String lang, voice, title, saidThen;
        int index;
        List<Piece> pcs;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Model.findClip(reel, cid);
            if (clip == null) return Api.Resp.err(404, "Clip not found");
            project = Model.project(reel);
            Map<String, Object> eff = Scenes.effective(project, reel);
            Map<String, Object> pv = voiceOf(reel, clip);   // the scene's voice (a project voice), if the project has named voices
            if (pv != null) {
                if (!U.truthy(body, "model") && U.truthy(pv, "model")) body.put("model", U.str(pv, "model"));
                if (!U.truthy(body, "voice") && U.truthy(pv, "voice")) body.put("voice", U.str(pv, "voice"));
                if (!U.truthy(body, "style") && U.truthy(pv, "style")) body.put("style", U.str(pv, "style"));
                if (!U.truthy(body, "language") && U.truthy(pv, "language")) body.put("language", U.str(pv, "language"));
                if (pv.get("speed") instanceof Number n && !body.containsKey("speed_x")) body.put("speed_x", n.doubleValue());
                body.put("_voice_name", U.str(pv, "name"));
            }
            String style = STYLES.contains(U.str(body, "style")) ? U.str(body, "style") : U.str(eff, "voice_style");
            expressive = style.equals("expressive");
            lang = U.truthy(body, "language") ? U.str(body, "language") : U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            voice = U.truthy(body, "voice") ? U.str(body, "voice") : U.str(eff, "voice");
            title = U.str(reel, "title");
            List<Map<String, Object>> cs = U.maps(reel.get("clips"));
            int at = 0;
            for (int i = 0; i < cs.size(); i++) if (cs.get(i) == clip) at = i + 1;
            index = at;
            // (code review 2026-12-02 #3) the words as they are now, read under the lock: the voice is made of these,
            // so it is stamped with these, even if the scene's words change while it is being made
            pcs = pieces(clip, project, expressive);
            saidThen = said(clip);
        }
        if (pcs.isEmpty()) return Api.Resp.err(400, "This scene has no narration to speak.");
        Map<String, Object> e = modelFor(reel, U.str(body, "model"));
        if (e == null) return Api.Resp.err(400, "No voice model to speak it: add one in Connections → Audio → Locally hosted (goonj, Kokoro…), or choose another.");
        if (voice.isBlank() && !U.list(e.get("voices")).isEmpty()) voice = String.valueOf(U.list(e.get("voices")).get(0));
        String bad = LocalModels.ensure(U.str(e, "id"));
        if (bad != null) return Api.Resp.err(502, bad);
        Path work = null;
        try {
            work = Files.createTempDirectory("pixel-voice-");
            StringBuilder list = new StringBuilder();
            int n = 0;
            List<double[]> spans = new ArrayList<>();   // where each piece is spoken in the joined voice (s)
            double at = 0;
            for (Piece pc : pcs) {
                double sx = body.get("speed_x") instanceof Number nx ? nx.doubleValue() : 1;   // the project voice's own speed
                byte[] req = Json.write(U.obj("text", pc.text(), "language", lang, "voice", voice, "speed", Math.round(pc.speed() * sx * 1000) / 1000.0)).getBytes(StandardCharsets.UTF_8);
                HttpResponse<byte[]> r = post(e, "/speak", req, "application/json", Map.of());
                LocalModels.used(U.str(e, "id"));
                if (r.statusCode() != 200) return Api.Resp.err(502, U.str(e, "name") + " couldn't speak “" + cut(pc.text(), 60) + "”: it answered " + r.statusCode() + ".");
                Path raw = work.resolve("raw-" + n + ".audio"), shaped = work.resolve("p-" + n + ".wav");
                Files.write(raw, r.body());
                shape(raw, shaped, pc);
                list.append("file '").append(shaped).append("'\n");
                double len = Media.duration(shaped);
                spans.add(new double[]{at, at + len});
                at += len + Math.max(0, pc.pauseAfter());
                if (pc.pauseAfter() > 0.001) {
                    Path sil = work.resolve("s-" + n + ".wav");
                    ffmpeg(List.of("-f", "lavfi", "-i", "anullsrc=r=" + SR + ":cl=mono", "-t", String.format(Locale.ROOT, "%.3f", pc.pauseAfter()), "-c:a", "pcm_s16le", sil.toString()));
                    list.append("file '").append(sil).append("'\n");
                }
                n++;
            }
            Path joined = work.resolve("voice.wav"), listFile = work.resolve("list.txt");
            Files.writeString(listFile, list.toString());
            ffmpeg(List.of("-f", "concat", "-safe", "0", "-i", listFile.toString(), "-c:a", "pcm_s16le", joined.toString()));
            double dur = Media.duration(joined);
            if (dur <= 0) return Api.Resp.err(502, "The joined voice couldn't be read.");
            // word timings from Connections' word-timing model, when there is one (the scene's mouth and captions follow them)
            List<Object> words = null;
            Map<String, Object> tm = timingModel();
            if (tm != null && LocalModels.ensure(U.str(tm, "id")) == null) {
                HttpResponse<byte[]> r = post(tm, "/timings", Files.readAllBytes(joined), "audio/wav", Map.of("X-Language", lang));
                LocalModels.used(U.str(tm, "id"));
                if (r.statusCode() == 200) words = align(pcs, spans, U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
            }
            synchronized (Store.LOCK) {
                clip = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                if (clip == null) return Api.Resp.err(409, "The scene was deleted while its voice was being made, so nothing was saved.");
                reel = Store.REELS.get(rid);
                Map<String, Object> old = U.map(clip.get("voice"));
                Map<String, Object> was = Store.AUDIO.get(U.str(old, "audio"));
                if (was != null) {   // made again: the old one goes to Recently deleted
                    Store.AUDIO.remove(U.str(was, "id"));
                    Bin.put("audio", U.str(was, "name"), java.util.Arrays.asList(Bin.ud(U.str(was, "file")), Library.audioDir().resolve(U.str(was, "id") + ".json")), U.obj("id", U.str(was, "id")));
                    Store.touch(Library.audioDir().resolve(U.str(was, "id") + ".json"));
                }
                String name = cut(title, 50) + " · scene " + index + " voice";
                Path dst = Library.freeFile(Library.audioDir().resolve("files"), name, ".wav");
                Files.move(joined, dst);
                Map<String, Object> a = U.obj("id", U.newId("aud"), "name", name, "kind", "voice", "file", Store.udRel(dst), "duration", dur,
                        "created", U.stamp(), "note", (expressive ? "Expressive voice" : "Voice") + " made by " + U.str(e, "name") + (voice.isBlank() ? "" : " (" + voice + ")"),
                        "reel", rid, "clip", cid, "scene", (long) index);
                Store.AUDIO.put(U.str(a, "id"), a);
                Store.writeJson(Library.audioDir().resolve(U.str(a, "id") + ".json"), a);
                Map<String, Object> v = U.obj("audio", U.str(a, "id"), "file", Store.udRel(dst), "duration", dur, "style", expressive ? "expressive" : "plain",
                        "model", U.str(e, "id"), "voice", voice, "language", lang, "lines", (long) pcs.size(), "made", U.stamp(), "voice_name", U.str(body, "_voice_name"));
                if (words != null && !words.isEmpty()) v.put("words", words);
                v.put("said", saidThen);   // what it said, so Compile can tell when the scene's words changed since
                clip.put("voice", v);
                // (2026-12-01) made again: its Needs remake is done, unless the words changed while it was being made
                if (saidThen.equals(said(clip))) clip.remove("voice_remake"); else clip.put("voice_remake", true);
                // the scene lasts as long as its voice (plus a short breath), unless the owner set its length by hand
                if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                    clip.put("length", Math.round((dur + 0.8) * 10) / 10.0);
                    clip.put("length_auto", true);
                }
                // (2026-12-02) the built video has the old voice mixed in: it's out of date until Compile builds it again
                // (Ayan heard Meera in a built video after making a scene's voice again with another voice)
                if (U.truthy(reel, "final")) reel.put("final_stale", true);
                Store.saveClip(reel, clip);   // (2026-12-01) the scene's own file too: saved only in the video's, its new voice was lost at a restart
                Store.saveReel(reel);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
        } catch (IOException ex) {
            return Api.Resp.err(502, "Making the voice didn't work: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        } finally {
            if (work != null) try (var s = Files.walk(work)) { s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) { /* temp */ } }); }
            catch (IOException ignored) { /* temp folder */ }
        }
    }

    /** A short signature of a scene's words (narration, lines, emotion and pace): kept with its voice as "said", and
     *  compared by Compile; when they differ the voice is out of date and is made again. */
    static String said(Map<String, Object> clip) {
        Map<String, Object> w = new java.util.LinkedHashMap<>();
        for (String k : List.of("narration", "lines", "emotion", "intensity", "speed", "pause_after", "voice_pick")) w.put(k, clip.get(k));
        return Integer.toHexString(Json.write(w).hashCode());
    }

}
