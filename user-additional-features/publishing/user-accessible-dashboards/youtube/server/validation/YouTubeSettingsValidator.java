package pixelstudios.addons.publishing.youtube.validation;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** A video's and a project's YouTube settings. */
public final class YouTubeSettingsValidator {
    private YouTubeSettingsValidator() {}

    private static final List<String> PRIVACY = List.of("public", "unlisted", "private");

    /** Why a change to a video's settings can't be taken, or null. */
    public static String recordError(Map<String, Object> body) {
        return body.get(PublishingKeys.PRIVACY) != null && !PRIVACY.contains(Util.str(body, PublishingKeys.PRIVACY)) ? "privacy must be public, unlisted or private" : null;
    }

    /** Why a New/Edit project body's YouTube settings can't be used, or null. */
    public static String projectError(Map<String, Object> body) {
        return body.get(PublishingKeys.YT_PRIVACY) != null && !PRIVACY.contains(Util.str(body, PublishingKeys.YT_PRIVACY)) ? "yt_privacy must be public, unlisted or private" : null;
    }

    /** The YouTube settings of a project document into the body b, each checked; note(key, what's wrong) for one left out. */
    public static void importProject(Map<String, Object> in, Map<String, Object> b, BiConsumer<String, String> note) {
        if (in.containsKey(PublishingKeys.YT_PRIVACY)) { if (PRIVACY.contains(Util.str(in, PublishingKeys.YT_PRIVACY))) b.put(PublishingKeys.YT_PRIVACY, in.get(PublishingKeys.YT_PRIVACY)); else note.accept("yt_privacy", "yt_privacy must be public, unlisted or private: left out."); }
        if (in.containsKey(PublishingKeys.YT_CATEGORY)) b.put(PublishingKeys.YT_CATEGORY, String.valueOf(in.get(PublishingKeys.YT_CATEGORY)));
        for (String k : List.of("yt_made_for_kids", "yt_synthetic")) if (in.containsKey(k)) { if (in.get(k) instanceof Boolean) b.put(k, in.get(k)); else note.accept(k, k + " must be true or false: left out."); }
    }
}
