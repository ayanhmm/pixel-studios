package pixelstudios.catalog;

import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-02, the owner: "each library's own config holds… its search filters (id, label, choices, default, tip)…
 * filters that are really the same share one list… a config entry without its code, or code without its entry, must fail a
 * test"): every library-filters.json is whole, a box's filters are in the folder whose page draws that box, each filter the
 * page code names is in a config and each one in a config is named by the code, a shared list is used by more than one box,
 * and no search box keeps its choices in its code.
 */
public final class LibraryFiltersTest {
    private LibraryFiltersTest() {}

    private static final Pattern USE = Pattern.compile("lib(?:Pick|TickBox|Default|Label|Choices|Filter)\\(\"([a-z]+)\", \"([a-z]+)\"");

    public static void run() throws IOException {
        Path root = TestEnvironment.ROOT, apis = root.resolve("user-additional-features/open apis");
        Map<String, Object> core = Util.map(Json.parse(Files.readString(root.resolve("src/main/resources/configs/lists/library-filters.json"))));
        Map<String, Object> shared = Util.map(core.get("shared"));
        check(Util.map(core.get("filters")).isEmpty(), "the studio's library-filters.json holds a library's filters: they go in its own folder");
        Map<String, Integer> sharedUse = new LinkedHashMap<>();
        Set<String> inConfig = new LinkedHashSet<>(), inCode = new LinkedHashSet<>();
        for (Path f : files(apis, "resources/configs/lists/library-filters.json")) {
            Path folder = f.getParent().getParent().getParent().getParent();
            String code = pages(folder);
            Map<String, Object> boxes = Util.map(Util.map(Json.parse(Files.readString(f))).get("filters"));
            check(!boxes.isEmpty(), f + " has no filters");
            for (Map.Entry<String, Object> b : boxes.entrySet()) {
                String box = b.getKey();
                Set<String> ids = new LinkedHashSet<>();
                for (Map<String, Object> e : Util.maps(b.getValue())) {
                    String id = Util.str(e, Keys.ID), at = f.getFileName() + " in " + apis.relativize(folder) + ": " + box + "." + id + " ";
                    check(id.matches("[a-z]{1,20}") && ids.add(id), at + "needs an id (a-z) that the box has once");
                    check(code.contains("\"" + box + "\", \"" + id + "\""), at + "isn't used by its folder's page code");
                    inConfig.add(box + "." + id);
                    Object c = e.get("choices");
                    boolean tick = e.containsKey("tick");
                    check(tick != (c != null), at + "is a tick box (tick) or a list (choices), not both or neither");
                    if (tick) {
                        check(e.get("default") instanceof Boolean && !Util.str(e, "tick").isBlank() && !Util.str(e, "tip").isBlank(), at + "a tick box needs its words, a tip and a default true or false");
                        continue;
                    }
                    List<Object> choices;
                    if (c instanceof String name) {
                        check(shared.containsKey(name), at + "names the shared choices \"" + name + "\", which library-filters.json hasn't got");
                        sharedUse.merge(name, 1, Integer::sum);
                        choices = Util.list(shared.get(name));
                    } else choices = Util.list(c);
                    Set<String> values = new LinkedHashSet<>();
                    for (Object o : choices) {
                        List<Object> pair = Util.list(o);
                        check(pair.size() == 2 && pair.get(0) instanceof String && pair.get(1) instanceof String && !String.valueOf(pair.get(1)).isBlank(), at + "a choice is [what is sent, what is shown]", o);
                        check(values.add(String.valueOf(pair.get(0))), at + "offers " + pair.get(0) + " twice");
                    }
                    check(values.contains(Util.str(e, "default")) || id.equals("source") && Util.str(e, "default").isEmpty(), at + "has a default that isn't one of its choices");
                }
            }
        }
        for (Path js : files(apis, ".js")) {
            String t = Files.readString(js);
            Matcher m = USE.matcher(t);
            while (m.find()) inCode.add(m.group(1) + "." + m.group(2));
            check(!Pattern.compile("srcPick\\([^,]+, \\[\\[").matcher(t).find(), apis.relativize(js) + " keeps a filter's choices in its code: they go in its library-filters.json");
        }
        eq(new java.util.TreeSet<>(inCode), new java.util.TreeSet<>(inConfig), "the filters the page code names and the ones in the configs");
        for (Map.Entry<String, Object> s : shared.entrySet()) check(sharedUse.getOrDefault(s.getKey(), 0) >= 2, "the shared choices \"" + s.getKey() + "\" are used by fewer than two boxes: keep them in the library's own");
    }

    /** The page code of a library folder: its own and its outer folders' (a shared box's filters sit in the outer one). */
    private static String pages(Path folder) throws IOException {
        StringBuilder b = new StringBuilder();
        for (Path js : files(folder, ".js")) b.append(Files.readString(js));
        return b.toString();
    }

    private static List<Path> files(Path dir, String ending) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) { return s.filter(p -> p.toString().replace('\\', '/').endsWith(ending)).sorted().toList(); }   // (on Windows too)
    }
}
