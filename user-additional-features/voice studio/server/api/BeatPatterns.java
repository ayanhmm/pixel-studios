package pixelstudios.addons.voicestudio.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-30, owner) The music bed's beat: its drum rows and the ready patterns to start from. A row is written as 16 steps a
 * bar: {@code .} silent, {@code 1} soft, {@code 2} normal, {@code 3} strong, and for the closed hi-hat also {@code r} (a roll of
 * two) and {@code t} (a roll of three). Every row is made by code on this Mac; none is a recording.
 */
public final class BeatPatterns {
    private BeatPatterns() {}

    public static final String KICK = "kick", SNARE = "snare", CLAP = "clap", HAT = "hat", OPEN_HAT = "open_hat", BASS_808 = "bass808", DHOL = "dhol", SHAKER = "shaker";
    public static final List<String> ROWS = List.of(KICK, SNARE, CLAP, HAT, OPEN_HAT, BASS_808, DHOL, SHAKER);
    public static final int STEPS = 16, MAX_BARS = 4, MAX_SWING = 50;

    /** A ready pattern: its name, a line about it, its bars, its swing (0–50) and its rows (each 16 × bars steps). */
    public record Pattern(String id, String name, String about, int bars, int swing, Map<String, String> rows) {}

    private static final Map<String, Pattern> patterns = new LinkedHashMap<>();
    public static final Map<String, Pattern> PATTERNS = Collections.unmodifiableMap(patterns);
    static {
        add("boom-bap", "Boom bap", "A heavy kick, a hard snare on 2 and 4, a swung hi-hat.", 1, 18,
                KICK, "3......2..2.....", SNARE, "....3.......3...", HAT, "2.1.2.1.2.1.2.1.", BASS_808, "3.........2.....");
        add("trap", "Trap", "A sliding 808, a snare on 3 and quick hi-hat rolls.", 2, 0,
                KICK, "3......2..3.....3.....2...2..2..", SNARE, "........3...............3.......", HAT, "2.2.2.2.2.2.2r2r2.2.2.2.t.2.2.2r",
                OPEN_HAT, "..............................1.", BASS_808, "3......2..3.....3.....2...2..2..");
        add("dholak", "Dholak", "A dhol with a shaker and claps: a wedding song, a festival.", 1, 10,
                KICK, "3.......3.......", CLAP, "....2.......2...", DHOL, "3..2..2.3..2.2..", SHAKER, "1.2.1.2.1.2.1.2.");
        add("four-on-the-floor", "Four on the floor", "A kick on every beat and an open hi-hat in between: dance music.", 1, 0,
                KICK, "3...3...3...3...", CLAP, "....3.......3...", HAT, "1...1...1...1...", OPEN_HAT, "..2...2...2...2.", BASS_808, "3.......2.......");
        add("slow-and-sparse", "Slow and sparse", "A few soft hits with room to breathe: for talking over.", 1, 0,
                KICK, "3.........1.....", SNARE, "........2.......", HAT, "1...1...1...1...");
    }
    private static void add(String id, String name, String about, int bars, int swing, String... rows) {
        Map<String, String> r = new LinkedHashMap<>();
        for (String row : ROWS) r.put(row, ".".repeat(STEPS * bars));
        for (int i = 0; i < rows.length; i += 2) r.put(rows[i], rows[i + 1]);
        patterns.put(id, new Pattern(id, name, about, bars, swing, Collections.unmodifiableMap(r)));
    }
}
