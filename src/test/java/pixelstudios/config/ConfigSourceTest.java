package pixelstudios.config;

import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-02): the config registry reads only through its source, so the JSON files and entries kept in memory
 *  give the same registry; the readers that fall back to their defaults still do. */
public final class ConfigSourceTest {
    private ConfigSourceTest() {}

    public static void run() {
        sameRegistry();
        memoryOnly();
        fallsBack();
        names();
        listFolders();
    }

    /** (2027-01-02) A list can be a folder of files, joined in path order; an old single file beside the folder is left out. */
    static void listFolders() {
        eq(Lists.listOf("lists/warnings"), "warnings");
        eq(Lists.listOf("lists/warnings/1-scenes"), "warnings");
        MemoryConfigSource m = new MemoryConfigSource();
        m.put(ConfigSource.STUDIO, "lists/t/2-b", Map.of("items", List.of("b")));
        m.put(ConfigSource.STUDIO, "lists/t/1-a", Map.of("items", List.of("a"), "about", "first"));
        m.put(ConfigSource.STUDIO, "lists/u", Map.of("items", List.of("u")));
        Map<String, Map<String, Object>> got = new java.util.LinkedHashMap<>();
        Lists.add(got, m.all(ConfigSource.STUDIO, Lists.FOLDER), "", true);
        eq(got.get("t").get("items"), List.of("a", "b"));
        eq(got.get("t").get("about"), "first");
        eq(got.get("u").get("items"), List.of("u"));
        m.put(ConfigSource.STUDIO, "lists/t", Map.of("items", List.of("old")));
        got.clear();
        Lists.add(got, m.all(ConfigSource.STUDIO, Lists.FOLDER), "", true);
        eq(got.get("t").get("items"), List.of("a", "b"), "an old lists/t.json beside lists/t/ was read");
        // the shipped warnings: one list from the folder, the same entries as the one file had
        Map<String, Object> w = Lists.readCore(shipped()).get("warnings");
        check(w != null && Util.maps(w.get("warnings")).size() >= 37 && !Util.maps(w.get("groups")).isEmpty(), "the warnings folder wasn't read as one list", w == null ? null : w.keySet());
    }

    private static Path shipped() { return Config.app().resolve("src/main/resources/configs"); }

    private static List<String> owners() {
        List<String> out = new ArrayList<>(List.of(ConfigSource.STUDIO));
        for (Path f : AddOnFolders.folders()) out.add(Config.owner(f));
        return out;
    }

    /** The same entries from the files and from memory load the same registry. */
    static void sameRegistry() {
        AddOnSwitches sw = AddOnFolders.switches();
        FeatureFlags ff = AddOnFolders.flags();
        try {
            JsonConfigSource files = new JsonConfigSource(shipped(), List.of(), AddOnFolders.dir());
            ConfigRegistry a = ConfigRegistry.load(files);
            ConfigRegistry b = ConfigRegistry.load(MemoryConfigSource.copyOf(files, owners()));
            check(!a.sites().isEmpty() && !a.lists().isEmpty(), "the files gave no sites or lists");
            eq(b.values(), a.values());
            eq(b.sites(), a.sites());
            eq(b.limits(), a.limits());
            eq(b.watermarks(), a.watermarks());
            eq(b.usageNotes(), a.usageNotes());
            eq(b.lists(), a.lists());
            for (Path f : AddOnFolders.folders()) eq(b.providers(f), a.providers(f), f);
        } finally {
            AddOnFolders.use(sw);
            AddOnFolders.useFlags(ff);
        }
    }

    /** An entry only in memory counts: no file is needed. */
    static void memoryOnly() {
        AddOnSwitches sw = AddOnFolders.switches();
        FeatureFlags ff = AddOnFolders.flags();
        try {
            JsonConfigSource files = new JsonConfigSource(shipped(), List.of(), AddOnFolders.dir());
            MemoryConfigSource m = MemoryConfigSource.copyOf(files, List.of(ConfigSource.STUDIO));
            m.put(ConfigSource.STUDIO, "lists/a-test-list", Map.of("a_test_list", List.of("one")));
            check(ConfigRegistry.load(m).lists().containsKey("a-test-list"), "an entry only in memory was left out");
        } finally {
            AddOnFolders.use(sw);
            AddOnFolders.useFlags(ff);
        }
    }

    /** Config.map: a missing entry gives the default; the shipped render options read as before. */
    static void fallsBack() {
        Map<String, Object> d = new java.util.LinkedHashMap<>();
        check(Config.map(ConfigSource.STUDIO, "options/no-such-file", d) == d, "a missing entry didn't give the default");
        check(Config.map(ConfigSource.STUDIO, "options/render-options", d).size() > 1, "the render options weren't read");
    }

    /** An entry's id is the last part of its name. */
    static void names() {
        eq(new ConfigEntry("sites/video/kling", Map.of(), "x").id(), "kling");
        eq(new ConfigEntry("memory", Map.of(), "x").id(), "memory");
        eq(ConfigKinds.seen("lists/warnings"), ConfigKinds.Seen.PAGE);
        eq(ConfigKinds.seen("server/server"), ConfigKinds.Seen.SERVER);
    }
}
