package pixelstudios.addons.voicestudio.dao;

import pixelstudios.addons.voicestudio.api.BeatPatterns;
import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static pixelstudios.addons.voicestudio.api.Moods.INSTRUMENTS;
import static pixelstudios.addons.voicestudio.api.Moods.KEYS;
import static pixelstudios.addons.voicestudio.api.Moods.KIND;

/** (2027-01-02) The music moods: the cards in this add-on's resources/configs/catalog/music-moods/, read by the studio at
 *  start ({@code Config.builtinCards}) and checked here. A wrong card is left out and named in the log (file and field).
 *  What each mood's values mean: api/Mood; how they are played: synth/BedSynth. */
public final class MoodCards {
    private MoodCards() {}

    private static volatile List<Map<String, Object>> readFrom;
    private static volatile Map<String, Mood> moods = Map.of();

    /** The moods by id, in the cards' order. */
    public static Map<String, Mood> all() {
        List<Map<String, Object>> cards = Config.builtinCards(KIND);
        if (cards != readFrom) {
            Map<String, Mood> out = new LinkedHashMap<>();
            for (Map<String, Object> c : cards) {
                try { Mood m = of(c); out.putIfAbsent(m.id(), m); }
                catch (IllegalArgumentException | ClassCastException x) {
                    Log.warn("Built-in cards: configs/catalog/" + KIND + "/" + Util.str(c, Keys.ID) + ".json (voice studio): " + x.getMessage() + "; left out");
                }
            }
            moods = Collections.unmodifiableMap(out);
            readFrom = cards;
        }
        return moods;
    }

    /** The mood ids, in order. */
    public static List<String> ids() { return List.copyOf(all().keySet()); }

    /** One card as a mood; IllegalArgumentException says what is wrong. */
    public static Mood of(Map<String, Object> c) {
        String id = Util.str(c, Keys.ID), name = Util.str(c, Keys.NAME), about = Util.str(c, VoiceStudioKeys.ABOUT);
        if (name.isBlank() || about.isBlank()) throw new IllegalArgumentException("it needs a name and an about");
        int key = KEYS.indexOf(Util.str(c, Keys.KEY));
        if (key < 0) throw new IllegalArgumentException("key is one of " + String.join(", ", KEYS));
        int tempo = whole(c, VoiceStudioKeys.TEMPO, 40, 160);
        List<String> ins = new ArrayList<>();
        for (Object o : Util.list(c.get(VoiceStudioKeys.INSTRUMENTS))) {
            if (!INSTRUMENTS.contains(String.valueOf(o))) throw new IllegalArgumentException("an instrument is one of " + String.join(", ", INSTRUMENTS));
            ins.add(String.valueOf(o));
        }
        int[] scale = notes(c.get(Keys.SCALE), "scale");
        List<?> ch = Util.list(c.get("chords"));
        if (ch.isEmpty()) throw new IllegalArgumentException("chords is a list of chords");
        int[][] chords = new int[ch.size()][];
        for (int i = 0; i < chords.length; i++) chords[i] = notes(ch.get(i), "a chord");
        String tabla = Util.str(c, "tabla");
        if (!tabla.matches("[Dgnkt.]{1,32}")) throw new IllegalArgumentException("tabla is a pattern of D, g, n, k, t and . (a rest)");
        String beat = c.get(VoiceStudioKeys.BEAT) == null ? null : Util.str(c, VoiceStudioKeys.BEAT);
        if (beat != null && !BeatPatterns.PATTERNS.containsKey(beat)) throw new IllegalArgumentException("beat is one of " + String.join(", ", BeatPatterns.PATTERNS.keySet()) + ", or null");
        if (!(c.get("deep_piano_bars") instanceof Boolean deep)) throw new IllegalArgumentException("deep_piano_bars is true or false");
        return new Mood(id, name, about, scale, chords, whole(c, "chord_bars", 1, 8), tabla, part(c, Keys.REVERB, 1), tempo, key, List.copyOf(ins),
                part(c, "piano_density", 1), beat, part(c, "tabla_volume", 3), deep);
    }

    private static int whole(Map<String, Object> c, String k, int lo, int hi) {
        if (!(c.get(k) instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.intValue() < lo || n.intValue() > hi)
            throw new IllegalArgumentException(k + " is a whole number from " + lo + " to " + hi);
        return n.intValue();
    }

    private static double part(Map<String, Object> c, String k, double hi) {
        if (!(c.get(k) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > hi) throw new IllegalArgumentException(k + " is a number from 0 to " + (int) hi);
        return n.doubleValue();
    }

    private static int[] notes(Object o, String what) {
        List<?> l = Util.list(o);
        if (l.isEmpty() || l.size() > 12) throw new IllegalArgumentException(what + " is 1 to 12 semitones (0 to 12)");
        int[] out = new int[l.size()];
        for (int i = 0; i < out.length; i++) {
            if (!(l.get(i) instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.intValue() < 0 || n.intValue() > 12) throw new IllegalArgumentException(what + " is 1 to 12 semitones (0 to 12)");
            out[i] = n.intValue();
        }
        return out;
    }
}
