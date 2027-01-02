package pixelstudios.config;

import pixelstudios.catalog.SourceList;
import pixelstudios.catalog.Sources;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-02, the owner: "each library's own config holds its id, name, other names it was saved under, the tag its
 * items get… adding a library must need only its own folder… prove it with a made-up library in a test"): sources.json and each
 * online library's own sources.json are whole; the server and the page read names and tags from them, with the same results as
 * the copies they replace (Sources.NAMES, MediaDetails.SOURCE_TAGS, ItemDetailsValidator, SOURCE_NAMES, SOURCE_GENERAL, IMG_AUTO,
 * AUD_AUTO); a made-up library's folder adds its entry with no other change; without a library's folder its items keep their source.
 */
public final class SourceListTest {
    private SourceListTest() {}

    static final Set<String> PARTS = Set.of("images", "audio", "videos");

    public static void run() throws IOException {
        Path root = TestEnvironment.ROOT;
        Set<String> ids = new HashSet<>();
        int libraries = 0;
        for (Path f : files(root)) {
            boolean core = f.startsWith(root.resolve("src"));
            Map<String, Object> m = Util.map(Json.parse(Files.readString(f)));
            List<Map<String, Object>> all = Util.maps(m.get(SourceList.LIST));
            check(!all.isEmpty(), f + " has no sources");
            for (Map<String, Object> s : all) {
                String id = Util.str(s, Keys.ID), tag = Util.str(s, SourceList.TAG), at = f + ": \"" + id + "\" ";
                check(!id.isBlank() && ids.add(id), at + "needs an id that no other source has");
                check(tag.matches("[a-z0-9][a-z0-9 .-]{0,39}"), at + "needs a tag in lower case, at most 40 characters");
                check(!s.containsKey(Keys.NAME) || Util.str(s, Keys.NAME).strip().length() > 0, at + "has an empty name");
                for (Object p : Util.list(s.get(SourceList.LIBRARY_TAG_IN))) check(PARTS.contains(String.valueOf(p)), at + "library_tag_in has " + p + ", not images, audio or videos");
                check(core || !s.containsKey(SourceList.LIBRARY_TAG_IN) || !Util.list(s.get(SourceList.LIBRARY_TAG_IN)).isEmpty(), at + "has an empty library_tag_in");
                check(!core || !s.containsKey(SourceList.LIBRARY_TAG_IN), at + "is the studio's own, so it isn't a library's tag");
                for (Object a : Util.list(s.get(SourceList.ALSO))) check(ids.add(String.valueOf(a)), at + "has another name \"" + a + "\" that is a source already");
            }
            if (!core) libraries++;
        }
        check(libraries >= 6, "the online libraries' sources.json weren't found", libraries);

        // the same answers as the copies they replace (before: Sources.NAMES)
        Map<String, String> before = Map.ofEntries(
                Map.entry("commons", "wikimedia commons"), Map.entry("wikimedia", "wikimedia commons"), Map.entry("wikimedia commons", "wikimedia commons"),
                Map.entry("openverse", "openverse"), Map.entry("lottiefiles", "lottiefiles"), Map.entry("lottie", "lottiefiles"),
                Map.entry("upload", "uploaded"), Map.entry("uploaded", "uploaded"), Map.entry("code", "svg code"), Map.entry("svg", "svg code"),
                Map.entry("thumbnail", "kept thumbnail"), Map.entry("3d characters", "3d characters builder"), Map.entry("3d model", "imported 3d model"),
                Map.entry("auto-pilot", "auto-pilot"), Map.entry("autopilot", "auto-pilot"), Map.entry("voice studio", "voice studio"),
                Map.entry("nasa", "nasa"), Map.entry("crema-d", "crema-d"), Map.entry("ambientcg", "ambientcg"), Map.entry("background removal", "background removal"),
                Map.entry("my camera", "my camera"));
        // the studio with its add-ons, as it starts (the unit tests' own lists are the studio's alone)
        Map<String, Object> full = ConfigRegistry.load(new JsonConfigSource(Config.app().resolve("src/main/resources/configs"), List.of(), AddOnFolders.dir())).lists().get(SourceList.LIST);
        Map<String, String> general = SourceList.general(full);
        before.forEach((raw, tag) -> eq(general.getOrDefault(raw, raw), tag, "the source " + raw));
        eq(Sources.canonical("  Upload:  cat.jpg "), "uploaded");
        check(SourceList.libraryTags(full).equals(Set.of("wikimedia commons", "openverse", "nasa", "lottiefiles")), "the libraries' tags (ItemDetailsValidator's copy)", SourceList.libraryTags(full));
        check(SourceList.olderSaveTags(full).equals(Map.of("commons", "wikimedia commons", "openverse", "openverse", "lottiefiles", "lottiefiles")), "MediaDetails.SOURCE_TAGS", SourceList.olderSaveTags(full));
        // the page's names (before: SOURCE_NAMES in dialogs/edit-item.js), by the saved source
        Map<String, String> names = new LinkedHashMap<>();
        for (Map<String, Object> s : Util.maps(full.get(SourceList.LIST))) if (s.containsKey(Keys.NAME)) names.put(Util.str(s, Keys.ID), Util.str(s, Keys.NAME));
        check(Map.ofEntries(Map.entry("commons", "Wikimedia Commons"), Map.entry("openverse", "Openverse"), Map.entry("crema-d", "CREMA-D"), Map.entry("nasa", "NASA"),
                Map.entry("lottiefiles", "LottieFiles"), Map.entry("upload", "Uploaded"), Map.entry("code", "SVG code"), Map.entry("thumbnail", "Kept thumbnail"),
                Map.entry("background removal", "Background removal"), Map.entry("3d characters", "3D characters builder"), Map.entry("3d model", "Imported 3D model"),
                Map.entry("voice studio", "Voice studio")).equals(names), "the names the page shows", names);

        // the page reads the list and keeps no copy of it
        for (String js : List.of("static/js/catalog/accuracy.js", "static/js/dialogs/edit-item.js"))
            check(!Text.read(root.resolve(js)).contains("_GENERAL = {") && !Text.read(root.resolve(js)).contains("SOURCE_NAMES = {"), js + " has its own list of sources again");
        check(Text.read(root.resolve("static/js/catalog/tags-and-pages.js")).contains("libraryTags(\"images\")")
                && Text.read(root.resolve("static/js/catalog/tags-and-pages.js")).contains("libraryTags(\"videos\")")
                && Text.read(root.resolve("static/js/catalog/audios.js")).contains("libraryTags(\"audio\")"), "the page's automatic tags don't read the libraries' tags");

        madeUpLibrary();
    }

