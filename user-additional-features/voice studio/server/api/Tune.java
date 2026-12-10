package pixelstudios.addons.voicestudio.api;

import java.util.List;

/** A tune: its notes per voice, its chords, its length (whole notes), its key (tonic pitch class, mode text), meter, and tempo as quarter notes a minute (0: none given). */
public record Tune(String title, List<List<Tune.Note>> voices, List<Tune.Chord> chords, double length, int tonic, String key, double quarterBpm, int noteCount) {
    /** One sounding note (or chord): when it starts (in whole notes), how long, and its MIDI pitches (60 = middle C). */
    public record Note(double start, double dur, int[] midi) {}
    /** A chord symbol at a time (whole notes): its root pitch class 0–11 (C = 0), its offsets above the root, and the bass note's pitch class or -1. */
    public record Chord(double start, int root, int[] tones, int bass, String text) {}
}
