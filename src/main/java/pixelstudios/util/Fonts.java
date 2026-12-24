package pixelstudios.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The computer's own fonts the studio draws text in: thumbnails, templates' font settings and text watermarks. A Mac and
 *  Windows come with the same ones under other file names (2026-12-24); DIN Condensed and Chalkduster are only a Mac's. */
public final class Fonts {
    private Fonts() {}

    /** The fonts text can be drawn in: [id, name, CSS family, CSS weight, file]. Only those on this computer are offered. */
    private static final String SUP = "/System/Library/Fonts/Supplemental/";
    private static final String WINDOWS_FONTS = Computer.WINDOWS ? System.getenv().getOrDefault("WINDIR", "C:/Windows") + "/Fonts/" : "";
    private static String place(String mac, String windows) { return !Computer.WINDOWS ? SUP + mac : windows.isEmpty() ? "" : WINDOWS_FONTS + windows; }
    public static final List<String[]> ALL = List.of(
            new String[]{"arial-bold", "Arial Bold", "Arial", "700", place("Arial Bold.ttf", "arialbd.ttf")},
            new String[]{"arial", "Arial", "Arial", "400", place("Arial.ttf", "arial.ttf")},
            new String[]{"arial-black", "Arial Black", "Arial Black", "900", place("Arial Black.ttf", "ariblk.ttf")},
            new String[]{"arial-rounded", "Arial Rounded", "Arial Rounded MT Bold", "700", place("Arial Rounded Bold.ttf", "ARLRDBD.TTF")},
            new String[]{"impact", "Impact", "Impact", "400", place("Impact.ttf", "impact.ttf")},
            new String[]{"din-condensed", "DIN Condensed", "DIN Condensed", "700", place("DIN Condensed Bold.ttf", "")},
            new String[]{"verdana-bold", "Verdana Bold", "Verdana", "700", place("Verdana Bold.ttf", "verdanab.ttf")},
            new String[]{"trebuchet-bold", "Trebuchet Bold", "Trebuchet MS", "700", place("Trebuchet MS Bold.ttf", "trebucbd.ttf")},
            new String[]{"tahoma-bold", "Tahoma Bold", "Tahoma", "700", place("Tahoma Bold.ttf", "tahomabd.ttf")},
            new String[]{"georgia-bold", "Georgia Bold", "Georgia", "700", place("Georgia Bold.ttf", "georgiab.ttf")},
            new String[]{"times-bold", "Times Bold", "Times New Roman", "700", place("Times New Roman Bold.ttf", "timesbd.ttf")},
            new String[]{"courier-bold", "Courier Bold", "Courier New", "700", place("Courier New Bold.ttf", "courbd.ttf")},
            new String[]{"comic-bold", "Comic Sans Bold", "Comic Sans MS", "700", place("Comic Sans MS Bold.ttf", "comicbd.ttf")},
            new String[]{"brush", "Brush Script", "Brush Script MT", "400", place("Brush Script.ttf", "BRUSHSCI.TTF")},
            new String[]{"chalkduster", "Chalkduster", "Chalkduster", "400", place("Chalkduster.ttf", "")});
    private static boolean there(String[] font) { return !font[4].isEmpty() && Files.isRegularFile(Path.of(font[4])); }
    /** The fonts for /state: [{id, name, css, weight}], only those whose file is on this computer. */
    public static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (String[] f : ALL) if (there(f)) out.add(Util.obj(Keys.ID, f[0], Keys.NAME, f[1], Keys.CSS, f[2], Keys.WEIGHT, Integer.parseInt(f[3])));
        return out;
    }
    /** The font file for a font id (the usual one when it's unknown or isn't here). */
    public static String file(String id) {
        for (String[] f : ALL) if (f[0].equals(id) && there(f)) return f[4];
        if (Computer.WINDOWS) for (String[] f : ALL) if (there(f)) return f[4];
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