    /** A made-up library's folder adds its source with nothing else changed; without its folder, its items keep their source. */
    static void madeUpLibrary() {
        Map<String, Object> core = Lists.readCore(Config.app().resolve("src/main/resources/configs")).get(SourceList.LIST);
        check(core != null, "the studio's sources.json wasn't read");
        MemoryConfigSource m = new MemoryConfigSource();
        String owner = "open apis/user-accessible-apis/made-up api";
        m.put(owner, "lists/sources", Map.of(SourceList.LIST, List.of(Map.of(Keys.ID, "madeup", Keys.NAME, "Made Up", SourceList.TAG, "made up library",
                SourceList.ALSO, List.of("made-up"), SourceList.LIBRARY_TAG_IN, List.of("images")))));
        Map<String, Map<String, Object>> lists = new LinkedHashMap<>();
        lists.put(SourceList.LIST, new LinkedHashMap<>(core));
        Lists.add(lists, m.all(owner, Lists.FOLDER), owner, true);
        Map<String, Object> joined = lists.get(SourceList.LIST);
        eq(SourceList.general(joined).get("madeup"), "made up library");
        eq(SourceList.general(joined).get("made-up"), "made up library");
        check(SourceList.libraryTags(joined).contains("made up library"), "the made-up library's tag isn't a library tag");
        check(Util.maps(joined.get(SourceList.LIST)).stream().anyMatch(s -> owner.equals(Util.str(s, Lists.FROM))), "its entry isn't marked as the library's");
        // the studio's own list alone (as when the libraries' folders are taken away): an item saved from one keeps its source as saved
        check(SourceList.general(core).get("openverse") == null && SourceList.libraryTags(core).isEmpty(), "the studio's own list names a library");
        check(SourceList.general(core).containsKey("upload"), "the studio's own sources are missing");
    }

    private static List<Path> files(Path root) throws IOException {
        List<Path> out = new java.util.ArrayList<>(List.of(root.resolve("src/main/resources/configs/lists/sources.json")));
        try (Stream<Path> s = Files.walk(root.resolve("user-additional-features"))) {
            s.filter(p -> p.endsWith(Path.of("resources/configs/lists/sources.json"))).sorted().forEach(out::add);
        }
        return out;
    }
}
