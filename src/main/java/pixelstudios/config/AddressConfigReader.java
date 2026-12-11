package pixelstudios.config;

import pixelstudios.util.Keys;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads the name → value settings: server/server.json (host, port) and addresses.json (outside addresses). */
final class AddressConfigReader {
    private AddressConfigReader() {}

    static final String SERVER = "server/server.json", ADDRESSES = "addresses.json";

    /** The host and port; the file must be there. */
    static Map<String, String> server(ConfigFolder folder) {
        Path file = folder.file(SERVER);
        if (file == null) return Map.of();
        ConfigObject o = ConfigObject.of(ConfigFolder.read(file), ConfigFolder.name(file));
        o.only(java.util.List.of("host", "port"));
        Map<String, String> out = new LinkedHashMap<>();
        if (o.has("host")) out.put(Keys.HOST, o.text("host"));
        if (o.has("port")) {
            long port = o.number("port", 0);
            if (port < 1 || port > 65535) throw o.bad("port", "must be a number from 1 to 65535");
            out.put(Keys.PORT, String.valueOf(port));
        }
        return out;
    }

    /** The folder's addresses.json, {name: value}; empty when it has none. */
    static Map<String, String> addresses(ConfigFolder folder) {
        Path file = folder.file(ADDRESSES);
        if (file == null) return Map.of();
        ConfigObject o = ConfigObject.of(ConfigFolder.read(file), ConfigFolder.name(file));
        Map<String, String> out = new LinkedHashMap<>();
        for (String name : o.map().keySet()) out.put(name, o.text(name));
        return out;
    }
}
