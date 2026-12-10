package pixelstudios.addons.publishing.youtube.validation;

/** Whether a Google OAuth client ID can be one. */
public final class YouTubeClientValidator {
    private YouTubeClientValidator() {}

    /** Why not, or null. */
    public static String idError(String clientId) {
        return clientId.endsWith(".apps.googleusercontent.com") ? null
                : "That doesn't look like a Google OAuth client ID (it ends in .apps.googleusercontent.com).";
    }
}
