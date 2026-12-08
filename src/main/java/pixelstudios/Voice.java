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
            String badFx = VoiceEffects.error(x.get("effects"));   // (2026-12-02) the voice studio's settings, put on each voice it makes
            if (badFx != null) return "“" + U.str(x, "name") + "”: " + badFx;
            for (String k : x.keySet()) if (!List.of("id", "name", "model", "voice", "style", "speed", "language", "default", "note", "effects").contains(k)) return "a voice has id, name, model, voice, style, speed, language, default and note";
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
    /** (2026-12-02) The voices a video's scenes can speak with: the video's own (Setup → Voice), then its project's. */
    static List<Map<String, Object>> voicesFor(Map<String, Object> reel) {
        List<Map<String, Object>> vs = new ArrayList<>(U.maps(reel.get("voices")));
        vs.addAll(U.maps(Model.project(reel).get("voices")));
        return vs;
    }

    /** The voice a scene speaks with: its own pick (the video's or project's voice), "same" (the scene before's, followed
     *  back), else the video's default voice, the project's, or the first; null when neither has any (the settings are used). */
    static Map<String, Object> voiceOf(Map<String, Object> reel, Map<String, Object> clip) {
        List<Map<String, Object>> vs = voicesFor(reel);
        if (vs.isEmpty()) return null;
        List<Map<String, Object>> cs = U.maps(reel.get("clips"));
        int at = cs.indexOf(clip);
        String pick = U.str(clip, "voice_pick");
        while (pick.equals("same") && at > 0) { at--; pick = U.str(cs.get(at), "voice_pick"); }
        for (Map<String, Object> v : vs) if (U.str(v, "id").equals(pick)) return v;
        for (Map<String, Object> v : vs) if (U.truthy(v, "default")) return v;
        return vs.get(0);
    }

    /** The scenes right after this one that speak with "the same voice as the scene before" (in a row), each with the
     *  voice it resolves to now. Under the lock. */
    static Map<String, String> followers(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, String> out = new LinkedHashMap<>();
        List<Map<String, Object>> cs = U.maps(reel.get("clips"));
        for (int i = cs.indexOf(clip) + 1; i > 0 && i < cs.size() && U.str(cs.get(i), "voice_pick").equals("same"); i++)
            { Map<String, Object> v = voiceOf(reel, cs.get(i)); out.put(U.str(cs.get(i), "id"), v == null ? "" : U.str(v, "id")); }
        return out;
    }

    /** (code review 2026-12-08 #21) After a scene's voice pick changed: each following "same voice" scene whose voice is now
     *  another, with a voice made by a model (not uploaded or recorded), gets Needs remake, as the scene itself does. */
    static void remakeFollowers(Map<String, Object> reel, Map<String, Object> clip, Map<String, String> before) {
        for (Map.Entry<String, String> e : followers(reel, clip).entrySet()) {
            if (!before.containsKey(e.getKey()) || before.get(e.getKey()).equals(e.getValue())) continue;
            Map<String, Object> c = Model.findClip(reel, e.getKey());
            if (c != null && c.get("voice") instanceof Map<?, ?> vm && !List.of("upload", "recording").contains(String.valueOf(vm.get("source")))) {
                c.put("voice_remake", true);
                Store.saveClip(reel, c);
            }
        }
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
                for (int k = 0; k < ws.length; k++) out.add(U.obj("word", ws[k], "start", U.round3(U.num(here.get(k), "start")), "end", U.round3(U.num(here.get(k), "end"))));
                continue;
            }
            double a = here.isEmpty() ? s0 : Math.max(s0, U.num(here.get(0), "start")), b = here.isEmpty() ? s1 : Math.min(s1, U.num(here.get(here.size() - 1), "end"));
            if (b - a < 0.05 * ws.length) { a = s0; b = s1; }
            double total = 0;
            for (String w : ws) total += weight(w);
            double t = a;
            for (String w : ws) {
                double d = (b - a) * weight(w) / total;
                out.add(U.obj("word", w, "start", U.round3(t), "end", U.round3(t + d)));
                t += d;
            }
        }
        return out;
    }
    private static double weight(String w) { return 1 + w.replaceAll("[\\p{P}\\p{S}]", "").codePointCount(0, w.replaceAll("[\\p{P}\\p{S}]", "").length()); }

    /** The word-timing model for a project's voices: its pick (timing_model: a model's id, "none" for none), else the first. */
    static Map<String, Object> timingModel(String pick) {
        if ("none".equals(pick)) return null;
        synchronized (Store.LOCK) {
            Map<String, Object> own = pick == null || pick.isEmpty() ? null : LocalModels.ALL.get(pick);
            if (own != null && U.str(own, "role").equals("timing")) return new LinkedHashMap<>(own);
            for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, "role").equals("timing")) return new LinkedHashMap<>(x);
        }
        return null;
    }

    static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers) throws IOException, InterruptedException {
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
        String lang, voice, title, saidThen, timingPick;
        Map<String, Object> effects = null;   // (2026-12-02) its voice card's studio effects
        int index;
        List<Piece> pcs;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Model.findClip(reel, cid);
            if (clip == null) return Api.Resp.err(404, "Clip not found");
            project = Model.project(reel);
            timingPick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");   // the project's word-timing model (2026-12-02)
            Map<String, Object> eff = Scenes.effective(project, reel);
            Map<String, Object> pv = voiceOf(reel, clip);   // the scene's voice (a project voice), if the project has named voices
            if (pv != null) {
                if (!U.truthy(body, "model") && U.truthy(pv, "model")) body.put("model", U.str(pv, "model"));
                if (!U.truthy(body, "voice") && U.truthy(pv, "voice")) body.put("voice", U.str(pv, "voice"));
                if (!U.truthy(body, "style") && U.truthy(pv, "style")) body.put("style", U.str(pv, "style"));
                if (!U.truthy(body, "language") && U.truthy(pv, "language")) body.put("language", U.str(pv, "language"));
                if (pv.get("speed") instanceof Number n && !body.containsKey("speed_x")) body.put("speed_x", n.doubleValue());
                body.put("_voice_name", U.str(pv, "name"));
                if (pv.get("effects") instanceof Map<?, ?> fx && VoiceEffects.any(U.map(fx))) effects = new LinkedHashMap<>(U.map(fx));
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
                byte[] req = Json.write(U.obj("text", pc.text(), "language", lang, "voice", voice, "speed", U.round3(pc.speed() * sx))).getBytes(StandardCharsets.UTF_8);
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
            AddOns.VoiceEffects studio = AddOns.as("voice-studio", AddOns.VoiceEffects.class);
            boolean fxSkipped = effects != null && studio == null;   // (2026-12-03) the voice studio isn't installed: kept on the card, not applied
            if (effects != null && studio != null) {   // its voice card's effects (cleaned, pitched, tuned…), before its words are timed
                Path fxd = studio.apply(joined, effects);
                Files.move(fxd, joined, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                dur = Media.duration(joined);
            }
            // word timings from Connections' word-timing model, when there is one (the scene's mouth and captions follow them)
            List<Object> words = null;
            Map<String, Object> tm = timingModel(timingPick);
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
                        "reel", rid, "clip", cid, "scene", (long) index, "tags", new ArrayList<Object>(List.of("generated voice")));
                Store.AUDIO.put(U.str(a, "id"), a);
                Library.saveAudio(a);
                Map<String, Object> v = U.obj("audio", U.str(a, "id"), "file", Store.udRel(dst), "duration", dur, "style", expressive ? "expressive" : "plain",
                        "model", U.str(e, "id"), "voice", voice, "language", lang, "lines", (long) pcs.size(), "made", U.stamp(), "voice_name", U.str(body, "_voice_name"));
                if (words != null && !words.isEmpty()) v.put("words", words);
                v.put("said", saidThen);   // what it said, so Compile can tell when the scene's words changed since
                if (effects != null && !fxSkipped) v.put("effects", effects);   // the card's studio effects it was made with
                if (fxSkipped) v.put("effects_skipped", true);   // its card has effects, not put on: the voice studio isn't installed
                clip.put("voice", v);
                // (2026-12-01) made again: its Needs remake is done, unless the words changed while it was being made
                if (saidThen.equals(said(clip))) clip.remove("voice_remake"); else clip.put("voice_remake", true);
                // the scene lasts as long as its voice (plus a short breath), unless the owner set its length by hand
                if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                    // (code review 2026-12-08 #3) its voice pieces after it count too (the same as dur + 0.8 when it has none)
                    clip.put("length", Math.round((U.maps(clip.get("voice_more")).isEmpty() ? dur + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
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
    /** (2026-12-02) A scene's voice that wasn't made by a model: a file from the Mac (source "upload") or the voice studio
     *  ("recording"). Its words are timed by the project's word-timing model when there is one (the scene's words, spread
     *  over what it heard); it's kept in Catalog → Audios as a voiceover with its tags, and it replaces the scene's voice
     *  (the old one goes to Recently deleted), as a made voice does. wav is moved. */
    static Api.Resp attachOwn(String rid, String cid, Path wav, String source, String name, List<Object> tags) throws IOException, InterruptedException {
        double dur = Media.duration(wav);
        if (dur <= 0) return Api.Resp.err(400, "That couldn't be read as audio.");
        String text, lang, pick, saidHash;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Api.Resp.err(404, "That scene isn't there any more.");
            text = spokenText(clip);   // the words it says (said() is only their fingerprint, to tell when they change)
            saidHash = said(clip);
            Map<String, Object> eff = Scenes.effective(Model.project(reel), reel);
            lang = U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");
        }
        List<Object> words = null, heard = null;
        List<double[]> sp = speech(wav, dur);   // where it speaks, from the sound itself
        Map<String, Object> tm = timingModel(pick);
        if (tm != null && LocalModels.ensure(U.str(tm, "id")) == null) {
            HttpResponse<byte[]> r = post(tm, "/timings", Files.readAllBytes(wav), "audio/wav", Map.of("X-Language", lang));
            LocalModels.used(U.str(tm, "id"));
            if (r.statusCode() == 200) heard = cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
        }
        if (!text.isBlank()) words = alignOwn(text, heard == null ? List.of() : heard, dur, sp);
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Api.Resp.err(409, "The scene was deleted meanwhile, so nothing was saved.");
            Map<String, Object> was = Store.AUDIO.get(U.str(U.map(clip.get("voice")), "audio"));
            if (was != null) {   // the voice it had goes to Recently deleted
                Store.AUDIO.remove(U.str(was, "id"));
                Bin.put("audio", U.str(was, "name"), java.util.Arrays.asList(Bin.ud(U.str(was, "file")), Library.audioDir().resolve(U.str(was, "id") + ".json")), U.obj("id", U.str(was, "id")));
                Store.touch(Library.audioDir().resolve(U.str(was, "id") + ".json"));
            }
            Map<String, Object> a = Library.keepAudio(wav, name, "voice", tags, (source.equals("upload") ? "Uploaded" : "Recorded in the voice studio") + " for “" + U.str(reel, "title") + "”");
            a.put("reel", rid); a.put("clip", cid);
            Library.saveAudio(a);
            Map<String, Object> v = U.obj("audio", U.str(a, "id"), "file", U.str(a, "file"), "duration", U.num(a, "duration"), "style", "plain", "source", source,
                    "model", "", "voice", source.equals("upload") ? "uploaded" : "your recording", "language", lang, "lines", 1L, "made", U.stamp(), "voice_name", name);
            if (words != null && !words.isEmpty()) v.put("words", words);
            v.put("said", saidHash);
            v.put("speech", speechOut(sp));
            if (heard != null) {   // (2026-12-02) what the word-timing model heard: kept, so the narration can be made to match it
                v.put("heard_words", heard);
                v.put("heard", heardText(heard));
                if (heardCovers(heard, sp) && saysOther(text, heard)) v.put("mismatch", true);   // only when it heard most of the voice
                if (!heardCovers(heard, sp)) v.put("heard_partial", true);
            }
            clip.put("voice", v);
            clip.remove("voice_remake");
            if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                double own = U.num(a, "duration");   // (code review 2026-12-08 #3) with its voice pieces (dur + 0.8 when it has none)
                clip.put("length", Math.round((U.maps(clip.get("voice_more")).isEmpty() ? own + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
                clip.put("length_auto", true);
            }
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            Store.saveClip(reel, clip);
            Store.saveReel(reel);
            return Api.Resp.ok(U.obj("clip", Model.clipOut(reel, clip), "audio", Library.audioOut(a)));
        }
    }

    /** (2026-12-02) A recorded or uploaded voice's words, timed by its own rhythm: when the model heard as many words as
     *  the narration has, each takes its time; else each narration word takes the stretch of speech at the same share
     *  of the text (by length), so pauses stay pauses and the subtitles keep up with the voice instead of being spread
     *  evenly. With nothing heard: spread over the whole voice. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur) { return alignOwn(text, heard, dur, null); }
    /** (2026-12-02) speech: where the voice speaks ({start, end} stretches, from its silences). When the model heard most
     *  of that speech, its timings are used as above; when it heard little of it (Ayan's clip: whisper stopped after 2 s
     *  of an 8.7 s recording, so every word was squeezed into those 2 s), the words are laid over the speech itself,
     *  by length, so each stretch of talking gets its share and silences stay silent. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur, List<double[]> speech) {
        String[] ws = PAUSE.matcher(text).replaceAll(" ").strip().split("\\s+");
        if (ws.length == 0 || ws[0].isEmpty()) return new ArrayList<>();
        List<Map<String, Object>> hs = U.maps(heard);
        if (speech != null && !speech.isEmpty() && !heardCovers(heard, speech)) return overSpeech(ws, speech);
        if (hs.isEmpty()) return align(List.of(new Piece(text, 1, 0, 100, 0, 0)), List.<double[]>of(new double[] {0, dur}), List.of());
        List<Object> out = new ArrayList<>();
        if (hs.size() == ws.length) {
            for (int k = 0; k < ws.length; k++) out.add(U.obj("word", ws[k], "start", U.round3(U.num(hs.get(k), "start")), "end", U.round3(U.num(hs.get(k), "end"))));
            return out;
        }
        int m = hs.size();
        double[] fs = new double[m], fe = new double[m];
        double tot = 0;
        for (Map<String, Object> h : hs) tot += weight(U.str(h, "word"));
        double acc = 0;
        for (int j = 0; j < m; j++) { fs[j] = acc / tot; acc += weight(U.str(hs.get(j), "word")); fe[j] = acc / tot; }
        double wt = 0;
        for (String w : ws) wt += weight(w);
        double cum = 0;
        for (String w : ws) {
            double p = cum / wt, q = (cum + weight(w)) / wt;
            cum += weight(w);
            double a = timeAt(hs, fs, fe, p, true), b = timeAt(hs, fs, fe, q, false);
            if (b < a + 0.05) b = a + 0.05;
            out.add(U.obj("word", w, "start", U.round3(a), "end", U.round3(b)));
        }
        return out;
    }
    /** Did the model hear most of the speech (its words spanning at least three quarters of the talking)? */
    static boolean heardCovers(List<Object> heard, List<double[]> speech) {
        List<Map<String, Object>> hs = U.maps(heard);
        if (speech == null || speech.isEmpty()) return !hs.isEmpty();
        if (hs.isEmpty()) return false;
        double a = U.num(hs.get(0), "start") - 0.4, b = U.num(hs.get(hs.size() - 1), "end") + 0.4, total = 0, in = 0;   // word edges sit a little inside the talking
        for (double[] sp : speech) { total += sp[1] - sp[0]; in += Math.max(0, Math.min(b, sp[1]) - Math.max(a, sp[0])); }
        return total <= 0 || in >= 0.75 * total;
    }
    /** The words laid over the stretches of speech, by length (a long word takes longer), as if the talking were joined up. */
    static List<Object> overSpeech(String[] ws, List<double[]> speech) {
        double total = 0, wt = 0;
        for (double[] sp : speech) total += sp[1] - sp[0];
        for (String w : ws) wt += weight(w);
        List<Object> out = new ArrayList<>();
        double cum = 0;
        for (String w : ws) {
            double a = speechAt(speech, cum / wt * total, true);
            cum += weight(w);
            double b = speechAt(speech, cum / wt * total, false);
            out.add(U.obj("word", w, "start", U.round3(a), "end", U.round3(Math.max(b, a + 0.05))));
        }
        return out;
    }
    /** The real time at some seconds into the joined-up talking (a start at a stretch's beginning, an end at one's end). */
    private static double speechAt(List<double[]> speech, double t, boolean start) {
        double acc = 0;
        for (int i = 0; i < speech.size(); i++) {
            double[] sp = speech.get(i);
            double len = sp[1] - sp[0];
            if (start ? t < acc + len : t <= acc + len) return sp[0] + (t - acc);
            acc += len;
        }
        return speech.get(speech.size() - 1)[1];
    }
    /** Where a voice speaks: its stretches between silences (quieter than -35 dB for at least 0.25 s), from ffmpeg. */
    static List<double[]> speech(Path wav, double dur) {
        List<double[]> out = new ArrayList<>();
        try {
            Process p = new ProcessBuilder("ffmpeg", "-hide_banner", "-nostats", "-nostdin", "-i", wav.toString(), "-af", "silencedetect=noise=-35dB:d=0.25", "-f", "null", "-").redirectErrorStream(true).start();
            String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            double at = 0;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("silence_(start|end): ([0-9.]+)").matcher(log);
            while (m.find()) {
                double t = Double.parseDouble(m.group(2));
                if (m.group(1).equals("start")) { if (t - at > 0.08) out.add(new double[] {U.round3(at), U.round3(t)}); }
                else at = t;
            }
            if (at < dur && dur - at > 0.08 && (out.isEmpty() || out.get(out.size() - 1)[1] <= at)) {   // talking until the end
                boolean silentToEnd = log.lastIndexOf("silence_start") > log.lastIndexOf("silence_end");
                if (!silentToEnd) out.add(new double[] {U.round3(at), U.round3(dur)});
            }
        } catch (IOException e) {
            return out;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out;
    }

    /** The time at a share of the heard text: inside the heard word holding it (a start falls at the next word after a gap, an end at the last). */
    private static double timeAt(List<Map<String, Object>> hs, double[] fs, double[] fe, double f, boolean start) {
        int m = hs.size();
        for (int j = 0; j < m; j++) {
            boolean in = start ? f < fe[j] || j == m - 1 : f <= fe[j] || j == m - 1;
            if (in && (start || f > fs[j] || j == 0)) {
                double s0 = U.num(hs.get(j), "start"), e0 = U.num(hs.get(j), "end"), span = fe[j] - fs[j];
                return s0 + (e0 - s0) * (span <= 0 ? 0 : Math.max(0, Math.min(1, (f - fs[j]) / span)));
            }
        }
        return U.num(hs.get(m - 1), "end");
    }
    static List<Object> speechOut(List<double[]> sp) { List<Object> o = new ArrayList<>(); for (double[] x : sp) o.add(List.of(x[0], x[1])); return o; }
    static List<double[]> speechIn(Object v) {
        List<double[]> o = new ArrayList<>();
        for (Object x : U.list(v)) { List<Object> l = U.list(x); if (l.size() == 2 && l.get(0) instanceof Number a && l.get(1) instanceof Number b) o.add(new double[] {a.doubleValue(), b.doubleValue()}); }
        return o.isEmpty() ? null : o;
    }

    /** The heard words as {word, start, end}, in order, without empty ones. */
    static List<Object> cleanHeard(List<Object> raw) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> h : U.maps(raw)) {
            String w = U.str(h, "word").strip();
            if (w.isEmpty() || !(h.get("start") instanceof Number) || !(h.get("end") instanceof Number)) continue;
            out.add(U.obj("word", w, "start", U.round3(U.num(h, "start")), "end", U.round3(U.num(h, "end"))));
        }
        return out;
    }
    static String heardText(List<Object> heard) {
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> h : U.maps(heard)) b.append(b.length() == 0 ? "" : " ").append(U.str(h, "word"));
        return b.toString();
    }
    /** Does the voice say something other than the narration? Nothing written while it says something; or, in the same
     *  alphabet, few of the narration's words heard; or a very different number of words. (A model hearing Hinglish
     *  in another script doesn't count as different by itself.) */
    static boolean saysOther(String text, List<Object> heard) {
        List<String> ws = tokens(text), hs = tokens(heardText(heard));
        if (hs.isEmpty()) return false;
        if (ws.isEmpty()) return true;
        double diff = Math.abs(hs.size() - ws.size()) / (double) ws.size();
        boolean sameAlphabet = script(String.join("", ws)) == script(String.join("", hs));
        long found = ws.stream().filter(new java.util.HashSet<>(hs)::contains).count();
        return diff > 0.4 || (sameAlphabet && found < ws.size() * 0.35);
    }
    private static List<String> tokens(String t) {
        List<String> out = new ArrayList<>();
        for (String w : PAUSE.matcher(t).replaceAll(" ").toLowerCase(java.util.Locale.ROOT).split("\\s+")) { String c = w.replaceAll("[\\p{P}\\p{S}]", ""); if (!c.isEmpty()) out.add(c); }
        return out;
    }
    private static Character.UnicodeScript script(String s) {
        for (int i = 0; i < s.length(); ) { int c = s.codePointAt(i); i += Character.charCount(c); if (Character.isLetter(c)) return Character.UnicodeScript.of(c); }
        return Character.UnicodeScript.COMMON;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/use-heard {text?}: the scene's narration made what its voice says (the
     *  heard words, or the owner's correction of them), and its words timed again from what was heard. */
    static Api.Resp useHeard(String rid, String cid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Api.Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> v = U.map(clip.get("voice"));
            if (!(v.get("heard_words") instanceof List)) return Api.Resp.err(400, "This voice has no heard words (it was made without word timing).");
            String text = (U.truthy(body, "text") ? U.str(body, "text") : U.str(v, "heard")).strip();
            if (text.isEmpty() || text.length() > 3000) return Api.Resp.err(400, "The narration is 1 to 3,000 characters.");
            clip.put("narration", text);
            clip.remove("lines");   // the lines were the old words
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.put("words", alignOwn(text, U.list(v.get("heard_words")), U.num(v, "duration"), speechIn(v.get("speech"))));
            nv.put("said", said(clip));
            nv.remove("mismatch");
            clip.put("voice", nv);
            clip.remove("voice_remake");
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            Store.saveClip(reel, clip);
            Store.saveReel(reel);
            return Api.Resp.ok(Model.clipOut(reel, clip));
        }
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/retime (2026-12-02): an uploaded or recorded voice's words timed again by
     *  the project's word-timing model (after its narration changed, or to repair the timings below). */
    static Api.Resp retime(String rid, String cid) throws IOException, InterruptedException {
        String text, lang, pick;
        Path file;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Api.Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> v = U.map(clip.get("voice"));
            if (!U.truthy(v, "file")) return Api.Resp.err(400, "This scene has no voice yet.");
            file = Config.UD.resolve(U.str(v, "file"));
            text = spokenText(clip);
            lang = U.str(v, "language").isBlank() ? "hinglish" : U.str(v, "language");
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");
        }
        Map<String, Object> tm = timingModel(pick);
        if (tm == null) return Api.Resp.err(400, "There's no word-timing model (add Whisper in Connections → Audio based → Captions, and pick it in the project's Default settings → Captions).");
        String bad = LocalModels.ensure(U.str(tm, "id"));
        if (bad != null) return Api.Resp.err(502, bad);
        HttpResponse<byte[]> r = post(tm, "/timings", Files.readAllBytes(file), "audio/wav", Map.of("X-Language", lang));
        LocalModels.used(U.str(tm, "id"));
        if (r.statusCode() != 200) return Api.Resp.err(502, "The word-timing model couldn't time it (" + r.statusCode() + ").");
        List<Object> heard = cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
        List<double[]> sp = speech(file, Media.duration(file));
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Api.Resp.err(409, "The scene was deleted meanwhile.");
            Map<String, Object> v = new java.util.LinkedHashMap<>(U.map(clip.get("voice")));
            v.put("words", text.isBlank() ? List.of() : alignOwn(text, heard, U.num(v, "duration"), sp));
            v.put("heard_words", heard);
            v.put("heard", heardText(heard));
            v.put("speech", speechOut(sp));
            if (heardCovers(heard, sp) && saysOther(text, heard)) v.put("mismatch", true); else v.remove("mismatch");
            if (heardCovers(heard, sp)) v.remove("heard_partial"); else v.put("heard_partial", true);
            v.put("said", said(clip));
            v.remove("words_lost");
            clip.put("voice", v);
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            Store.saveClip(reel, clip);
            Store.saveReel(reel);
            return Api.Resp.ok(Model.clipOut(reel, clip));
        }
    }

    /** (2026-12-02) Voices uploaded or recorded before this day's fix had their words timed as a fingerprint of the
     *  narration (one word like "b3790309"), so their subtitles read wrong: those timings are dropped (the words are then
     *  spread over the voice) and marked, so the scene's Voice tab offers to time them again. Under the lock; true when
     *  the video changed. */
    static boolean dropFingerprintWords(Map<String, Object> reel) {
        boolean changed = false;
        for (Map<String, Object> clip : U.maps(reel.get("clips"))) {
            Map<String, Object> v = U.map(clip.get("voice"));
            List<Map<String, Object>> ws = U.maps(v.get("words"));
            if (!List.of("upload", "recording").contains(U.str(v, "source")) || ws.size() != 1 || !U.str(ws.get(0), "word").matches("-?[0-9a-f]{1,8}")
                    || !U.str(ws.get(0), "word").equals(U.str(v, "said"))) continue;
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.remove("words");
            nv.put("said", said(clip));
            nv.put("words_lost", true);
            clip.put("voice", nv);
            Store.saveClip(reel, clip);
            changed = true;
        }
        return changed;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/upload: a voice from the Mac (any audio file) for the scene. */
    static Api.Resp upload(String rid, String cid, Api.Req q) throws IOException, InterruptedException {
        Path name = Path.of(q.filename() == null ? "voice" : q.filename()).getFileName();
        if (q.upload() == null || !Library.AUDIO_EXT.contains(Main.ext(name))) return Api.Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        Files.createDirectories(VoiceEffects.dir());
        Path wav = VoiceEffects.dir().resolve("piece-" + U.hex(6) + ".wav");
        VoiceEffects.toWav(q.upload(), wav);
        String title;
        synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(rid); title = reel == null ? "" : U.str(reel, "title"); }
        String n = q.query().getOrDefault("name", "").strip();
        if (n.isEmpty()) n = cut(title, 50) + " · " + U.stem(name.toString());
        List<Object> tags = new ArrayList<>(List.of("uploaded voice"));
        try { return attachOwn(rid, cid, wav, "upload", U.head(n, 80), tags); }
        finally { Files.deleteIfExists(wav); }
    }

    /** What a scene says, as words: its narration, else its lines' words. */
    static String spokenText(Map<String, Object> clip) {
        String n = U.str(clip, "narration").strip();
        if (!n.isEmpty()) return n;
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> l : U.maps(clip.get("lines"))) { String t = U.str(l, "text").strip(); if (!t.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(t); }
        return b.toString();
    }

    static String said(Map<String, Object> clip) {
        Map<String, Object> w = new java.util.LinkedHashMap<>();
        for (String k : List.of("narration", "lines", "emotion", "intensity", "speed", "pause_after", "voice_pick")) w.put(k, clip.get(k));
        return Integer.toHexString(Json.write(w).hashCode());
    }

}
