package pixelstudios.addons.publishing.instagram.service;

import pixelstudios.config.Config;

/** The Instagram add-on's addresses.json: the Graph API's addresses. Empty when its line is missing. */
public final class InstagramSettings {
    private InstagramSettings() {}

    /** The Graph API, with no slash at the end. */
    public static String graph() { return base("graphApi"); }

    /** The version of it asked for. */
    public static String version() { return Config.get("graphVersion"); }

    /** Where a video file is uploaded, with no slash at the end. */
    public static String upload() { return base("graphUpload"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
