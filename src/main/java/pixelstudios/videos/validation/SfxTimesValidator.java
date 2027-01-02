package pixelstudios.videos.validation;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.videos.SceneBeats;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether what is sent about when a video's sounds, voice pieces and camera notes play can be kept. */
public final class SfxTimesValidator {
    private SfxTimesValidator() {}

    /** {clips, voices?, camera_notes?, beats?}: the 400 message, or null. */
    public static String error(Map<String, Object> reel, Map<String, Object> body) {
        Map<String, Object> by = Util.map(body.get(Keys.CLIPS));
        for (var e : by.entrySet()) {
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            if (c == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof List) || Util.list(e.getValue()).size() > 48) return "each scene has a list of at most 48 sounds";   // its template's (12) and its pictures' movements' (36)
            for (Object o : Util.list(e.getValue())) {
                Map<String, Object> x = Util.map(o);
                if (!Store.AUDIO.containsKey(Util.str(x, Keys.AUDIO)) || !(x.get(Keys.AT) instanceof Number) || Util.num(x, Keys.AT) < 0 || Util.num(x, Keys.AT) > 120 || Util.num(x, Keys.VOLUME) < 0 || Util.num(x, Keys.VOLUME) > 300)
                    return "each sound is {audio: a Catalog → Audios id, at: 0–120 s, volume?: 0–300}";
                if (soundError(x) != null) return soundError(x);
            }
        }
        String badV = VoiceMore.timesError(reel, body.get(Keys.VOICES));   // (2026-12-08) {clip id: [{audio, at}]}: when each voice piece after the first starts
        if (badV != null) return badV;
        Map<String, Object> notes = Util.map(body.get(VideoKeys.CAMERA_NOTES));   // {clip id: "" | why its camera used its seconds} (2026-12-01)
        for (var e : notes.entrySet()) {
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof String) || Util.str(notes, e.getKey()).length() > 300) return "a camera note is text (at most 300)";
        }
        for (var e : Util.map(body.get(SceneBeats.KEY)).entrySet()) {   // (2027-01-02) {clip id: when things happen in it, as drawn}
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            String bad = SceneBeats.error(e.getValue());
            if (bad != null) return bad;
        }
        return null;
    }

    /** (2026-12-28) a 3D scene's sound may also say how long it plays (secs: 0.1–120), that it loops for those seconds (loop: true) and how much
     *  of a looping one was already gone when the scene began (skip: 0–600). The message, or null. */
    static String soundError(Map<String, Object> x) {
        Object secs = x.get(VideoKeys.SFX_SECS), loop = x.get(Keys.LOOP), skip = x.get(VideoKeys.SFX_SKIP);
        if (secs != null && (!(secs instanceof Number) || Util.num(x, VideoKeys.SFX_SECS) < 0.1 || Util.num(x, VideoKeys.SFX_SECS) > 120)) return "a sound's secs is 0.1–120 (how long it plays)";
        if (loop != null && !(loop instanceof Boolean)) return "a sound's loop is true or false";
        if (Boolean.TRUE.equals(loop) && secs == null) return "a looping sound says how long it plays (secs)";
        if (skip != null && (!(skip instanceof Number) || Util.num(x, VideoKeys.SFX_SKIP) < 0 || Util.num(x, VideoKeys.SFX_SKIP) > 600)) return "a sound's skip is 0–600 s";
        return null;
    }
}
