package pixelstudios.addons.voicestudio.api;

import java.util.List;

/** A mood: its scale (semitones above the key), chords (each a list of semitones; the first is the root), how many bars
 *  a chord lasts, the tabla pattern, the reverb, and what it starts with. */
public record Mood(String id, String name, String about, int[] scale, int[][] chords, int chordBars, String tabla, double reverb, int tempo, int key, List<String> instruments, double pianoDensity) {}
