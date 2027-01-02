package pixelstudios.addons.voicestudio.api;

import java.util.List;

/** What a music bed can be made of: the moods, the keys, the instruments and the lengths. (2027-01-02, the owner: "music
 *  moods… names and plain values; functions stay, found by id") The moods are cards in this add-on's
 *  resources/configs/catalog/music-moods/, read at start by dao/MoodCards; a wrong one is left out and named in the log. The keys and the
 *  instruments stay here: each instrument is played by code (synth/BedInstruments), found by its id. */
public final class Moods {
    private Moods() {}

    public static final int MIN_SECONDS = 5, MAX_SECONDS = 120;
    public static final List<String> KEYS = List.of("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B");
    public static final List<String> INSTRUMENTS = List.of("tanpura", "pad", "flute", "tabla", "bass", "piano");
    /** The cards' kind: {@code resources/configs/catalog/music-moods/<id>.json}. */
    public static final String KIND = "music-moods";
}
