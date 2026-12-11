package pixelstudios.addons.openapis.lottiefiles.animations;

import pixelstudios.config.Config;

/** LottieFiles' lines in addresses.json. Empty when its line is missing. */
public final class LottieSettings {
    private LottieSettings() {}

    /** Its API, with no slash at the end. */
    public static String api() { return base("lottieApi"); }

    /** Its website. */
    public static String site() { return Config.get("lottieSite"); }

    /** The licence its free animations are under. */
    public static String licenceUrl() { return Config.get("lottieLicence"); }

    /** The servers its files may come from, separated by spaces. */
    public static String fileHosts() { return Config.get("lottieFileHosts"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
