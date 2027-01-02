package pixelstudios.videos;

import pixelstudios.store.Records;
import pixelstudios.templates.Templates;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02) When things happen in a scene as the page draws it, kept on the scene as beats so the studio can say
 * where it drags (DraggingScenes). Only the page knows the moments (an action "on word 4", a camera move that starts at
 * someone's way in), as with its sound effects' times, so it sends them with those (POST reels/&lt;id&gt;/sfx-times,
 * beats: {scene id: {length, last, hold, text_at, text_words}}), in seconds into the scene:
 * <ul><li>length: the scene's length as drawn;</li>
 * <li>last: when the last thing that isn't tied to its end happens or ends (an action, a way in, a path, a sound, a
 *  variant change, a camera move); its words are counted by the studio itself;</li>
 * <li>hold: when its ending starts (someone goes out, or its transition out);</li>
 * <li>text_at, text_words: when its title text is all in, and how many words it has (read at the alert's pace).</li></ul>
 * The studio keeps with them a signature of the scene as it was then (sig): once the scene changes, they no longer count.
 */
public final class SceneBeats {
    private SceneBeats() {}

    public static final String KEY = "beats";
    static final List<String> FIELDS = List.of("length", "last", "hold", "text_at", "text_words");
    /** What a signature leaves out: what the studio works out or keeps about a scene, and what changes no drawing. */
    private static final List<String> NOT_SIGNED = List.of(KEY, "status", "error", "rendered", "rendering", "sfx_times", "camera_note", "waiting_since",
            "voice_missing", "voice_remake", "name", "description", "prompt", "_v", "_at", "_names");

    /** Why these beats can't be kept; null when they're fine. */
    public static String error(Object v) {
        if (!(v instanceof Map<?, ?> m)) return "beats are {length, last, hold, text_at, text_words}";
        for (Object k : m.keySet()) if (!FIELDS.contains(String.valueOf(k))) return "beats have only length, last, hold, text_at and text_words, not '" + k + "'";
        for (String k : FIELDS) {
            Object x = m.get(k);
            double most = k.equals("text_words") ? 400 : 600;
            if (!(x instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < 0 || n.doubleValue() > most) return "beats." + k + " is a number from 0 to " + (long) most;
        }
        return null;
    }

    /** Keeps what the page sent, signed with the scene as it is now. */
    public static void put(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> beats) {
        Map<String, Object> b = new LinkedHashMap<>();
        for (String k : FIELDS) b.put(k, Util.round3(Util.num(beats, k)));
        b.put(Keys.SIG, sig(reel, clip));
        clip.put(KEY, b);
    }

    /** Its beats, when they were measured on the scene as it is now; else null. */
    public static Map<String, Object> fresh(Map<String, Object> reel, Map<String, Object> clip) {
        if (!(clip.get(KEY) instanceof Map<?, ?>)) return null;
        Map<String, Object> b = Util.map(clip.get(KEY));
        return Util.str(b, Keys.SIG).equals(sig(reel, clip)) ? b : null;
    }

    /** A short signature of everything that changes how the scene is drawn: its own fields, its video's and project's
     *  settings (a template, a style, a sound of the video's) and its template's. */
    static String sig(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> c = new LinkedHashMap<>(clip);
        NOT_SIGNED.forEach(c::remove);
        Map<String, Object> video = Records.effective(Records.project(reel), reel);
        c.put("_video", video);
        String tpl = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        Map<String, Object> t = tpl.isEmpty() ? null : Templates.template(tpl);
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(Json.write(c).getBytes(StandardCharsets.UTF_8));
            if (t != null) d.update(Json.write(t).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : d.digest()) sb.append(String.format("%02x", x));
            return sb.substring(0, 20);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
