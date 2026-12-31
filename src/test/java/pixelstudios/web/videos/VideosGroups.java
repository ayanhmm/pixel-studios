package pixelstudios.web.videos;

import testsupport.helpers.Group;

import java.util.Map;

/** The videos groups. */
public final class VideosGroups {
    private VideosGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("inbox", InboxTests::inbox);
        groups.put("clip_names_and_duplicate", ClipsTests::clipNamesAndDuplicate);
        groups.put("card_lengths", ClipsTests::cardLengths);
        groups.put("fit_fields", ClipsTests::fitFields);
        groups.put("cover_field", CoverFieldTests::coverField);
        groups.put("video_warnings", WarningsTests::videoWarnings);
        groups.put("video_reviews", VideoReviewsTests::videoReviews);
        groups.put("reels", ReelsTests::reels);
        groups.put("watcher", WatcherTests::watcher);
        groups.put("clipping", ClippingTests::clipping);
        groups.put("editing", EditingTests::editing);
        groups.put("media", MediaTests::media);
        groups.put("cuts", EditingTests::cuts);
        groups.put("limits", LimitsTests::limits);
        groups.put("story", StoryTests::story);
        groups.put("video_options", VideoOptionsTests::videoOptions);
        groups.put("video_voice_and_layout", VideoOptionsTests::videoVoiceAndLayout);
        groups.put("refused_video_edit", VideoEditTests::refusedVideoEdit);
        groups.put("scenes_silent", VideoEditTests::scenesSilent);
        groups.put("reprocess_and_thumbnail", VideoEditTests::reprocessAndThumbnail);
    }
}
