package pixelstudios.addons.audiobridge.service;

import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.api.VideoKeys;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The song as the video's music, through the studio's own audio tracks: one track from the part's start (its offset),
 * from the video's start, ending where the part ends; ducked under the voices like any music when the video's
 * auto-ducking is on. Other music (a track of the video's or its project's, or background music) is only replaced when
 * the page has asked first.
 */
public final class SongMusic {
    private SongMusic() {}

    /** A new song track's loudness (%): the main music of the video, under the voices. */
    static final double VOLUME = 60;

    /** The names of the other music the video has now (its project's, its own tracks, its background music). Under the lock. */
    public static List<String> others(Map<String, Object> reel, String song) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> t : tracks(reel)) if (music(t) && !Util.str(t, Keys.ID).equals(song)) out.add(name(Util.str(t, Keys.ID)));
        Map<String, Object> bg = Util.map(reel.get(Keys.BACKGROUND_MUSIC));
        if (Util.truthy(bg, Keys.ID) && !Util.str(bg, Keys.ID).equals(song)) out.add(name(Util.str(bg, Keys.ID)) + " (background music)");
        return out;
    }

    /**
     * The video's audio with the song in it (other music taken out when it was there), or null when nothing changes.
     * end: where the part ends in the video (0: it plays to the song's end).
     */
    public static Map<String, Object> with(Map<String, Object> reel, String song, double from, double end) {
        Map<String, Object> was = reel.get(Keys.AUDIO) instanceof Map<?, ?> m ? Util.map(m) : null;
        List<Map<String, Object>> keep = new ArrayList<>();
        Map<String, Object> mine = null;
        for (Map<String, Object> t : tracks(reel)) {
            if (Util.str(t, Keys.ID).equals(song)) { if (mine == null) mine = t; continue; }
            if (!music(t)) keep.add(new LinkedHashMap<>(t));
        }
        Map<String, Object> t = mine == null ? Util.obj(Keys.ID, song, Keys.VOLUME, VOLUME, Keys.FADE_IN, 0.0, Keys.FADE_OUT, 1.0) : new LinkedHashMap<>(mine);
        t.put(Keys.START, 0.0); t.put(Keys.OFFSET, Util.round3(from)); t.put(Keys.LOOP, false);
        if (end > 0.2) t.put(Keys.END, Util.round3(end)); else t.remove(Keys.END);
        keep.add(t);
        Map<String, Object> out = Util.obj(Keys.CLIP_VOLUME, was != null && was.get(Keys.CLIP_VOLUME) != null ? Util.num(was, Keys.CLIP_VOLUME) : 100.0, Keys.TRACKS, keep);
        if (was != null) for (Map.Entry<String, Object> e : was.entrySet()) if (!out.containsKey(e.getKey()) && !e.getKey().equals(VideoKeys.FROM_PROJECT)) out.put(e.getKey(), e.getValue());
        if (AudioMix.audioError(out) != null) return null;
        return String.valueOf(out).equals(String.valueOf(was)) && Util.map(reel.get(Keys.BACKGROUND_MUSIC)).isEmpty() ? null : out;
    }

    /** The video's tracks now: its own, else its project's (the music it was given in turn). */
    static List<Map<String, Object>> tracks(Map<String, Object> reel) {
        Map<String, Object> a = AudioMix.audioFor(Records.project(reel), reel);
        return a == null ? List.of() : Util.maps(a.get(Keys.TRACKS));
    }

    /** A music track: not a voice or a sound effect. */
    static boolean music(Map<String, Object> t) {
        if (Util.truthy(t, Keys.VOICE) || Util.truthy(t, Keys.SFX)) return false;
        Map<String, Object> a = Store.AUDIO.get(Util.str(t, Keys.ID));
        return a == null || !List.of("effect", "voice").contains(Util.str(a, Keys.KIND));
    }

    static String name(String id) { Map<String, Object> a = Store.AUDIO.get(id); return a == null ? "a sound that's gone" : "“" + Util.str(a, Keys.NAME) + "”"; }
}
