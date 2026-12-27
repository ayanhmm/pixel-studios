package pixelstudios.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads providers.json: the AI providers an add-on offers, a list in the order they are shown. */
final class ProviderConfigReader {
    private ProviderConfigReader() {}

    /** The folder's providers; none when it has no such file. */
    static List<Provider> read(ConfigFolder folder) {
        Path file = folder.file("providers.json");
        if (file == null) return List.of();
        String where = ConfigFolder.name(file);
        if (!(ConfigFolder.read(file) instanceof List<?> list)) throw new ConfigException(where + " must be a JSON list [ … ]");
        List<Provider> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            ConfigObject o = ConfigObject.of(list.get(i), where + " (provider " + (i + 1) + ")");
            o.only(List.of("name", "style", "url", "plan", "keysAt", "usageNotes"));
            out.add(new Provider(o.required("name"), o.required("style"), o.required("url"), o.text("plan"), o.text("keysAt"), String.join("\n", o.texts("usageNotes"))));
        }
        return List.copyOf(out);
    }
}
