package pixelstudios.config;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "one list of fonts for the page and the server… keep every saved font id, and today's
 * fallback"): fonts.json is whole; its drawn fonts are util/Fonts.java's old table and its notes fonts ui/rich-text.js's old
 * FONTS, field by field; a wrong entry is skipped and the rest kept; an unknown font id still gets today's fallback file; the
 * page and the server no longer write the fonts themselves.
 */
public final class FontsTest {
    private FontsTest() {}

    /** The old tables (2027-01-02): drawn [id, name, family, weight, Mac file, Windows file]; notes [id, name, families]. */
    static final List<List<String>> DRAWN_BEFORE = List.of(
            List.of("arial-bold", "Arial Bold", "Arial", "700", "Arial Bold.ttf", "arialbd.ttf"), List.of("arial", "Arial", "Arial", "400", "Arial.ttf", "arial.ttf"),
            List.of("arial-black", "Arial Black", "Arial Black", "900", "Arial Black.ttf", "ariblk.ttf"),
            List.of("arial-rounded", "Arial Rounded", "Arial Rounded MT Bold", "700", "Arial Rounded Bold.ttf", "ARLRDBD.TTF"),
            List.of("impact", "Impact", "Impact", "400", "Impact.ttf", "impact.ttf"), List.of("din-condensed", "DIN Condensed", "DIN Condensed", "700", "DIN Condensed Bold.ttf", ""),
            List.of("verdana-bold", "Verdana Bold", "Verdana", "700", "Verdana Bold.ttf", "verdanab.ttf"),
            List.of("trebuchet-bold", "Trebuchet Bold", "Trebuchet MS", "700", "Trebuchet MS Bold.ttf", "trebucbd.ttf"),
            List.of("tahoma-bold", "Tahoma Bold", "Tahoma", "700", "Tahoma Bold.ttf", "tahomabd.ttf"), List.of("georgia-bold", "Georgia Bold", "Georgia", "700", "Georgia Bold.ttf", "georgiab.ttf"),
            List.of("times-bold", "Times Bold", "Times New Roman", "700", "Times New Roman Bold.ttf", "timesbd.ttf"),
            List.of("courier-bold", "Courier Bold", "Courier New", "700", "Courier New Bold.ttf", "courbd.ttf"),
            List.of("comic-bold", "Comic Sans Bold", "Comic Sans MS", "700", "Comic Sans MS Bold.ttf", "comicbd.ttf"),
            List.of("brush", "Brush Script", "Brush Script MT", "400", "Brush Script.ttf", "BRUSHSCI.TTF"), List.of("chalkduster", "Chalkduster", "Chalkduster", "400", "Chalkduster.ttf", ""));
    static final List<List<String>> NOTES_BEFORE = List.of(
            List.of("sans", "Sans-serif", "-apple-system, \"Helvetica Neue\", Arial, sans-serif"), List.of("serif", "Serif", "Georgia, \"Times New Roman\", serif"),
            List.of("typewriter", "Typewriter", "\"American Typewriter\", \"Courier New\", monospace"), List.of("mono", "Monospace", "Menlo, Monaco, \"Courier New\", monospace"),
            List.of("handwriting", "Handwriting", "\"Bradley Hand\", \"Segoe Print\", \"Comic Sans MS\", cursive"), List.of("marker", "Marker", "\"Marker Felt\", \"Chalkboard SE\", fantasy"),
            List.of("display", "Display", "Futura, \"Avenir Next Condensed\", \"Trebuchet MS\", sans-serif"),
            List.of("rounded", "Rounded", "ui-rounded, \"SF Pro Rounded\", \"Arial Rounded MT Bold\", sans-serif"), List.of("elegant", "Elegant", "Didot, \"Bodoni 72\", \"Palatino\", serif"));

    public static void run() {
        List<?> file = Util.list(Util.map(Json.parse(Text.read(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/fonts.json")))).get(Fonts.LIST));
        HashSet<String> ids = new HashSet<>();
        for (Object o : file) check(Fonts.problem(o, ids) == null, "fonts.json", Fonts.problem(o, new HashSet<>()));

        List<List<String>> drawn = new ArrayList<>(), notes = new ArrayList<>();
        for (Map<String, Object> m : Util.maps(file)) {
            List<?> use = Util.list(m.get("use"));
            if (use.contains(Fonts.DRAWN)) drawn.add(List.of(Util.str(m, "id"), Util.str(m, "name"), Util.str(m, "css"), String.valueOf(((Number) m.get("weight")).intValue()), Util.str(m, "mac"), Util.str(m, "windows")));
            if (use.contains(Fonts.NOTES)) notes.add(List.of(Util.str(m, "id"), Util.str(m, "name"), Util.str(m, "css")));
        }
        check(drawn.equals(DRAWN_BEFORE), "the drawn fonts are the old table, in its order", drawn);
        check(notes.equals(NOTES_BEFORE), "the notes' fonts are the old ones, in their order", notes);

        // the server's reading: every old id, in order; a wrong entry is skipped and the rest kept
        List<String[]> read = Fonts.drawn(file);
        check(read.stream().map(f -> f[0]).toList().equals(DRAWN_BEFORE.stream().map(f -> f.get(0)).toList()), "the server reads every drawn font");
        List<Object> withBad = new ArrayList<>(file);
        withBad.add(1, Map.of("id", "Bad Id", "name", "x", "css", "x", "use", List.of("drawn")));
        withBad.add(2, Map.of("id", "no-file", "name", "x", "css", "x", "weight", 400, "mac", "../x.ttf", "windows", "", "use", List.of("drawn")));
        check(Fonts.drawn(withBad).size() == DRAWN_BEFORE.size(), "wrong entries are skipped, the others kept");
        check(Fonts.problem(Map.of("id", "evil", "name", "x", "css", "x; background:url(y)", "use", List.of("notes")), new HashSet<>()) != null, "css can't hold anything but families");

        // today's fallback: an unknown id gets the usual font (where this computer has one)
        check(Fonts.file("no-such-font").equals(Fonts.file("")), "an unknown font draws in the usual one");

        String page = Text.read(TestEnvironment.ROOT.resolve("static/js/ui/rich-text.js"));
        check(!page.contains("Helvetica Neue") && !page.contains("Bradley Hand"), "the page doesn't write the fonts again");
        check(!Text.read(TestEnvironment.ROOT.resolve("src/main/java/pixelstudios/config/Fonts.java")).contains("arialbd.ttf"), "the server doesn't write the fonts again");
    }
}
