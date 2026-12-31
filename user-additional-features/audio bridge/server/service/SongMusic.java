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
 * The song as the video's music: its Video music (background_music; since 2026-12-31, one song chosen in one place), from the
 * part's start and once. Before, the song was one of the video's audio tracks; such a track moves to Video music at the next
 * cut, with its volume and fades. Other music (a track of the video's or its project's, or another song as its music) is only
 * replaced when the page has asked first.
 */
public final class SongMusic {
    private SongMusic() {}

    /** A new song track's loudness (%): the main music of the video, under the voices. */
    static final double VOLUME = 60;

    /** The names of the other music the video has now (its project's, its own tracks, its Video music). Under the lock. */
    public static List<String> others(Map<String, Object> reel, String song) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> t : tracks(reel)) if (music(t) && !Util.str(t, Keys.ID).equals(song)) out.add(name(Util.str(t, Keys.ID)));
        Map<String, Object> bg = Util.map(reel.get(Keys.BACKGROUND_MUSIC));
        if (Util.truthy(bg, Keys.ID) && !Util.str(bg, Keys.ID).equals(song)) out.add(name(Util.str(bg, Keys.ID)) + " (Video music)");
        return out;
    }

    /** Makes the song the video's music (other music taken out), playing from..to of it (to 0: its end). Under the lock. */
    public static void use(Map<String, Object> reel, String song, double from, double to) {
        List<Map<String, Object>> keep = new ArrayList<>();
        Map<String, Object> mine = null;
        boolean other = false;
        for (Map<String, Object> t : tracks(reel)) {
            if (Util.str(t, Keys.ID).equals(song)) { if (mine == null) mine = t; other = true; } else if (music(t)) other = true; else keep.add(new LinkedHashMap<>(t));
        }
        if (other) {
            Map<String, Object> was = reel.get(Keys.AUDIO) instanceof Map<?, ?> m ? Util.map(m) : Map.of();
            Map<String, Object> out = Util.obj(Keys.CLIP_VOLUME, was.get(Keys.CLIP_VOLUME) != null ? Util.num(was, Keys.CLIP_VOLUME) : 100.0, Keys.TRACKS, keep);
            for (Map.Entry<String, Object> e : was.entrySet()) if (!out.containsKey(e.getKey()) && !e.getKey().equals(VideoKeys.FROM_PROJECT)) out.put(e.getKey(), e.getValue());
            reel.put(Keys.AUDIO, out);
        }
        Map<String, Object> bg = Util.map(reel.get(Keys.BACKGROUND_MUSIC)), b = Util.str(bg, Keys.ID).equals(song) ? new LinkedHashMap<>(bg)
                : mine != null ? Util.obj(Keys.ID, song, Keys.VOLUME, Math.min(100, mine.get(Keys.VOLUME) == null ? 100 : Util.num(mine, Keys.VOLUME)), Keys.FADE_IN, Math.min(10, Util.num(mine, Keys.FADE_IN)), Keys.FADE_OUT, Math.min(10, Util.num(mine, Keys.FADE_OUT)))
                : Util.obj(Keys.ID, song, Keys.VOLUME, VOLUME, Keys.FADE_IN, 0.0, Keys.FADE_OUT, 1.0);
        b.put(Keys.FROM, Util.round3(from));
        if (to > 0) b.put(Keys.TO, Util.round3(to)); else b.remove(Keys.TO);
        b.put(Keys.LOOP, false);
        reel.put(Keys.BACKGROUND_MUSIC, b);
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
