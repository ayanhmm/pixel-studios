package pixelstudios.config;

import pixelstudios.util.Computer;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The computer's own fonts the studio draws text in: thumbnails, templates' font settings and text watermarks. A Mac and
 *  Windows come with the same ones under other file names (2026-12-24); DIN Condensed and Chalkduster are only a Mac's.
 *  (2027-01-02, the owner: "one list of fonts for the page and the server") The fonts are in configs/lists/fonts.json, with
 *  those a note's rich text offers: this class reads the ones marked "drawn", once; the page reads the "notes" ones. */
public final class Fonts {
    private Fonts() {}

    /** The list's name: {@code configs/lists/fonts.json}. */
    public static final String LIST = "fonts";
    /** Where a font can be picked: text the studio draws, or a note's rich text (shown by the browser). */
    public static final String DRAWN = "drawn", NOTES = "notes";

    private static final String SUP = "/System/Library/Fonts/Supplemental/";
    private static final String WINDOWS_FONTS = Computer.WINDOWS ? System.getenv().getOrDefault("WINDIR", "C:/Windows") + "/Fonts/" : "";
    private static String place(String mac, String windows) { return !Computer.WINDOWS ? (mac.isEmpty() ? "" : SUP + mac) : windows.isEmpty() ? "" : WINDOWS_FONTS + windows; }

    private static volatile Object readFrom;
    private static volatile List<String[]> drawnFonts = List.of();
    private static final Set<String> SAID = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The fonts text can be drawn in: [id, name, CSS family, CSS weight, file]. Only those on this computer are offered.
     *  Worked out again only when the lists were read again (at start; in the tests, for another app folder). */
    public static List<String[]> all() {
        Object list = Lists.get(LIST).get(LIST);
        if (list != readFrom) { drawnFonts = drawn(Util.list(list)); readFrom = list; }
        return drawnFonts;
    }

    /** The "drawn" fonts of the list, each as [id, name, CSS family, CSS weight, file]; a wrong entry is skipped and named in the log. */
    static List<String[]> drawn(List<?> entries) {
        List<String[]> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object o : entries) {
            String bad = problem(o, ids);
            if (bad != null) { if (SAID.add(bad)) Log.warn("Fonts (configs/lists/fonts.json): " + bad + ": skipped"); continue; }
            Map<String, Object> m = Util.map(o);
            if (!Util.list(m.get("use")).contains(DRAWN)) continue;
            out.add(new String[]{Util.str(m, Keys.ID), Util.str(m, Keys.NAME), Util.str(m, Keys.CSS), String.valueOf(((Number) m.get(Keys.WEIGHT)).intValue()),
                    place(Util.str(m, "mac"), Util.str(m, "windows"))});
        }
        return Collections.unmodifiableList(out);
    }

    /** What is wrong with one entry, or null (ids: the ones seen before, which this one's is added to). */
    public static String problem(Object o, Set<String> ids) {
        if (!(o instanceof Map<?, ?> m)) return "an entry that isn't an object";
        String id = m.get(Keys.ID) instanceof String s ? s : "";
        if (!id.matches("[a-z0-9-]{1,40}")) return "an entry without an id of small letters, numbers and dashes";
        if (!ids.add(id)) return id + " is in the list twice";
        if (!(m.get(Keys.NAME) instanceof String n) || n.isBlank()) return id + ": no name";
        if (!(m.get(Keys.CSS) instanceof String c) || c.isBlank() || c.matches(".*[;{}<>].*")) return id + ": css must be font families";
        List<?> use = m.get("use") instanceof List<?> l ? l : List.of();
        if (use.isEmpty() || use.stream().anyMatch(u -> !DRAWN.equals(u) && !NOTES.equals(u))) return id + ": use must be drawn and/or notes";
        if (use.contains(DRAWN)) {
            if (!(m.get(Keys.WEIGHT) instanceof Number w) || w.intValue() < 100 || w.intValue() > 900) return id + ": a drawn font needs a weight from 100 to 900";
            for (String f : List.of("mac", "windows"))
                if (!(m.get(f) instanceof String s) || s.contains("/") || s.contains("\\") || s.contains("..")) return id + ": " + f + " must be a file name (\"\" when that computer hasn't got it)";
        }
        return null;
    }

    private static boolean there(String[] font) { return !font[4].isEmpty() && Files.isRegularFile(Path.of(font[4])); }
    /** The fonts for /state: [{id, name, css, weight}], only those whose file is on this computer. */
    public static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (String[] f : all()) if (there(f)) out.add(Util.obj(Keys.ID, f[0], Keys.NAME, f[1], Keys.CSS, f[2], Keys.WEIGHT, Integer.parseInt(f[3])));
        return out;
    }
    /** The font file for a font id (the usual one when it's unknown or isn't here). */
    public static String file(String id) {
        for (String[] f : all()) if (f[0].equals(id) && there(f)) return f[4];
        if (Computer.WINDOWS) for (String[] f : all()) if (there(f)) return f[4];
        return Computer.WINDOWS ? "" : fallback();
    }
    /** A font that every Mac and every Windows PC has, for text watermarks and thumbnails. Off a Mac (the tests on Linux CI, 2026-12-15) a
     *  common Linux font stands in, so text is still drawn there; a Mac never gets that far. */
    public static String fallback() {
        if (Computer.WINDOWS) return file("arial-bold");
        for (String f : List.of(SUP + "Arial Bold.ttf", "/System/Library/Fonts/Helvetica.ttc", "/Library/Fonts/Arial.ttf",
                "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"))
            if (Files.isRegularFile(Path.of(f))) return f;
        return "";
    }
}
