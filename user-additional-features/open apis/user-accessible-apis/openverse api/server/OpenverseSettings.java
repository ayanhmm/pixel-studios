package pixelstudios.addons.openapis.openverse;

import pixelstudios.config.Config;

/** Openverse's addresses (addresses.json). Empty when its line is missing. */
public final class OpenverseSettings {
    private OpenverseSettings() {}

    /** Its API, with no slash at the end. */
    public static String api() { return base("openverseApi"); }

    /** Its website. */
    public static String site() { return Config.get("openverseSite"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
