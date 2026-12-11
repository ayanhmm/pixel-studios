package pixelstudios.addons.openapis.commons;

import pixelstudios.config.Config;

/** Wikimedia Commons' lines in addresses.json. Empty when its line is missing. */
public final class CommonsSettings {
    private CommonsSettings() {}

    /** Its API, with no slash at the end. */
    public static String api() { return base("commonsApi"); }

    /** Its pictures on the website. */
    public static String site() { return Config.get("commonsSite"); }

    /** Its videos on the website. */
    public static String videosSite() { return Config.get("commonsVideosSite"); }

    /** Wikidata's API, with no slash at the end. */
    public static String wikidataApi() { return base("wikidataApi"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
