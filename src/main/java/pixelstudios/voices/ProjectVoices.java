package pixelstudios.voices;

import pixelstudios.catalog.VoiceSamples;
import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.voices.Voice;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A project's voices. */
public final class ProjectVoices {
    // ------------------------------------------------------------ making it
    // ------------------------------------------------------------ a project's voices (2026-11-30)
    /** A project's named voices: [{id "pv-…", name, model?, voice?, style?, speed?, language?, default?}] (at most 12). */
    static final List<String> KEYS = List.of("id", "name", "model", "voice", "style", "speed", "language", "default", "note", "effects",
            "description", "sample", "sample_ok", "seed");

    public static String voicesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || Util.list(v).size() > 12) return "voices must be a list of at most 12 {name, model, voice, style, speed, language}";
        int defaults = 0;
        for (Object o : Util.list(v)) {
            Map<String, Object> x = Util.map(o);
            String badFx = VoiceEffects.error(x.get(Keys.EFFECTS));   // (2026-12-02) the voice studio's settings, put on each voice it makes
            if (badFx != null) return "“" + Util.str(x, Keys.NAME) + "”: " + badFx;
            for (String k : x.keySet()) if (!KEYS.contains(k)) return "a voice has id, name, model, voice, style, speed, language, default, note, effects, description, sample, sample_ok and seed";
            String badActing = VoiceActing.cardError(x);   // (2026-12-29) for voice models that act: a description, a voice sample, a seed
            if (badActing != null) return "“" + Util.str(x, Keys.NAME) + "”: " + badActing;
            if (Util.str(x, Keys.NAME).isBlank() || Util.str(x, Keys.NAME).length() > 40) return "each voice needs a name of at most 40 characters";
            if (Util.truthy(x, Keys.MODEL) && Models.installed() && Models.entry(Util.str(x, Keys.MODEL), ModelRole.VOICE) == null) return "“" + Util.str(x, Keys.NAME) + "”: its model must be a voice model in Connections";   // (2026-12-13) without the locally hosted models add-on it's kept as it is
            if (Util.str(x, Keys.VOICE).length() > 60 || Util.str(x, Keys.NOTE).length() > 200) return "a voice's voice is at most 60 characters, its note 200";
            if (!Util.str(x, Keys.STYLE).isEmpty() && !Voice.STYLES.contains(Util.str(x, Keys.STYLE))) return "a voice's style is plain or expressive";
            if (x.get(Keys.SPEED) != null && (!(x.get(Keys.SPEED) instanceof Number n) || n.doubleValue() < 0.5 || n.doubleValue() > 2)) return "a voice's speed is 0.5 to 2";
            if (Util.truthy(x, Keys.DEFAULT)) defaults++;
        }
        return defaults > 1 ? "only one voice can be the default" : null;
    }
    public static List<Object> cleanVoices(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(v)) {
            Map<String, Object> x = Util.clean(Util.map(o));
            x.put(Keys.ID, Util.truthy(x, Keys.ID) ? Util.str(x, Keys.ID) : Util.newId("pv"));
            x.put(Keys.NAME, Util.str(x, Keys.NAME).strip());
            if (!Util.truthy(x, Keys.DEFAULT)) x.remove(Keys.DEFAULT);
            if (Util.str(x, Keys.DESCRIPTION).isBlank()) x.remove(Keys.DESCRIPTION); else x.put(Keys.DESCRIPTION, Util.str(x, Keys.DESCRIPTION).strip());
            if (Util.str(x, Keys.SAMPLE).isBlank()) { x.remove(Keys.SAMPLE); x.remove(Keys.SAMPLE_OK); }
            // (2026-12-29) a voice described or copied from a sample keeps one seed, so every line sounds like the same person;
            // a card with neither (every voice made before) is left exactly as it was
            if (!x.containsKey(Keys.SEED) && (x.containsKey(Keys.DESCRIPTION) || x.containsKey(Keys.SAMPLE))) x.put(Keys.SEED, VoiceActing.seedOf(x));
            out.add(x);
        }
        return out;
    }
    /** (2026-12-24) cleanVoices for a video that already has voices: one given without an id that is one of them, unchanged,
     *  keeps its id. A new id each time a document was imported again made every scene say its words had changed. */
    public static List<Object> cleanVoices(Object v, Object had) {
        List<Object> given = new ArrayList<>();
        java.util.Set<Object> kept = new java.util.HashSet<>();
        for (Object o : Util.list(v)) {
            Map<String, Object> x = Util.clean(Util.map(o));
            for (Map<String, Object> old : Util.maps(had)) {
                Map<String, Object> same = new LinkedHashMap<>(old);
                Object id = same.remove(Keys.ID);
                if (!Util.truthy(x, Keys.ID) && comparable(x).equals(comparable(same)) && kept.add(id)) {
                    x.put(Keys.ID, id);
                    if (!x.containsKey(Keys.SEED) && old.get(Keys.SEED) != null) x.put(Keys.SEED, old.get(Keys.SEED));   // its seed stays
                }
            }
            given.add(x);
        }
        return cleanVoices(given);
    }
    private static String comparable(Map<String, Object> voice) {
        Map<String, Object> m = new java.util.TreeMap<>(voice);
        m.put(Keys.NAME, Util.str(voice, Keys.NAME).strip());
        m.remove(Keys.NOTE);   // a note isn't heard
        m.remove(Keys.SEED);   // given back without one, it's still the same voice (its seed is kept)
        if (!Util.truthy(voice, Keys.DEFAULT)) m.remove(Keys.DEFAULT);
        m.replaceAll((k, x) -> x instanceof Number n ? (Object) n.doubleValue() : x);
        return pixelstudios.util.Json.write(m);
    }
    /** (2026-12-02) The voices a video's scenes can speak with: the video's own (Setup → Voice), then its project's. */
    public static List<Map<String, Object>> voicesFor(Map<String, Object> reel) {
        List<Map<String, Object>> vs = new ArrayList<>(Util.maps(reel.get(Keys.VOICES)));
        vs.addAll(Util.maps(Records.project(reel).get(Keys.VOICES)));
        return vs;
    }

    /** The voice a scene speaks with: its own pick (the video's or project's voice), "same" (the scene before's, followed
     *  back), else the video's default voice, the project's, or the first; null when neither has any (the settings are used). */
    public static Map<String, Object> voiceOf(Map<String, Object> reel, Map<String, Object> clip) {
        List<Map<String, Object>> vs = voicesFor(reel);
        if (vs.isEmpty()) return null;
        List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
        int at = cs.indexOf(clip);
        String pick = Util.str(clip, Keys.VOICE_PICK);
        while (pick.equals("same") && at > 0) { at--; pick = Util.str(cs.get(at), Keys.VOICE_PICK); }
        for (Map<String, Object> v : vs) if (Util.str(v, Keys.ID).equals(pick)) return v;
        for (Map<String, Object> v : vs) if (Util.truthy(v, Keys.DEFAULT)) return v;
        return vs.get(0);
    }

    /** The scenes right after this one that speak with "the same voice as the scene before" (in a row), each with the
     *  voice it resolves to now. Under the lock. */
    public static Map<String, String> followers(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, String> out = new LinkedHashMap<>();
        List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
        for (int i = cs.indexOf(clip) + 1; i > 0 && i < cs.size() && Util.str(cs.get(i), Keys.VOICE_PICK).equals("same"); i++)
            { Map<String, Object> v = voiceOf(reel, cs.get(i)); out.put(Util.str(cs.get(i), Keys.ID), v == null ? "" : Util.str(v, Keys.ID)); }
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
        String id = !asked.isBlank() ? asked : Util.str(eff, Keys.VOICE_MODEL);
        return !id.isBlank() ? Models.entry(id, ModelRole.VOICE) : Models.first(ModelRole.VOICE);
    }

    /** (2026-12-29) After a project's or video's voices changed: a scene speaking with a voice card whose description or
     *  sample changed, for a model that uses it, gets Needs remake, when its voice was made by a model (not uploaded or
     *  recorded). Cards that only gained an id, and every voice nobody changed, are left alone. Under the lock. */
    public static void remakeHeard(Map<String, Object> target, Object before, boolean video) {
        Map<String, Map<String, Object>> was = new LinkedHashMap<>();
        for (Map<String, Object> v : Util.maps(before)) was.put(Util.str(v, Keys.ID), v);
        java.util.Set<String> changed = new java.util.HashSet<>();
        for (Map<String, Object> v : Util.maps(target.get(Keys.VOICES))) {
            Map<String, Object> old = was.get(Util.str(v, Keys.ID));
            if (old == null) continue;
            if (!Models.installed()) return;
            String mid = Util.truthy(v, Keys.MODEL) ? Util.str(v, Keys.MODEL) : Util.str(target, Keys.VOICE_MODEL);   // no model of its own: the one it speaks with
            VoiceActing act = VoiceActing.of(mid.isBlank() ? Models.first(ModelRole.VOICE) : Models.entry(mid, ModelRole.VOICE));
            if (act == null) continue;
            boolean heard = (act.usesDescription() && !VoiceSamples.described(old).equals(VoiceSamples.described(v)))
                    || (act.usesSample() && !Util.str(old, Keys.SAMPLE).equals(Util.str(v, Keys.SAMPLE)));
            if (heard) changed.add(Util.str(v, Keys.ID));
        }
        if (changed.isEmpty()) return;
        List<Map<String, Object>> reels = new ArrayList<>();
        if (video) reels.add(target);
        else for (Map<String, Object> r : Store.REELS.values()) if (Util.str(r, Keys.PROJECT).equals(Util.str(target, Keys.ID))) reels.add(r);
        for (Map<String, Object> reel : reels)
            for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
                Map<String, Object> pv = voiceOf(reel, c);
                if (pv == null || !changed.contains(Util.str(pv, Keys.ID))) continue;
                if (c.get(Keys.VOICE) instanceof Map<?, ?> vm && !List.of("upload", "recording").contains(String.valueOf(vm.get(Keys.SOURCE))) && !Util.truthy(c, Keys.VOICE_REMAKE)) {
                    c.put(Keys.VOICE_REMAKE, true);
                    StoreSaves.saveClip(reel, c);
                }
            }
    }
}
