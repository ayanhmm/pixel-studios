package pixelstudios.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything in the config files, read once at start: the studio's own (src/main/resources/configs/), then each
 * add-on's (&lt;add-on&gt;/resources/configs/) in folder order. The studio's wins over an add-on's for the same name or
 * site id, and an earlier add-on over a later one. Over each shipped folder lie the user's overrides
 * (user-data/configs/, an add-on's in user-data/configs/addons/&lt;its path&gt;/), and over those the tests'
 * (PIXEL_STUDIOS_CONFIGS).
 */
final class ConfigRegistry {
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> sites = new LinkedHashMap<>();
    private final Map<String, Object> limits = new LinkedHashMap<>(), watermarks = new LinkedHashMap<>();
    private final Map<String, String> usageNotes = new LinkedHashMap<>();
    private final Map<Path, List<Provider>> providers = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> lists = new LinkedHashMap<>();

    /** shipped: the studio's configs folder. overrides: the folders over it, the strongest last. */
    static ConfigRegistry load(Path shipped, List<Path> overrides) {
        if (!Files.isRegularFile(shipped.resolve(AddressConfigReader.SERVER)))
            throw new ConfigException("Missing " + shipped.resolve(AddressConfigReader.SERVER));
        ConfigRegistry r = new ConfigRegistry();
        ConfigFolder core = new ConfigFolder(layers(shipped, overrides, null));
        r.values.putAll(AddressConfigReader.server(core));
        r.values.putAll(AddressConfigReader.addresses(core));
        r.addSites(core);
        r.addLists(core, "");
        AddOnFolders.use(AddressConfigReader.addOns(core, System.getenv()));   // before any add-on folder is read: one turned off here is as if missing
        AddOnFolders.useFlags(FeatureFlags.read(core, Config.ud()));   // (2026-12-21) and the feature flags: features/feature-flags.json, the person's switches
        Path addOns = AddOnFolders.dir();
        for (Path folder : AddOnFolders.folders()) {
            ConfigFolder f = new ConfigFolder(layers(folder.resolve("resources").resolve("configs"), overrides, addOns.relativize(folder)));
            AddressConfigReader.addresses(f).forEach(r.values::putIfAbsent);
            r.addSites(f);
            r.providers.put(key(folder), ProviderConfigReader.read(f));
            r.addLists(f, addOns.relativize(folder).toString().replace('\\', '/'));
        }
        return r;
    }

    private static List<Path> layers(Path shipped, List<Path> overrides, Path addOn) {
        List<Path> out = new ArrayList<>(List.of(shipped));
        for (Path o : overrides) out.add(addOn == null ? o : o.resolve("addons").resolve(addOn));
        return out;
    }

    private void addSites(ConfigFolder folder) {
        for (SiteConfigReader.Entry e : SiteConfigReader.read(folder)) {
            String id = e.site().id();
            if (sites.putIfAbsent(id, e.site().builtIn()) != null) continue;
            if (e.limits() != null) limits.put(id, e.limits());
            if (e.watermarks() != null) watermarks.put(id, e.watermarks());
            if (!e.usageNotes().isEmpty()) usageNotes.put(id, e.usageNotes());
        }
    }

    /** (2027-01-01) The lists the page and the server share (lists/<name>.json): the studio's, then each add-on's of the same
     *  name added to it. A list field is added to (the studio's entries first), an object field gets the names it doesn't have yet,
     *  anything else keeps the studio's. Each entry an add-on adds is marked with its folder ("from"), so its code can be checked. */
    private void addLists(ConfigFolder folder, String from) {
        for (Map.Entry<String, Path> e : folder.files(Lists.FOLDER).entrySet()) {
            String name = e.getKey().substring(Lists.FOLDER.length() + 1, e.getKey().length() - ".json".length());
            Object v = ConfigFolder.read(e.getValue());
            if (!(v instanceof Map<?, ?> m)) throw new ConfigException(ConfigFolder.name(e.getValue()) + " must be a JSON object of lists.");
            lists.computeIfAbsent(name, k -> new LinkedHashMap<>());
            Lists.merge(lists.get(name), m, from);
        }
    }

    private static Path key(Path folder) { return folder.toAbsolutePath().normalize(); }

    String value(String name) { return values.getOrDefault(name, ""); }
    Map<String, Map<String, Object>> sites() { return sites; }
    Map<String, Object> limits() { return Collections.unmodifiableMap(limits); }
    Map<String, Object> watermarks() { return Collections.unmodifiableMap(watermarks); }
    Map<String, String> usageNotes() { return Collections.unmodifiableMap(usageNotes); }
    List<Provider> providers(Path addOn) { return providers.getOrDefault(key(addOn), List.of()); }
    Map<String, Map<String, Object>> lists() { return Collections.unmodifiableMap(lists); }
}
