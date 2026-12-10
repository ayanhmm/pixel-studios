package pixelstudios.videos.validation;

import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** Whether what is sent about when a video's sounds, voice pieces and camera notes play can be kept. */
public final class SfxTimesValidator {
    private SfxTimesValidator() {}

    /** {clips, voices?, camera_notes?}: the 400 message, or null. */
    public static String error(Map<String, Object> reel, Map<String, Object> body) {
        Map<String, Object> by = U.map(body.get("clips"));
        for (var e : by.entrySet()) {
            Map<String, Object> c = Records.findClip(reel, e.getKey());
            if (c == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof List) || U.list(e.getValue()).size() > 48) return "each scene has a list of at most 48 sounds";   // its template's (12) and its pictures' movements' (36)
            for (Object o : U.list(e.getValue())) {
                Map<String, Object> x = U.map(o);
                if (!Store.AUDIO.containsKey(U.str(x, "audio")) || !(x.get("at") instanceof Number) || U.num(x, "at") < 0 || U.num(x, "at") > 120 || U.num(x, "volume") < 0 || U.num(x, "volume") > 300)
                    return "each sound is {audio: a Catalog → Audios id, at: 0–120 s, volume?: 0–300}";
            }
        }
        String badV = VoiceMore.timesError(reel, body.get("voices"));   // (2026-12-08) {clip id: [{audio, at}]}: when each voice piece after the first starts
        if (badV != null) return badV;
        Map<String, Object> notes = U.map(body.get("camera_notes"));   // {clip id: "" | why its camera used its seconds} (2026-12-01)
        for (var e : notes.entrySet()) {
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof String) || U.str(notes, e.getKey()).length() > 300) return "a camera note is text (at most 300)";
        }
        return null;
    }
}
