package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.synth.BedSynth;
import pixelstudios.addons.voicestudio.validation.MusicSettingsValidator;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.fail;

/**
 * Unit tests (2026-12-30, owner): the music bed's beat and volumes. Old settings make the very same bytes as before the beat was
 * added (checksums recorded before the change, on Linux x86_64, compared exactly on x86_64 machines); the beat's checks; a kick
 * on every beat lands on the beat; a muted instrument is the same as one left out.
 */
public final class MusicBedBeatTest {
    private MusicBedBeatTest() {}

    private static final String ABC = "X:1\nT:t\nM:4/4\nL:1/8\nQ:1/4=90\nK:D\n\"D\"DEFG \"A\"ABcd|\"G\"BAGF \"D\"D4|";
    /** {mood, settings added, SHA-256 of the WAV made before the beat existed} (length 12, seed 7). */
    private static final Object[][] OLD = {
        {"calm", Map.of(), "50ec3a8c2495708d2c79c7f364e873410dcc308c15f28a5531d01e2f28ae44a2"},
        {"tense", Map.of(), "d6943576749554529c86c782292168fdc2451dda354a0f65b2fc0fb046a0f5ac"},
        {"epic", Map.of(), "1714f4d59d975e7dcd7e0c01d18fa2d1892780f3e027a382c00bb86315d13c60"},
        {"playful", Map.of(), "b3b18e5f484a59eaae0722657c09b3352d6bb947b39f9ff8b67efb4c8c03a67f"},
        {"devotional", Map.of(), "9d9769a4a2941e87f7a72d12755b7e483102682e34577eea2b6f200c872be448"},
        {"playful", Map.of("key", "C", "tempo", 100, "instruments", List.of("tanpura", "pad", "flute", "tabla", "bass", "piano")), "826a4e8e44a0b23ad2f9e2a72223c1aff59018a683128ac6a7c35bc6a6082792"},
        {"calm", Map.of("abc", ABC), "8018d9159775de71810f5fb23ec9f4d2e9f4367a58271afe5690b17e5f25ee01"}};

    private static String refused(Supplier<Object> call) {
        try { call.get(); } catch (IllegalArgumentException e) { return e.getMessage(); }
        throw fail("accepted");
    }
    private static Map<String, Object> settings(String mood, Map<String, ?> more) {
        Map<String, Object> in = new LinkedHashMap<>();
        in.put("mood", mood);
        in.putAll(more);
        in.putIfAbsent("length", 12);
        in.put("seed", 7);
        return MusicSettingsValidator.settings(in);
    }
    private static byte[] made(Map<String, Object> s) {
        try {
            Path p = BedSynth.render(s);
            byte[] b = Files.readAllBytes(p);
            Files.delete(p);
            return b;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static String sha(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static void run() {
        // old settings: unchanged, and no beat or volumes added to them
        boolean sameMachine = List.of("amd64", "x86_64").contains(System.getProperty("os.arch"));
        for (Object[] c : OLD) {
            @SuppressWarnings("unchecked") Map<String, Object> s = settings((String) c[0], (Map<String, ?>) c[1]);
            check(!s.containsKey("beat") && !s.containsKey("volumes"), s);
            if (sameMachine) eq(sha(made(s)), c[2]);
        }
        // the beat's checks
        Map<String, Object> hip = settings("hip-hop", Map.of());
        eq(Util.map(hip.get("beat")).get("bars"), 1);
        eq(Util.map(Util.map(hip.get("beat")).get("rows")).get("snare"), "....3.......3...");
        eq(hip.get("tempo"), 90L);
        check(settings("dark-trap", Map.of()).get("tempo").equals(140L));
        Map<String, Object> off = new LinkedHashMap<>(Map.of("mood", "hip-hop", "length", 6));
        off.put("beat", null);
        check(MusicSettingsValidator.settings(off).containsKey("beat") && MusicSettingsValidator.settings(off).get("beat") == null, "a ready beat turned off stays off");
        eq(refused(() -> settings("calm", Map.of("beat", "loud"))).startsWith("beat is {bars"), true);
        eq(refused(() -> settings("calm", Map.of("beat", Map.of("bars", 5)))), "beat bars is 1 to 4");
        eq(refused(() -> settings("calm", Map.of("beat", Map.of("swing", 60)))), "beat swing is 0 to 50 (percent)");
        eq(refused(() -> settings("calm", Map.of("beat", Map.of("rows", Map.of("cowbell", "."))))), "a beat row is one of kick, snare, clap, hat, open_hat, bass808, dhol, shaker, not “cowbell”");
        eq(refused(() -> settings("calm", Map.of("beat", Map.of("rows", Map.of("kick", "3..."))))), "the beat's kick row is 16 steps (16 a bar) of . 1 2 3");
        eq(refused(() -> settings("calm", Map.of("beat", Map.of("rows", Map.of("kick", "r".repeat(16)))))), "the beat's kick row is 16 steps (16 a bar) of . 1 2 3");
        check(settings("calm", Map.of("beat", Map.of("rows", Map.of("hat", "r".repeat(16))))).containsKey("beat"), "the closed hi-hat rolls");
        check(refused(() -> settings("calm", Map.of("volumes", Map.of("pad", 300)))).startsWith("volumes is"));
        check(refused(() -> settings("calm", Map.of("volumes", Map.of("kazoo", 50)))).startsWith("volumes is"));
        check(!settings("calm", Map.of("volumes", Map.of("pad", 100))).containsKey("volumes"), "100 is left out");
        // a beat alone needs no instrument
        Map<String, Object> kicks = settings("calm", Map.of("instruments", List.of(), "tempo", 120, "length", 10, "beat", Map.of("rows", Map.of("kick", "3...3...3...3..."))));
        double[] x = samples(made(kicks));
        // a kick on every beat: from 2 s on, the 30 ms after each beat is far louder than the 30 ms before it
        for (int beat = 4; beat < 18; beat++) {
            int at = beat * 24000;
            check(energy(x, at, at + 1440) > 20 * energy(x, at - 1440, at), "a kick at beat " + beat);
        }
        // a muted instrument is the same as one left out; another volume changes the track
        byte[] without = made(settings("calm", Map.of("instruments", List.of("tanpura"), "length", 6)));
        check(Arrays.equals(made(settings("calm", Map.of("length", 6, "volumes", Map.of("pad", 0)))), without), "muted is left out");
        check(!Arrays.equals(made(settings("calm", Map.of("length", 6, "volumes", Map.of("pad", 50)))), made(settings("calm", Map.of("length", 6)))), "half as loud is another track");
        // the same settings with a beat, the same track
        check(Arrays.equals(made(settings("dark-trap", Map.of("length", 6))), made(settings("dark-trap", Map.of("length", 6)))), "a beat is made the same each time");
    }
    private static double[] samples(byte[] wav) {
        double[] x = new double[(wav.length - 44) / 2];
        for (int i = 0; i < x.length; i++) x[i] = (short) ((wav[44 + 2 * i] & 255) | (wav[45 + 2 * i] << 8)) / 32768.0;
        return x;
    }
    private static double energy(double[] x, int from, int to) {
        double e = 1e-12;
        for (int i = Math.max(0, from); i < Math.min(x.length, to); i++) e += x[i] * x[i];
        return e;
    }
}
