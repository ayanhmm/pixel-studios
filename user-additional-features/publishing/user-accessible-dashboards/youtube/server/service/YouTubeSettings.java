package pixelstudios.addons.publishing.youtube.service;

import pixelstudios.config.Config;

/** The YouTube add-on's addresses.json: Google's and YouTube's addresses. Empty when its line is missing. */
public final class YouTubeSettings {
    private YouTubeSettings() {}

    /** Where a video is uploaded. */
    public static String uploadUrl() { return Config.get("youtubeUpload"); }

    /** Where a thumbnail is sent. */
    public static String thumbnailUrl() { return Config.get("youtubeThumbnail"); }

    /** A Short's public page, with a place for its id. */
    public static String shortsPage() { return Config.get("youtubeShortsUrl"); }

    /** A video's public page, with a place for its id. */
    public static String watchPage() { return Config.get("youtubeWatchUrl"); }

    /** What signing in asks permission for. */
    public static String scopes() { return Config.get("youtubeScopes"); }

    /** The sign-in page. */
    public static String authUrl() { return Config.get("googleAuth"); }

    /** Where a sign-in is exchanged for tokens. */
    public static String tokenUrl() { return Config.get("googleToken"); }

    /** YouTube's API, with no slash at the end. */
    public static String api() { return base("youtubeApi"); }

    /** Where access is given back. */
    public static String revokeUrl() { return Config.get("googleRevoke"); }

    private static String base(String key) { return Config.get(key).replaceAll("/+$", ""); }
}
