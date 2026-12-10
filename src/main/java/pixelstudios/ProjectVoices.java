package pixelstudios;

import pixelstudios.util.U;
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

/** A project's voices. */
final class ProjectVoices {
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
            if (U.truthy(x, "model")) { Map<String, Object> e = ModelRunner.entry(U.str(x, "model")); if (e == null || !U.str(e, "role").equals("voice")) return "“" + U.str(x, "name") + "”: its model must be a voice model in Connections"; }
            if (U.str(x, "voice").length() > 60 || U.str(x, "note").length() > 200) return "a voice's voice is at most 60 characters, its note 200";
            if (!U.str(x, "style").isEmpty() && !Voice.STYLES.contains(U.str(x, "style"))) return "a voice's style is plain or expressive";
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
                StoreSaves.saveClip(reel, c);
            }
        }
    }

    static Map<String, Object> modelFor(Map<String, Object> reel, String asked) {
        Map<String, Object> eff = Scenes.effective(Model.project(reel), reel);
        String id = !asked.isBlank() ? asked : U.str(eff, "voice_model");
        if (!id.isBlank()) { Map<String, Object> e = ModelRunner.entry(id); return e != null && U.str(e, "role").equals("voice") ? e : null; }
        synchronized (Store.LOCK) { for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, "role").equals("voice")) return new LinkedHashMap<>(x); }
        return null;
    }
}
