package pixelstudios.config;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02): colour-themes.json is whole and holds the ready themes and meaning colours that
 * settings/colour-themes.js had (CT_READY after Default, CT_MEANING), field by field and in order; a wrong theme is named; the
 * page no longer writes them itself.
 */
public final class ColourThemesTest {
    private ColourThemesTest() {}

    /** The old CT_READY after Default (2027-01-02): id, name, dark main/bg/text, light main/bg/text. */
    static final List<List<String>> BEFORE = List.of(
            List.of("forest", "Forest", "#5fbf7f", "#0f1612", "#e3ece5", "#1f7a45", "#f2f6f1", "#18231b"),
            List.of("sunset", "Sunset", "#ff8a5c", "#1a1210", "#f1e6e1", "#b8461f", "#fbf4ef", "#2a1a14"),
            List.of("plum", "Plum", "#c08cff", "#15111b", "#ebe5f2", "#6a3fb0", "#f6f2fa", "#221a2d"),
            List.of("grey", "Plain grey", "#b4b8bf", "#141414", "#e6e6e6", "#4a4f57", "#f4f4f4", "#1d1d1d"));
    static final List<String> MEANING_BEFORE = List.of("#4fbf7a", "#e0a33a", "#e5604f", "#1e8a4c", "#a86a10", "#c8412f");

    public static void run() {
        Map<String, Object> file = Util.map(Json.parse(Text.read(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/colour-themes.json"))));
        check(ColourThemes.problems(file).isEmpty(), "colour-themes.json", ColourThemes.problems(file));
        List<List<String>> now = new ArrayList<>();
        for (Map<String, Object> t : Util.maps(file.get("themes"))) {
            List<String> row = new ArrayList<>(List.of(Util.str(t, "id"), Util.str(t, "name")));
            for (String side : ColourThemes.SIDES) for (String c : ColourThemes.THREE) row.add(Util.str(Util.map(t.get(side)), c));
            now.add(row);
        }
        check(now.equals(BEFORE), "the ready themes are the old ones, in order", now);
        List<String> meaning = new ArrayList<>();
        for (String side : ColourThemes.SIDES) for (String c : ColourThemes.MEANING) meaning.add(Util.str(Util.map(Util.map(file.get("meaning")).get(side)), c));
        check(meaning.equals(MEANING_BEFORE), "the meaning colours are the old ones", meaning);

        check(!ColourThemes.problems(Map.of("themes", List.of(Map.of("id", "default", "name", "x")), "meaning", file.get("meaning"))).isEmpty(), "a theme can't take Default's id");
        check(!ColourThemes.problems(Map.of("themes", List.of(Map.of("id", "bad", "name", "Bad", "dark", Map.of("main", "red", "bg", "#000000", "text", "#ffffff"),
                "light", Map.of("main", "#000000", "bg", "#ffffff", "text", "#000000"))), "meaning", file.get("meaning"))).isEmpty(), "a colour must be #rrggbb");
        String page = Text.read(TestEnvironment.ROOT.resolve("static/js/settings/colour-themes.js"));
        check(!page.contains("#5fbf7f") && !page.contains("#4fbf7a"), "the page doesn't write the themes again");
    }
}
