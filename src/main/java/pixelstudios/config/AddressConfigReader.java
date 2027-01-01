package pixelstudios.config;

import pixelstudios.util.Keys;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads the name → value settings: server/server.json (host, port; its "addons" on/off is read apart) and addresses.json (outside addresses). */
final class AddressConfigReader {
    private AddressConfigReader() {}

    static final String SERVER = "server/server.json", ADDRESSES = "addresses";

    /* The host, the port and the request limits; the file must be there. */
    /** server.json's log level, as {@link Config#logLevel()} gives it. */
    static final String LOG_LEVEL = "log_level";

    static Map<String, String> server(ConfigSource src, String owner) {
        ConfigEntry e = src.one(owner, serverName()).orElse(null);
        if (e == null) return Map.of();
        ConfigObject o = ConfigObject.of(e.value(), e.from());
        o.only(java.util.List.of("host", "port", "requestsPerMinute", "heavyRequestsPerMinute", "maxBodyBytes", "maxUploadBytes", "addons", "log_level"));
        Map<String, String> limits = new LinkedHashMap<>();
        // (review 2026-12-23) maxBodyBytes / maxUploadBytes: how much a request may send (0 = no limit), checked the same way
        for (String name : java.util.List.of("requestsPerMinute", "heavyRequestsPerMinute", "maxBodyBytes", "maxUploadBytes"))
            if (o.has(name)) {
                long most = o.number(name, 0);
                if (most < 0) throw o.bad(name, "must be 0 (no limit) or more");
                limits.put(name, String.valueOf(most));
            }
        Map<String, String> out = new LinkedHashMap<>(limits);
        if (o.has("host")) out.put(Keys.HOST, o.text("host"));
        if (o.has("port")) {
            long port = o.number("port", 0);
            if (port < 1 || port > 65535) throw o.bad("port", "must be a number from 1 to 65535");
            out.put(Keys.PORT, String.valueOf(port));
        }
        if (o.has("log_level")) {   // (2026-12-17) how much the log keeps: debug, info, warn or error
            String level = o.text("log_level").strip().toLowerCase(java.util.Locale.ROOT);
            if (!java.util.List.of("debug", "info", "warn", "error").contains(level)) throw o.bad("log_level", "must be debug, info, warn or error");
            out.put(LOG_LEVEL, level);
        }
        return out;
    }

    /** server.json's "addons" {allow, deny} (2026-12-16) over the environment's PIXEL_STUDIOS_ADDONS_ALLOW / _DENY. */
    static AddOnSwitches addOns(ConfigSource src, String owner, Map<String, String> env) {
        ConfigEntry e = src.one(owner, serverName()).orElse(null);
        ConfigObject o = e == null ? null : ConfigObject.of(e.value(), e.from());
        return AddOnSwitches.read(o == null ? null : o.object("addons"), env);
    }

    /** The folder's addresses.json, {name: value}; empty when it has none. */
    static Map<String, String> addresses(ConfigSource src, String owner) {
        ConfigEntry e = src.one(owner, ADDRESSES).orElse(null);
        if (e == null) return Map.of();
        ConfigObject o = ConfigObject.of(e.value(), e.from());
        Map<String, String> out = new LinkedHashMap<>();
        for (String name : o.map().keySet()) out.put(name, o.text(name));
        return out;
    }

    /** server.json's name as an entry (without ".json"). */
    static String serverName() { return SERVER.substring(0, SERVER.length() - ".json".length()); }
}
