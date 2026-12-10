package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.ai.LocalModels;
import pixelstudios.ai.ModelRunner;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.voices.Voice;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A project's voices. */
public final class ProjectVoices {
    // ------------------------------------------------------------ making it
    // ------------------------------------------------------------ a project's voices (2026-11-30)
    /** A project's named voices: [{id "pv-…", name, model?, voice?, style?, speed?, language?, default?}] (at most 12). */
    public static String voicesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 12) return "voices must be a list of at most 12 {name, model, voice, style, speed, language}";
        int defaults = 0;
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.map(o);
            String badFx = VoiceEffects.error(x.get(Keys.EFFECTS));   // (2026-12-02) the voice studio's settings, put on each voice it makes
            if (badFx != null) return "“" + U.str(x, Keys.NAME) + "”: " + badFx;
            for (String k : x.keySet()) if (!List.of("id", "name", "model", "voice", "style", "speed", "language", "default", "note", "effects").contains(k)) return "a voice has id, name, model, voice, style, speed, language, default and note";
            if (U.str(x, Keys.NAME).isBlank() || U.str(x, Keys.NAME).length() > 40) return "each voice needs a name of at most 40 characters";
            if (U.truthy(x, Keys.MODEL)) { Map<String, Object> e = ModelRunner.entry(U.str(x, Keys.MODEL)); if (e == null || !U.str(e, Keys.ROLE).equals("voice")) return "“" + U.str(x, Keys.NAME) + "”: its model must be a voice model in Connections"; }
            if (U.str(x, Keys.VOICE).length() > 60 || U.str(x, Keys.NOTE).length() > 200) return "a voice's voice is at most 60 characters, its note 200";
            if (!U.str(x, Keys.STYLE).isEmpty() && !Voice.STYLES.contains(U.str(x, Keys.STYLE))) return "a voice's style is plain or expressive";
            if (x.get(Keys.SPEED) != null && (!(x.get(Keys.SPEED) instanceof Number n) || n.doubleValue() < 0.5 || n.doubleValue() > 2)) return "a voice's speed is 0.5 to 2";
            if (U.truthy(x, Keys.DEFAULT)) defaults++;
        }
        return defaults > 1 ? "only one voice can be the default" : null;
    }
    public static List<Object> cleanVoices(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(v)) {
            Map<String, Object> x = U.clean(U.map(o));
            x.put(Keys.ID, U.truthy(x, Keys.ID) ? U.str(x, Keys.ID) : U.newId("pv"));
            x.put(Keys.NAME, U.str(x, Keys.NAME).strip());
            if (!U.truthy(x, Keys.DEFAULT)) x.remove(Keys.DEFAULT);
            out.add(x);
        }
        return out;
    }
    /** (2026-12-02) The voices a video's scenes can speak with: the video's own (Setup → Voice), then its project's. */
    public static List<Map<String, Object>> voicesFor(Map<String, Object> reel) {
        List<Map<String, Object>> vs = new ArrayList<>(U.maps(reel.get(Keys.VOICES)));
        vs.addAll(U.maps(Records.project(reel).get(Keys.VOICES)));
        return vs;
    }

    /** The voice a scene speaks with: its own pick (the video's or project's voice), "same" (the scene before's, followed
     *  back), else the video's default voice, the project's, or the first; null when neither has any (the settings are used). */
    public static Map<String, Object> voiceOf(Map<String, Object> reel, Map<String, Object> clip) {
        List<Map<String, Object>> vs = voicesFor(reel);
        if (vs.isEmpty()) return null;
        List<Map<String, Object>> cs = U.maps(reel.get(Keys.CLIPS));
        int at = cs.indexOf(clip);
        String pick = U.str(clip, Keys.VOICE_PICK);
        while (pick.equals("same") && at > 0) { at--; pick = U.str(cs.get(at), Keys.VOICE_PICK); }
        for (Map<String, Object> v : vs) if (U.str(v, Keys.ID).equals(pick)) return v;
        for (Map<String, Object> v : vs) if (U.truthy(v, Keys.DEFAULT)) return v;
        return vs.get(0);
    }

    /** The scenes right after this one that speak with "the same voice as the scene before" (in a row), each with the
     *  voice it resolves to now. Under the lock. */
    public static Map<String, String> followers(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, String> out = new LinkedHashMap<>();
        List<Map<String, Object>> cs = U.maps(reel.get(Keys.CLIPS));
        for (int i = cs.indexOf(clip) + 1; i > 0 && i < cs.size() && U.str(cs.get(i), Keys.VOICE_PICK).equals("same"); i++)
            { Map<String, Object> v = voiceOf(reel, cs.get(i)); out.put(U.str(cs.get(i), Keys.ID), v == null ? "" : U.str(v, Keys.ID)); }
        return out;
    }

    /** (code review 2026-12-08 #21) After a scene's voice pick changed: each following "same voice" scene whose voice is now
     *  another, with a voice made by a model (not uploaded or recorded), gets Needs remake, as the scene itself does. */
    public static void remakeFollowers(Map<String, Object> reel, Map<String, Object> clip, Map<String, String> before) {
        for (Map.Entry<String, String> e : followers(reel, clip).entrySet()) {
            if (!before.containsKey(e.getKey()) || before.get(e.getKey()).equals(e.getValue())) continue;
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            if (c != null && c.get(Keys.VOICE) instanceof Map<?, ?> vm && !List.of("upload", "recording").contains(String.valueOf(vm.get(Keys.SOURCE)))) {
                c.put(Keys.VOICE_REMAKE, true);
                StoreSaves.saveClip(reel, c);
            }
        }
    }

    public static Map<String, Object> modelFor(Map<String, Object> reel, String asked) {
        Map<String, Object> eff = Records.effective(Records.project(reel), reel);
        String id = !asked.isBlank() ? asked : U.str(eff, Keys.VOICE_MODEL);
        if (!id.isBlank()) { Map<String, Object> e = ModelRunner.entry(id); return e != null && U.str(e, Keys.ROLE).equals("voice") ? e : null; }
        synchronized (Store.LOCK) { for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, Keys.ROLE).equals("voice")) return new LinkedHashMap<>(x); }
        return null;
    }
}
