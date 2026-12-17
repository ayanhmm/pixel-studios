package pixelstudios.videos.validation;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether what is sent about when a video's sounds, voice pieces and camera notes play can be kept. */
public final class SfxTimesValidator {
    private SfxTimesValidator() {}

    /** {clips, voices?, camera_notes?}: the 400 message, or null. */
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
            }
        }
        String badV = VoiceMore.timesError(reel, body.get(Keys.VOICES));   // (2026-12-08) {clip id: [{audio, at}]}: when each voice piece after the first starts
        if (badV != null) return badV;
        Map<String, Object> notes = Util.map(body.get(VideoKeys.CAMERA_NOTES));   // {clip id: "" | why its camera used its seconds} (2026-12-01)
        for (var e : notes.entrySet()) {
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof String) || Util.str(notes, e.getKey()).length() > 300) return "a camera note is text (at most 300)";
        }
        return null;
    }
}
