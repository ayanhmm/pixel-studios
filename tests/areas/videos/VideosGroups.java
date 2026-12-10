package areas.videos;

import helpers.Group;

import java.util.Map;

/** The videos groups. */
public final class VideosGroups {
    private VideosGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("inbox", InboxTests::inbox);
        groups.put("clips_dec8", ClipsTests::clipsDec8);
        groups.put("card_lengths", ClipsTests::cardLengths);
        groups.put("fit_fields", ClipsTests::fitFields);
        groups.put("cover_field", CoverFieldTests::coverField);
        groups.put("video_reviews", VideoReviewsTests::videoReviews);
        groups.put("reels", ReelsTests::reels);
        groups.put("watcher", WatcherTests::watcher);
        groups.put("clipping", ClippingTests::clipping);
        groups.put("editing", EditingTests::editing);
        groups.put("media", MediaTests::media);
        groups.put("cuts", EditingTests::cuts);
        groups.put("limits", LimitsTests::limits);
        groups.put("story", StoryTests::story);
    }
}
