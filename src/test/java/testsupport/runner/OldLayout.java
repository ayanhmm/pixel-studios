package testsupport.runner;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Data as an older version left it: a "styles" folder and Instagram state inside reel.json (the migration group). */
final class OldLayout {
    private OldLayout() {}

    static void seed(Path data) throws IOException {
        Files.createDirectories(data.resolve("styles"));
        try (DirectoryStream<Path> defaults = Files.newDirectoryStream(TestEnvironment.ROOT.resolve("src/main/resources/seed/projects"), "*.json")) {
            for (Path f : defaults) Files.copy(f, data.resolve("styles").resolve(f.getFileName().toString()));
        }
        Path one = data.resolve("reels/old-one--aaaaaa");
        Files.createDirectories(one.resolve("clips"));
        put(one.resolve("reel.json"), JsonValue.obj("_v", 1, "id", "r-aaaaaa", "style", "funny-animals", "title", "Old one", "stage", "making",
                "caption", "Old caption", "post_status", "posted", "ig_media_id", "MEDIA9",
                "ig_permalink", "https://www.instagram.com/reel/OLD/", "posted_at", "2026-11-20T10:00:00+05:30", "clip_order", JsonValue.arr()));
        put(one.resolve("stats.json"), JsonValue.obj("_v", 1, "likes", 3, "fetched", "2026-11-21T10:00:00+05:30"));
        // the one-connection-per-platform layout (before accounts): a connected Instagram, a YouTube app without a channel,
        // and a video with one YouTube record
        put(data.resolve("instagram.json"), JsonValue.obj("_v", 1, "ig_user_id", "999", "access_token", "IGTOKEN", "username", "old_user"));
        put(data.resolve("youtube.json"), JsonValue.obj("_v", 1, "client_id", "123-abc.apps.googleusercontent.com", "client_secret", "SECRET"));
        Text.write(data.resolve("images/ideas/old.jpg"), new byte[] {(byte) 0xff, (byte) 0xd8, 'o', 'l', 'd'});
        put(data.resolve("ideas/i-oldidea.json"), JsonValue.obj("_v", 1, "id", "i-oldidea", "title", "Old idea", "text", "x", "created", "2026-11-20T10:00:00+05:30",
                "images", JsonValue.arr(JsonValue.obj("file", "images/ideas/old.jpg", "caption", "")), "mime", "audio/wav",
                "kind_test", "audio", "gone", "images/ideas/missing.jpg"));
        Path two = data.resolve("reels/old-two--bbbbbb");
        Files.createDirectories(two.resolve("publish"));
        put(two.resolve("publish/youtube.json"), JsonValue.obj("_v", 1, "status", "posted", "video_id", "VIDOLD", "url", "https://www.youtube.com/shorts/VIDOLD"));
        // older names (before 2026-11-29): a video's story (story_items, story/ folder, the story switch), a scene's pictures
        // and story_refs, your templates in templates/, and a site of kind "image"
        Text.write(two.resolve("story/hero.png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', ' ', 'o', 'l', 'd'});
        put(two.resolve("reel.json"), JsonValue.obj("_v", 1, "id", "r-bbbbbb", "project", "anime-shorts", "title", "Old two", "stage", "making",
                "story", true, "clip_order", JsonValue.arr("c-old1"),
                "story_items", JsonValue.arr(JsonValue.obj("id", "s-aaa", "kind", "character", "name", "Hero", "notes", "", "image", "reels/old-two--bbbbbb/story/hero.png"))));
        put(two.resolve("clips/c-old1.json"), JsonValue.obj("_v", 1, "id", "c-old1", "prompt", "a hero", "status", "empty", "story_refs", JsonValue.arr("s-aaa"), "pictures", JsonValue.obj("thing_sizes", JsonValue.arr(120))));
        put(data.resolve("templates/tags.json"), JsonValue.obj("_v", 1, "tags", JsonValue.obj()));
        // (2027-01-01) keys as the two add-ons kept them before the one keys file
        put(data.resolve("online-models/keys.json"), JsonValue.obj("old-model", "TEST-old-online-key"));
        put(data.resolve("autopilot/keys.json"), JsonValue.obj("p-old", JsonValue.arr("TEST-old-ap-1", "TEST-old-ap-2")));
        put(data.resolve("sites/old-pics.json"), JsonValue.obj("_v", 1, "id", "old-pics", "name", "Old pics", "url", "https://example.com", "kind", "image", "domains", JsonValue.arr(), "plan", "free"));
    }

    private static void put(Path file, JsonValue json) { Text.write(file, json.toString()); }
}
