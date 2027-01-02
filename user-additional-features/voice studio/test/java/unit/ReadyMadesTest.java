package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.api.Mood;
import pixelstudios.addons.voicestudio.api.Moods;
import pixelstudios.addons.voicestudio.api.RecipeFormat;
import pixelstudios.addons.voicestudio.dao.MoodCards;
import pixelstudios.addons.voicestudio.validation.ReadySounds;
import pixelstudios.config.Lists;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * (2027-01-02) Unit tests: the voice studio's ready-mades read from its files (the music moods, the sound starters) and its
 * instruments' and sound sources' names (lists/sound-parts.json). Each file entry has its code and each code entry its file
 * entry; a wrong card is named and left out. That the moods still sound the same: {@link MusicBedBeatTest}.
 */
public final class ReadyMadesTest {
    private ReadyMadesTest() {}

    private static final Path PAGE = Path.of("user-additional-features", "voice studio", "page");

    public static void run() {
        // the moods: the seven, in order, each from its card
        eq(MoodCards.ids(), List.of("calm", "tense", "epic", "playful", "devotional", "hip-hop", "dark-trap"));
        Mood epic = MoodCards.all().get("epic");
        check(epic.deepPianoBars() && epic.tablaVolume() == 1.5, epic);
        check(!MoodCards.all().get("calm").deepPianoBars() && MoodCards.all().get("calm").tablaVolume() == 0.8);
        // a wrong card is refused with what is wrong (and the studio leaves it out)
        Map<String, Object> bad = new LinkedHashMap<>(card("calm"));
        bad.put(Keys.KEY, "H");
        check(refused(bad).startsWith("key is one of"));
        bad = new LinkedHashMap<>(card("calm"));
        bad.put("instruments", List.of("tanpura", "banjo"));
        check(refused(bad).startsWith("an instrument is one of"));
        bad = new LinkedHashMap<>(card("calm"));
        bad.put("tabla", "Dx");
        check(refused(bad).startsWith("tabla is"));
        bad = new LinkedHashMap<>(card("calm"));
        bad.remove("deep_piano_bars");
        check(refused(bad).startsWith("deep_piano_bars"));

        // the sound starters: the eight, in order, each recipe checked and keeping its seed
        List<String> starters = new ArrayList<>();
        for (Map<String, Object> s : ReadySounds.all()) {
            starters.add(Util.str(s, Keys.ID));
            check(!Util.str(s, Keys.NAME).isBlank() && Util.map(s.get(Keys.RECIPE)).get("seed") instanceof Number, s);
            check(!s.containsKey("order") && !s.containsKey("builtin"), s);
        }
        eq(starters, List.of("bell", "whoosh", "drum", "impact", "zap", "ding", "wind", "heartbeat"));

        // the names: one for each instrument and sound source the server plays, and a picture for each in the page
        Map<String, Object> parts = Lists.get("sound-parts");
        eq(ids(parts.get("instruments")), Moods.INSTRUMENTS);
        eq(ids(parts.get("sources")), RecipeFormat.SOURCES);
        String beds = read("music-beds.js"), layers = read("sound-layers.js");
        for (String i : Moods.INSTRUMENTS) check(beds.contains(" " + i + ": '<"), "music-beds.js has no picture for " + i);
        for (String s : RecipeFormat.SOURCES) check(layers.contains((s.contains("-") ? "\"" + s + "\"" : s) + ": [\"#"), "sound-layers.js has no colour and wave for " + s);
    }

    private static Map<String, Object> card(String id) {
        for (Map<String, Object> c : pixelstudios.config.Config.builtinCards(Moods.KIND)) if (id.equals(c.get(Keys.ID))) return c;
        throw new AssertionError("no card " + id);
    }

    private static String refused(Map<String, Object> card) {
        try { MoodCards.of(card); } catch (IllegalArgumentException e) { return e.getMessage(); }
        throw new AssertionError("accepted " + card);
    }

    private static List<String> ids(Object list) {
        List<String> out = new ArrayList<>();
        for (Object o : Util.list(list)) {
            Map<String, Object> m = Util.map(o);
            check(!Util.str(m, Keys.NAME).isBlank() && !Util.str(m, "about").isBlank(), m);
            out.add(Util.str(m, Keys.ID));
        }
        return out;
    }

    private static String read(String file) {
        try { return Files.readString(PAGE.resolve(file)); } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
