package pixelstudios.config;

import java.util.Map;

/**
 * (2027-01-02) Which config entries the page may see: each is marked {@link Seen#PAGE} or {@link Seen#SERVER} here, by its
 * name or a folder it is in (the longest match wins); anything not listed is SERVER. Today it is a label with one test
 * (the security group: nothing marked SERVER is in /api/state). User roles can be added here once there is a sign-in.
 * Keys and passwords never go through the config source at all (user-data/keys/).
 */
public final class ConfigKinds {
    private ConfigKinds() {}

    public enum Seen { PAGE, SERVER }

    private static final Map<String, Seen> SEEN = Map.of(
            "lists", Seen.PAGE,                    // GET /lists.js (window.LISTS)
            "providers", Seen.PAGE,                // Auto-pilot's providers: names and where to get a key, in Site Settings
            "request-formats", Seen.PAGE,          // Online models: the formats and example addresses on "Any other online model"
            "options/render-options", Seen.PAGE,   // /api/state render_options
            "sites", Seen.PAGE,                    // /api/state sites: names, plans, domains, limits
            "features", Seen.PAGE);                // /api/state config.features

    /** How an entry is seen, by its name ("options/render-options", "sites/video/kling"). */
    public static Seen seen(String name) {
        String n = name == null ? "" : name;
        while (true) {
            Seen s = SEEN.get(n);
            if (s != null) return s;
            int cut = n.lastIndexOf('/');
            if (cut < 0) return Seen.SERVER;
            n = n.substring(0, cut);
        }
    }
}
