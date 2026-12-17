package pixelstudios.addons.publishing.youtube.web;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.youtube.service.YouTubeSignIn;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** The page Google sends the browser back to after a YouTube sign-in. */
public final class SignInPage {
    private SignInPage() {}

    /** Finishes the sign-in Google came back with (query) and says how it went. */
    public static byte[] answer(Map<String, String> q) {
        if (q.containsKey(Keys.ERROR)) return page(false, "Google said: " + q.get(Keys.ERROR) + ". Nothing was changed.");
        try {
            Map<String, Object> acc = YouTubeSignIn.finishSignIn(q.get(Keys.STATE), q.getOrDefault(PublishingKeys.CODE, ""));
            return page(true, "Signed in to the channel “" + Util.str(acc, Keys.CHANNEL_TITLE) + "”.");
        } catch (Net.PubError e) {
            return page(false, e.getMessage());
        }
    }

    private static byte[] page(boolean ok, String message) {
        String msg = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        String home = Config.siteUrl() + "dash-youtube";   // back to the studio's own address (the sign-in returns to 127.0.0.1)
        String back = ok ? "<script>setTimeout(() => location.href = '" + home + "', 1500)</script>" : "";
        return ("<!doctype html><meta charset=utf-8><title>YouTube sign-in</title>"
                + "<body style='font:15px -apple-system,sans-serif;background:#111316;color:#e8eaed;padding:40px'>"
                + "<h2 style='color:" + (ok ? "#4fbf7a" : "#e5604f") + "'>" + (ok ? "YouTube connected" : "YouTube sign-in failed") + "</h2>"
                + "<p>" + msg + "</p><p><a style='color:#6aa8ff' href='" + home + "'>Back to Pixel Studios</a></p>" + back)
                .getBytes(StandardCharsets.UTF_8);
    }
}
