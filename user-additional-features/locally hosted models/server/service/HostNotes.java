package pixelstudios.addons.localmodels.service;

import pixelstudios.addons.AddOns;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a model's pixel-host.json says of it: its built-in usage notes ("usage_notes", a list of lines), what a voice model
 * acts itself ("acting") and its own settings. Read from its folder, else from the host of the same folder name that comes
 * with the app, so a model set up before these existed has them too. (2026-12-30) A model whose program runs from the app
 * ({hosts}/&lt;name&gt;/ in its start command) is described by the app's own file, which goes with that program.
 */
public final class HostNotes {
    private HostNotes() {}

    static final String FILE = "pixel-host.json";
    private static final Pattern IN_APP = Pattern.compile("\\{hosts}/([\\w.-]+)/");

    /** The app's own host an entry's (or a pixel-host.json's) start command runs, or null when it runs its folder's. */
    static Path appHost(Map<String, Object> m) {
        Matcher in = IN_APP.matcher(Util.str(m, Keys.START));
        return in.find() && AddOns.folder("locally-hosted-models") != null ? LocalModels.hosts().resolve(in.group(1)) : null;
    }

    /** The pixel-host.json to add the model in this folder from: the app's, when its program runs from the app; else the folder's own. */
    static Map<String, Object> toAdd(Path folder) {
        Map<String, Object> app = folder.getFileName() == null || AddOns.folder("locally-hosted-models") == null ? null : json(LocalModels.hosts().resolve(folder.getFileName().toString()));
        return app != null && appHost(app) != null ? app : json(folder);
    }

    /** An entry's pixel-host.json (empty when there is none). */
    static Map<String, Object> description(Map<String, Object> e) {
        Path app = appHost(e), folder = LocalModels.folderOf(Util.str(e, Keys.FOLDER));
        Map<String, Object> m = json(app != null ? app : folder);
        return m == null ? Map.of() : m;
    }

    static String builtIn(Map<String, Object> e) {
        String own = notes(description(e));
        return own.isEmpty() ? notes(sameName(e)) : own;
    }

    /** (2026-12-29) What a voice model does itself, put on the entry as it's handed out; never saved with it. Nothing when it has none. */
    public static void addActing(Map<String, Object> e) {
        Object a = description(e).get(Keys.ACTING);
        if (!(a instanceof Map<?, ?>)) a = sameName(e).get(Keys.ACTING);
        if (a instanceof Map<?, ?> m) e.put(Keys.ACTING, Util.map(m)); else e.remove(Keys.ACTING);
    }

    /** (2027-01-01) The logo of the model, or of who makes it, as the page asks for it: the add-on's logos/&lt;logo&gt;.png its
     *  pixel-host.json names ("logo"), or "" when it names none or there is no such picture. */
    static String logo(Map<String, Object> e) {
        String own = logoFile(description(e));
        return own.isEmpty() ? logoFile(sameName(e)) : own;
    }

    static String logoFile(Map<String, Object> m) {
        String name = Util.str(m, "logo");
        return name.matches("[a-z0-9-]+") ? AddOns.logo(name) : "";
    }

    private static Map<String, Object> sameName(Map<String, Object> e) {
        Path folder = LocalModels.folderOf(Util.str(e, Keys.FOLDER));
        if (folder == null || folder.getFileName() == null || AddOns.folder("locally-hosted-models") == null) return Map.of();
        Map<String, Object> m = json(LocalModels.hosts().resolve(folder.getFileName().toString()));
        return m == null ? Map.of() : m;
    }

    private static volatile Map<String, List<String>> offered;

    /** (2027-01-02) The short names of the models that come with the app for a role, read once: the first word of each one's name. */
    public static List<String> offered(String role) {
        if (offered == null) offered = AddOns.folder("locally-hosted-models") == null ? Map.of() : offered(LocalModels.hosts());
        return offered.getOrDefault(role, List.of());
    }

    /** By role: the short names of the hosts in this folder (each subfolder's pixel-host.json), by folder name, each once. */
    public static Map<String, List<String>> offered(Path hosts) {
        Map<String, java.util.LinkedHashSet<String>> by = new java.util.LinkedHashMap<>();
        try (java.util.stream.Stream<Path> s = Files.list(hosts)) {
            for (Path d : s.sorted().toList()) {
                Map<String, Object> m = json(d);
                String name = m == null ? "" : Util.str(m, Keys.NAME).strip().split("[ ,(]", 2)[0];
                if (!name.isEmpty()) by.computeIfAbsent(Util.str(m, "role"), k -> new java.util.LinkedHashSet<>()).add(name);
            }
        } catch (java.io.IOException | java.io.UncheckedIOException e) { return Map.of(); }
        Map<String, List<String>> out = new java.util.LinkedHashMap<>();
        by.forEach((k, v) -> out.put(k, List.copyOf(v)));
        return out;
    }

    private static Map<String, Object> json(Path folder) {
        return folder != null && Files.isRegularFile(folder.resolve(FILE)) ? StoreFiles.readJson(folder.resolve(FILE)) : null;
    }

    private static String notes(Map<String, Object> m) {
        List<Object> lines = Util.list(m.get("usage_notes"));
        return (lines.isEmpty() ? Util.str(m, "usage_notes") : String.join("\n", lines.stream().map(String::valueOf).toList())).strip();
    }
}
