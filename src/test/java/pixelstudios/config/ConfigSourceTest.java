package pixelstudios.config;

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
