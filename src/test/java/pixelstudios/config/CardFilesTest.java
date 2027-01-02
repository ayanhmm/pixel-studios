package pixelstudios.config;

import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02, the owner: "One file per card … One shared loader sets "builtin": true and keeps today's order from an
 * "order" number … Every file loads and is whole; ids are unique; order holds; an add-on's data goes with it; a bad entry is
 * skipped and named"): the built-in Catalog cards in configs/catalog/ (the studio's and the add-ons'), and the lists they
 * replaced not written in code again.
 */
public final class CardFilesTest {
    private CardFilesTest() {}

    /** How many cards of each kind the code had before (2027-01-02): the studio's and the add-ons' together. */
    static final Map<String, Integer> BEFORE = Map.of("movements", 80, "poses", 14, "aspects", 94, "deliveries", 19,   // 18, and (2027-01-02) "confused"
            "equalisers", 9, "cover-templates", 5, "voice-tuning", 11);

    public static void run() throws IOException {
        Path root = TestEnvironment.ROOT;
        CardFiles.Read now = CardFiles.readAll(root.resolve("src/main/resources/configs"));
        check(now.problems().isEmpty(), "every card file loads and is whole", now.problems());
        for (Map.Entry<String, Integer> k : BEFORE.entrySet())
            check(now.cards().getOrDefault(k.getKey(), List.of()).size() == k.getValue(), "as many " + k.getKey() + " as before", now.cards().getOrDefault(k.getKey(), List.of()).size());
        for (Map.Entry<String, List<Map<String, Object>>> k : now.cards().entrySet()) {
            Set<String> ids = new HashSet<>();
            for (Map<String, Object> c : k.getValue()) {
                check(ids.add(Util.str(c, "id")), k.getKey() + ": the id " + Util.str(c, "id") + " once");
                check(Boolean.TRUE.equals(c.get("builtin")) && !c.containsKey("order"), k.getKey() + "/" + Util.str(c, "id") + ": built in, with its order taken off");
            }
        }
        orderHolds(root.resolve("src/main/resources/configs/catalog"));
        try (Stream<Path> s = Files.list(root.resolve("user-additional-features"))) {
            for (Path a : s.toList()) if (Files.isDirectory(a.resolve("resources/configs/catalog"))) orderHolds(a.resolve("resources/configs/catalog"));
        }
        badEntries();
        addOnGoesWithIt(root);
        notInCodeAgain(root);
    }

    /** Each folder's cards come out in the order of their "order" numbers (a set: in its own order). */
    static void orderHolds(Path catalog) throws IOException {
        try (Stream<Path> kinds = Files.list(catalog)) {
            for (Path kind : kinds.filter(Files::isDirectory).toList()) {
                JsonConfigSource src = new JsonConfigSource(catalog.getParent(), List.of(), null);
                Map<String, List<Map<String, Object>>> into = new LinkedHashMap<>();
                List<String> problems = new ArrayList<>();
                CardFiles.add(into, problems, src, ConfigSource.STUDIO);
                List<Double> orders = new ArrayList<>();
                for (Map<String, Object> c : into.getOrDefault(kind.getFileName().toString(), List.of())) {
                    Path file = kind.resolve(Util.str(c, "id") + ".json");
                    if (Files.exists(file)) orders.add(Util.num(Util.map(pixelstudios.util.Json.parse(Text.read(file))), "order"));
                }
                for (int i = 1; i < orders.size(); i++) check(orders.get(i - 1) < orders.get(i), kind + ": the cards are in the order of their numbers", orders);
            }
        }
    }

    /** What's wrong is named and left out; the rest loads. */
    static void badEntries() throws IOException {
        Path dir = Files.createTempDirectory("cards"), kind = Files.createDirectories(dir.resolve("catalog/movements"));
        Files.writeString(kind.resolve("good.json"), "{\"id\": \"good\", \"order\": 20, \"name\": \"Good\"}");
        Files.writeString(kind.resolve("first.json"), "{\"id\": \"first\", \"order\": 10, \"name\": \"First\"}");
        Files.writeString(kind.resolve("other-name.json"), "{\"id\": \"not-its-name\", \"name\": \"Wrong\"}");
        Files.writeString(kind.resolve("broken.json"), "{\"id\": \"broken\",");
        Files.writeString(kind.resolve("no-id.json"), "{\"name\": \"No id\"}");
        Files.writeString(kind.resolve("set.json"), "{\"cards\": [{\"id\": \"good\", \"name\": \"Twice\"}, {\"id\": \"in-a-set\", \"name\": \"In a set\"}]}");
        Files.writeString(dir.resolve("catalog/loose.json"), "{\"id\": \"loose\"}");
        Map<String, List<Map<String, Object>>> into = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        CardFiles.add(into, problems, new JsonConfigSource(dir, List.of(), null), ConfigSource.STUDIO);
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> c : into.getOrDefault("movements", List.of())) ids.add(Util.str(c, "id"));
        check(ids.equals(List.of("first", "good", "in-a-set")), "the good cards load, in their order, the first of a twice-used id kept", ids);
        String said = String.join(" | ", problems);
        for (String named : List.of("broken.json", "no-id.json", "not-its-name", "\"good\" is there twice", "loose.json"))
            check(said.contains(named), "a bad entry is named: " + named, said);
        check(problems.size() == 5, "five bad entries, each named once", problems);
    }

    /** An add-on's cards come from its own folder: with the add-on's folder gone, its cards are gone and the studio's stay. */
    static void addOnGoesWithIt(Path root) throws IOException {
        Path none = Files.createTempDirectory("no-addons");
        JsonConfigSource src = new JsonConfigSource(root.resolve("src/main/resources/configs"), List.of(), none);
        Map<String, List<Map<String, Object>>> into = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        CardFiles.add(into, problems, src, ConfigSource.STUDIO);
        CardFiles.add(into, problems, src, "3d player");
        CardFiles.add(into, problems, src, "voice studio");
        check(problems.isEmpty() && into.get("movements").size() == 26 && into.get("aspects").size() == 21, "only the studio's own cards", into.get("movements").size());
        check(!into.containsKey("equalisers") && !into.containsKey("voice-tuning"), "no add-on's cards without it", into.keySet());
        for (Map<String, Object> m : into.get("movements")) check(!Util.str(m, "id").startsWith("3d-"), "no 3D movement without the 3D player", m.get("id"));
    }

    /** The lists these files replaced aren't written in code again. */
    static void notInCodeAgain(Path root) throws IOException {
        for (String gone : List.of("src/main/java/pixelstudios/catalog/BuiltinMovements.java", "user-additional-features/3d player/server/movements/Player3dMovements.java",
                "user-additional-features/3d player/server/movements/Player3dPoses.java"))
            check(!Files.exists(root.resolve(gone)), "no longer in code: " + gone);
        Map<String, String> never = Map.of(
                "src/main/java/pixelstudios/catalog/Poses.java", "BUILTIN =",
                "src/main/java/pixelstudios/catalog/Aspects.java", "BUILTIN =",
                "src/main/java/pixelstudios/catalog/Deliveries.java", "READY =",
                "user-additional-features/voice studio/server/api/Equalisers.java", "READY =",
                "user-additional-features/voice studio/page/studio/open.js", "const VS_PRESETS = [",
                "user-additional-features/cover maker/server/service/BuiltinCovers.java", "List.of(Util.obj(");
        for (Map.Entry<String, String> n : never.entrySet())
            check(!Text.read(root.resolve(n.getKey())).contains(n.getValue()), n.getKey() + ": its built-in cards are files now (configs/catalog/), not code");
    }
}
