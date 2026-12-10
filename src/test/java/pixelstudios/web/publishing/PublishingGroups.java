package pixelstudios.web.publishing;

import testsupport.helpers.Group;

import java.util.Map;

/** The publishing groups. */
public final class PublishingGroups {
    private PublishingGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("youtube-add", AccountsTests::youtubeAdd);
        groups.put("accounts", AccountsTests::accounts);
        groups.put("instagram", PlatformTests::instagram);
        groups.put("youtube", PlatformTests::youtube);
        groups.put("expiry", ExpiryTests::expiry);
        groups.put("brand", BrandTests::brand);
        groups.put("schedule", ScheduleTests::schedule);
        groups.put("publishing_addon", PublishingAddonTests::publishingAddon);
        groups.put("watermarks_addon", WatermarksAddonTests::watermarksAddon);
        groups.put("upload_while_scheduled", UploadStateTests::uploadWhileScheduled);
        groups.put("delete_while_uploading", UploadStateTests::deleteWhileUploading);
        groups.put("failed_youtube_schedule", UploadStateTests::failedYoutubeSchedule);
        groups.put("deleted_instagram_post", UploadStateTests::deletedInstagramPost);
        groups.put("lost_post_answer", LostAnswerTests::lostPostAnswer);
    }
}
