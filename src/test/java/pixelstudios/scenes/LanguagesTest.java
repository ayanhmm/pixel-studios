package pixelstudios.scenes;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "render-options.json becomes languages.json, and the server takes its allowed
 * languages from it"): languages.json is whole and has the three languages of before, with their names, in their order;
 * the server allows those and says so in the same words as before; a wrong entry is skipped and the rest kept.
 */
public final class LanguagesTest {
    private LanguagesTest() {}

    public static void run() {
        List<?> file = Util.list(Util.map(Json.parse(Text.read(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/languages.json")))).get(Languages.LIST));
        HashSet<String> ids = new HashSet<>();
        for (Object o : file) check(Languages.problem(o, ids) == null, "languages.json", Languages.problem(o, new HashSet<>()));

        check(Languages.ids().equals(List.of("en", "hi", "hinglish")), "the languages of before, in their order", Languages.ids());
        check(Languages.pairs().equals(List.of(List.of("en", "English"), List.of("hi", "Hindi"), List.of("hinglish", "Hinglish"))), "their names", Languages.pairs());
        check(Languages.error().equals("language must be en, hi or hinglish"), "the words of before", Languages.error());
        check(Languages.known("hinglish") && !Languages.known("fr") && !Languages.known(null) && !Languages.known(3), "allowed");
        check(Scenes.videoError(Map.of("language", "fr")) != null && Scenes.videoError(Map.of("language", "hi")) == null, "a video's language is checked");
        check(Scenes.options().equals(Map.of("languages", Languages.pairs())), "render_options keeps the languages", Scenes.options());

        List<String[]> read = Languages.of(List.of(Map.of("id", "en", "name", "English"), Map.of("id", "en", "name", "Again"), Map.of("id", "Bad Id", "name", "x"),
                Map.of("id", "ta"), "not an entry", Map.of("id", "ta", "name", "Tamil")));
        check(read.stream().map(l -> l[0]).toList().equals(List.of("en", "ta")), "a wrong entry is skipped, the rest kept", read.stream().map(l -> l[0]).toList());
    }
}
