package pixelstudios.addons.voicestudio.api;

import java.util.List;

/** A mood: its scale (semitones above the key), chords (each a list of semitones; the first is the root), how many bars
 *  a chord lasts, the tabla pattern, the reverb, what it starts with, and (2026-12-30) the ready beat it starts with (null: none).
 *  (2027-01-02) From its card (Moods): also how loud its tabla is, and whether a bar's first piano note is an octave lower
 *  (both were written in the code for epic and playful). */
public record Mood(String id, String name, String about, int[] scale, int[][] chords, int chordBars, String tabla, double reverb, int tempo, int key, List<String> instruments, double pianoDensity, String beat,
                   double tablaVolume, boolean deepPianoBars) {}
