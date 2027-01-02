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
    private final Map<String, String> logos = new LinkedHashMap<>();   // (2027-01-02) a built-in site id → its "logo" name
    private final Map<Path, List<Provider>> providers = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> lists = new LinkedHashMap<>();
    private final Map<String, List<Map<String, Object>>> cards = new LinkedHashMap<>();   // (2027-01-02) the built-in Catalog cards by kind (CardFiles)
    private final List<String> cardProblems = new ArrayList<>();
    private ConfigSource source;

    /** shipped: the studio's configs folder. overrides: the folders over it, the strongest last. */
    static ConfigRegistry load(Path shipped, List<Path> overrides) {
        if (!Files.isRegularFile(shipped.resolve(AddressConfigReader.SERVER)))
            throw new ConfigException("Missing " + shipped.resolve(AddressConfigReader.SERVER));
        return load(new JsonConfigSource(shipped, overrides, AddOnFolders.dir()));
    }

    /** (2027-01-01) Everything from a source of config entries: the JSON files, or a stand-in in the tests. */
    static ConfigRegistry load(ConfigSource src) {
        ConfigRegistry r = new ConfigRegistry();
        r.source = src;
        String core = ConfigSource.STUDIO;
        r.values.putAll(AddressConfigReader.server(src, core));
        r.values.putAll(AddressConfigReader.addresses(src, core));
        r.addSites(src, core);
        r.addLists(src, core, "");
        CardFiles.add(r.cards, r.cardProblems, src, core);
        AddOnFolders.use(AddressConfigReader.addOns(src, core, System.getenv()));   // before any add-on folder is read: one turned off here is as if missing
        AddOnFolders.useFlags(FeatureFlags.read(src, Config.ud()));   // (2026-12-21) and the feature flags: features/feature-flags.json, the person's switches
        for (Path folder : AddOnFolders.folders()) {
            String owner = Config.owner(folder);
            AddressConfigReader.addresses(src, owner).forEach(r.values::putIfAbsent);
            r.addSites(src, owner);
            r.providers.put(key(folder), ProviderConfigReader.read(src, owner));
            r.addLists(src, owner, owner);
            CardFiles.add(r.cards, r.cardProblems, src, owner);
        }
        CardFiles.log(r.cardProblems);
        return r;
    }

    private void addSites(ConfigSource src, String owner) {
        for (SiteConfigReader.Entry e : SiteConfigReader.read(src, owner)) {
            String id = e.site().id();
            if (sites.putIfAbsent(id, e.site().builtIn()) != null) continue;
            if (e.limits() != null) limits.put(id, e.limits());
            if (e.watermarks() != null) watermarks.put(id, e.watermarks());
            if (!e.usageNotes().isEmpty()) usageNotes.put(id, e.usageNotes());
            if (!e.logo().isEmpty()) logos.put(id, e.logo());
        }
    }

    /** (2027-01-01) The lists the page and the server share (lists/<name>.json): the studio's, then each add-on's of the same
     *  name added to it. A list field is added to (the studio's entries first), an object field gets the names it doesn't have yet,
     *  anything else keeps the studio's. Each entry an add-on adds is marked with its folder ("from"), so its code can be checked. */
    private void addLists(ConfigSource src, String owner, String from) {
        Lists.add(lists, src.all(owner, Lists.FOLDER), from, true);
    }

    private static Path key(Path folder) { return folder.toAbsolutePath().normalize(); }

    String value(String name) { return values.getOrDefault(name, ""); }
    Map<String, String> values() { return Collections.unmodifiableMap(values); }
    Map<String, Map<String, Object>> sites() { return sites; }
    Map<String, Object> limits() { return Collections.unmodifiableMap(limits); }
    Map<String, Object> watermarks() { return Collections.unmodifiableMap(watermarks); }
    Map<String, String> usageNotes() { return Collections.unmodifiableMap(usageNotes); }
    Map<String, String> logos() { return Collections.unmodifiableMap(logos); }
    List<Provider> providers(Path addOn) { return providers.getOrDefault(key(addOn), List.of()); }
    Map<String, Map<String, Object>> lists() { return Collections.unmodifiableMap(lists); }
    Map<String, List<Map<String, Object>>> cards() { return Collections.unmodifiableMap(cards); }
    ConfigSource source() { return source; }
}
