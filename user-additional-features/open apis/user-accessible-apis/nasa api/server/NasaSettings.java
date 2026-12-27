package pixelstudios.addons.openapis.nasa;

import pixelstudios.config.Config;

/** The NASA library's lines in addresses.json. Empty when its line is missing. */
public final class NasaSettings {
    private NasaSettings() {}

    /** Its API, with no slash at the end. */
    public static String api() { return base("nasaApi"); }

    /** The one server its files are downloaded from, with no slash at the end. */
    public static String files() { return base("nasaFiles"); }

    /** Its website, with no slash at the end. */
    public static String site() { return base("nasaSite"); }

    /** NASA's own page on how its pictures and videos may be used. */
    public static String guidelines() { return Config.get("nasaGuidelines"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
