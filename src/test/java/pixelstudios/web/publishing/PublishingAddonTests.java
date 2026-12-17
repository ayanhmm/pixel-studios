package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: publishing_addon. */
final class PublishingAddonTests {
    private PublishingAddonTests() {}

    /**
     * 2026-12-04 (owner): all publishing is an add-on (publishing/, a folder per platform). Absent, or with one platform
     * only: it still builds; the missing places and routes say so; schedules that come due are marked failed; Mark as
     * posted, thumbnails and posting history keep working; sign-ins stay untouched.
     */
    static void publishingAddon(TestContext ctx) throws Exception {
        Path real = TestEnvironment.ROOT.resolve("user-additional-features/publishing");
        StringBuilder studios = new StringBuilder();   // every config file of the studio itself
        try (Stream<Path> s = Files.walk(TestEnvironment.ROOT.resolve("src/main/resources/configs"))) {
            s.filter(f -> f.toString().endsWith(".json")).forEach(f -> studios.append(Text.read(f)));
        }
        Map<String, List<String>> own = new LinkedHashMap<>();
        own.put("instagram", List.of("graphApi", "graphUpload", "graphVersion"));
        own.put("youtube", List.of("googleAuth", "googleToken", "googleRevoke", "youtubeScopes", "youtubeApi", "youtubeUpload", "youtubeThumbnail", "youtubeWatchUrl", "youtubeShortsUrl"));
        own.forEach((folder, keys) -> {
            JsonValue mine = Text.json(real.resolve("user-accessible-dashboards/" + folder + "/resources/configs/addresses.json"));
            for (String k : keys)
                check(mine.has(k) && !studios.toString().contains("\"" + k + "\""), k);
        });
        Set<String> ids = state().get("addons").filter(a -> !a.truthy("problem")).stream().map(a -> a.str("id")).collect(Collectors.toSet());
        check(ids.containsAll(List.of("publishing", "publishing-instagram", "publishing-youtube")), ids);
        // data as the whole studio leaves it: an account on each, a video posted on Instagram, one scheduled on YouTube
        String ig = Api.igAccount("Addon page", "4242").str("id");
        Api.ytSignin();
        String yt = PublishingHelp.channel("Test Channel");
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Addon publishing", "site", "kling", "accounts", JsonValue.obj("instagram", JsonValue.arr(ig), "youtube", JsonValue.arr(yt)),
                "caption_template", "{title} #addon", "yt_title_template", "T {title}", "yt_privacy", "unlisted"));
        String pid = p.str("id");
        JsonValue r = Api.newReel(pid, "Addon video", List.of("a"));
        String rid = r.str("id");
        Api.importAndWait(r, 0, ctx.tall);
        Api.built(r);
        ok("/api/reels/" + rid + "/publish/instagram/" + ig + "/upload");
        eq(Api.posted(rid, "instagram", ig).get("state"), "posted");
        ok("/api/reels/" + rid + "/publish/youtube/" + yt + "/schedule", JsonValue.obj("at", PublishingHelp.iso(OffsetDateTime.now().plusHours(2))));
        JsonValue r2 = Api.newReel(pid, "Addon second", List.of("a"));
        String rid2 = r2.str("id");
        Api.importAndWait(r2, 0, ctx.tall);
        Api.built(r2);
        ok("/api/reels/" + rid2 + "/publish/instagram/" + ig + "/schedule", JsonValue.obj("at", PublishingHelp.iso(OffsetDateTime.now().plusHours(2))));
        String folder = reel(rid).str("folder"), folder2 = reel(rid2).str("folder");
        Path seed = ctx.tmp().resolve("publishing-seed");
        Variants.copyTree(ctx.data, seed, "versions", "bin", "exports", "models", "semantic-index", "*.tmp");
        for (String x : List.of(rid, rid2)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid);
        Api.delete("/api/accounts/instagram/" + ig);
        // both schedules are an hour overdue in the copy (an add-on that's there says "wasn't running"; it never uploads late)
        for (Path rec : List.of(seed.resolve("work/reels/" + folder + "/publish/youtube/" + yt + ".json"),
                seed.resolve("work/reels/" + folder2 + "/publish/instagram/" + ig + ".json"))) {
            JsonValue d = Text.json(rec);
            d.get("schedule").put("at", PublishingHelp.iso(OffsetDateTime.now().minusHours(1)));
            Text.write(rec, d.toString());
        }
        PublishingChecks c = new PublishingChecks(ig, yt, rid, rid2, pid, folder, folder2, signIns(seed));

        Variants.publishing(ctx, "none", null, seed, c::absent);
        Variants.publishing(ctx, "youtube", List.of("youtube"), seed, c.only("youtube", "instagram", yt, ig, rid, rid2));
        Variants.publishing(ctx, "instagram", List.of("instagram"), seed, c.only("instagram", "youtube", ig, yt, rid2, rid));
        TempDirs.remove(seed);
    }

    /** Every sign-in file of the copy (by its place in the data folder) and its bytes. */
    private static Map<Path, byte[]> signIns(Path seed) throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.walk(seed.resolve("accounts"))) {
            s.filter(f -> f.toString().endsWith(".json") && Files.isRegularFile(f)).forEach(files::add);
        }
        files.add(seed.resolve("youtube-client.json"));
        Map<Path, byte[]> out = new LinkedHashMap<>();
        for (Path f : files) out.put(seed.relativize(f), Text.bytes(f));
        return out;
    }
}
