package pixelstudios.addons.voicestudio.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a music bed can be made of: the moods, the keys, the instruments and the lengths. */
public final class Moods {
    private Moods() {}

    public static final int MIN_SECONDS = 5, MAX_SECONDS = 120;
    public static final List<String> KEYS = List.of("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B");
    public static final List<String> INSTRUMENTS = List.of("tanpura", "pad", "flute", "tabla", "bass", "piano");
    public static final List<String> MOOD_IDS = List.of("calm", "tense", "epic", "playful", "devotional", "hip-hop", "dark-trap");

    private static final Map<String, Mood> moods = new LinkedHashMap<>();
    public static final Map<String, Mood> MOODS = Collections.unmodifiableMap(moods);
    static {
        add(new Mood("calm", "Calm", "A soft tanpura and a warm pad over slow chords: for narration that needs to breathe.", new int[]{0, 2, 4, 7, 9},
                new int[][]{{0, 4, 7, 11}, {9, 0, 4, 7}, {5, 9, 0, 4}, {7, 11, 2, 5}}, 2, "D...n...", 0.34, 60, 0, List.of("tanpura", "pad"), 0.18, null));
        add(new Mood("tense", "Tense", "A low drone and a dark pad that never settles, a soft pulse underneath: suspense, danger, a secret.", new int[]{0, 1, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7, 10}, {1, 5, 8}, {0, 3, 7, 10}, {8, 0, 3}}, 2, "g..g..k.", 0.30, 72, 9, List.of("tanpura", "pad", "tabla"), 0.3, null));
        add(new Mood("epic", "Epic", "A big slow pad, a deep bass and drum hits: battles, arrivals, turning points. A synthesiser, not an orchestra.", new int[]{0, 2, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7, 10}, {8, 0, 3}, {3, 7, 10}, {10, 2, 5}}, 1, "DgDgnDtn", 0.38, 84, 2, List.of("pad", "bass", "tabla", "piano"), 0.55, null));
        add(new Mood("playful", "Playful", "A bouncy piano, a light flute and a tabla loop: comedy, animals, a happy errand.", new int[]{0, 2, 4, 7, 9},
                new int[][]{{0, 4, 7}, {7, 11, 2}, {9, 0, 4}, {5, 9, 0}}, 1, "DgntnkDn", 0.22, 112, 7, List.of("piano", "flute", "tabla", "bass"), 0.7, null));
        add(new Mood("devotional", "Devotional", "A tanpura on Sa and Pa, a drone pad, a gentle flute and a slow tabla: prayer, temples, stories of the old days.", new int[]{0, 1, 4, 5, 7, 8, 11},
                new int[][]{{0, 7, 12}, {0, 5, 7}, {0, 7, 12}, {0, 4, 7}}, 2, "D.n.g.n.", 0.36, 66, 5, List.of("tanpura", "pad", "flute", "tabla"), 0.2, null));
        // (2026-12-30, owner) two moods with a beat to rap over: they start with a ready beat (BeatPatterns)
        add(new Mood("hip-hop", "Hip-hop", "A boom bap beat under soft piano chords, about 90 beats a minute: a beat to rap or talk over.", new int[]{0, 2, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7, 10}, {8, 0, 3}, {3, 7, 10}, {10, 2, 5}}, 2, "D...g...", 0.2, 90, 9, List.of("piano", "pad"), 0.35, "boom-bap"));
        add(new Mood("dark-trap", "Dark trap", "A trap beat with a deep sliding 808 and a dark pad, about 140 beats a minute.", new int[]{0, 1, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7}, {1, 5, 8}, {0, 3, 7}, {8, 0, 3}}, 2, "g..g..k.", 0.28, 140, 4, List.of("pad", "piano"), 0.15, "trap"));
    }
    private static void add(Mood m) { moods.put(m.id(), m); }
}
