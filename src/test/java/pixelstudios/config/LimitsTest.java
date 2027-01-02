package pixelstudios.config;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "limits written twice… put each once in configs/lists/limits.json… a missing or wrong value
 * falls back to today's number"): limits.json is whole and every entry has its code and the other way round; the numbers are the
 * ones the page and the server had before; a wrong or missing value gives today's number and no file can pass the highest; the
 * page and the server read each one (and the page no longer writes the number itself).
 */
public final class LimitsTest {
    private LimitsTest() {}

    /** What the code had before (2027-01-02), page and server alike. */
    static final Map<String, Integer> BEFORE = new TreeMap<>(Map.of("tags", 12, "tag-length", 30, "template-elements", 8,
            "component-elements", 40, "element-movements", 4, "characters", 20, "things", 30, "crop-versions", 4, "own-alerts", 20));

    public static void run() throws IOException {
        Path root = TestEnvironment.ROOT;
        List<?> file = Util.list(Util.map(Json.parse(Text.read(root.resolve("src/main/resources/configs/lists/limits.json")))).get(Limits.LIST));
        check(Limits.problems(file).isEmpty(), "limits.json: " + Limits.problems(file));
        TreeMap<String, Integer> now = new TreeMap<>();
        for (String id : Limits.ids()) now.put(id, Limits.value(id, file));
        check(now.equals(BEFORE), "the limits are the numbers the code had before", now);
        for (var e : Limits.KNOWN.entrySet()) check(e.getValue().today() == BEFORE.get(e.getKey()) && e.getValue().highest() >= e.getValue().today(), e.getKey() + ": today's number and its highest");

        // a wrong, missing or too high value gives today's number; a lower one is used
        check(Limits.value("things", List.of(Map.of("id", "things", "value", 12))) == 12, "a lower number is used");
        for (Object bad : List.of(31, 0, -3, 2.5, "30", true))
            check(Limits.value("things", List.of(Map.of("id", "things", "value", bad))) == 30, "a wrong value gives today's number", bad);
        check(Limits.value("things", List.of()) == 30, "a missing entry gives today's number");
        check(!Limits.problems(List.of(Map.of("id", "made-up", "value", 3, "unit", "x", "about", "y"))).isEmpty(), "an entry no code reads fails");

        // both sides read each one: the server by Limits.value("id"), the page by studioLimit("id")
        TreeSet<String> server = found(root.resolve("src/main/java"), ".java", Pattern.compile("Limits\\.value\\(\"([a-z-]+)\"\\)"));
        TreeSet<String> page = found(root.resolve("static/js"), ".js", Pattern.compile("studioLimit\\(\"([a-z-]+)\"\\)"));
        check(server.equals(new TreeSet<>(Limits.ids())), "the server reads every limit, and no other", server);
        check(page.equals(new TreeSet<>(Limits.ids())), "the page reads every limit, and no other", page);
        String js = Text.read(root.resolve("static/js/template-editor/elements.js")) + Text.read(root.resolve("static/js/templates-ui/template-page-wiring.js"));
        check(!Pattern.compile("MAX_[A-Z_]+ = \\d").matcher(js).find(), "the page doesn't write these numbers again");
    }

    private static TreeSet<String> found(Path dir, String ending, Pattern p) throws IOException {
        TreeSet<String> out = new TreeSet<>();
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path f : s.filter(x -> x.toString().endsWith(ending)).toList()) { Matcher m = p.matcher(Files.readString(f)); while (m.find()) out.add(m.group(1)); }
        }
        return out;
    }
}
