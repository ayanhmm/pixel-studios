package pixelstudios.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The Mac's own fonts the studio draws text in: thumbnails, templates' font settings and text watermarks. */
public final class Fonts {
    private Fonts() {}

    /** The fonts text can be drawn in: [id, name, CSS family, CSS weight, file]. Only those on this Mac are offered. */
    private static final String SUP = "/System/Library/Fonts/Supplemental/";
    public static final List<String[]> ALL = List.of(
            new String[]{"arial-bold", "Arial Bold", "Arial", "700", SUP + "Arial Bold.ttf"},
            new String[]{"arial", "Arial", "Arial", "400", SUP + "Arial.ttf"},
            new String[]{"arial-black", "Arial Black", "Arial Black", "900", SUP + "Arial Black.ttf"},
            new String[]{"arial-rounded", "Arial Rounded", "Arial Rounded MT Bold", "700", SUP + "Arial Rounded Bold.ttf"},
            new String[]{"impact", "Impact", "Impact", "400", SUP + "Impact.ttf"},
            new String[]{"din-condensed", "DIN Condensed", "DIN Condensed", "700", SUP + "DIN Condensed Bold.ttf"},
            new String[]{"verdana-bold", "Verdana Bold", "Verdana", "700", SUP + "Verdana Bold.ttf"},
            new String[]{"trebuchet-bold", "Trebuchet Bold", "Trebuchet MS", "700", SUP + "Trebuchet MS Bold.ttf"},
            new String[]{"tahoma-bold", "Tahoma Bold", "Tahoma", "700", SUP + "Tahoma Bold.ttf"},
            new String[]{"georgia-bold", "Georgia Bold", "Georgia", "700", SUP + "Georgia Bold.ttf"},
            new String[]{"times-bold", "Times Bold", "Times New Roman", "700", SUP + "Times New Roman Bold.ttf"},
            new String[]{"courier-bold", "Courier Bold", "Courier New", "700", SUP + "Courier New Bold.ttf"},
            new String[]{"comic-bold", "Comic Sans Bold", "Comic Sans MS", "700", SUP + "Comic Sans MS Bold.ttf"},
            new String[]{"brush", "Brush Script", "Brush Script MT", "400", SUP + "Brush Script.ttf"},
            new String[]{"chalkduster", "Chalkduster", "Chalkduster", "400", SUP + "Chalkduster.ttf"});
    /** The fonts for /state: [{id, name, css, weight}], only those whose file is on this Mac. */
    public static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (String[] f : ALL) if (Files.isRegularFile(Path.of(f[4]))) out.add(Util.obj(Keys.ID, f[0], Keys.NAME, f[1], Keys.CSS, f[2], Keys.WEIGHT, Integer.parseInt(f[3])));
        return out;
    }
    /** The font file for a font id (the first one on this Mac when it's unknown). */
    public static String file(String id) {
        for (String[] f : ALL) if (f[0].equals(id) && Files.isRegularFile(Path.of(f[4]))) return f[4];
        return fallback();
    }
    /** A font that every Mac has, for text watermarks and thumbnails. Off a Mac (the tests on Linux CI, 2026-12-15) a
     *  common Linux font stands in, so text is still drawn there; a Mac never gets that far. */
    public static String fallback() {
        for (String f : List.of(SUP + "Arial Bold.ttf", "/System/Library/Fonts/Helvetica.ttc", "/Library/Fonts/Arial.ttf",
                "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"))
            if (Files.isRegularFile(Path.of(f))) return f;
        return "";
    }
}
