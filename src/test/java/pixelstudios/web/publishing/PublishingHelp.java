package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;
import testsupport.helpers.standins.Mock;

import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/** Small things the publishing groups share. */
final class PublishingHelp {
    private PublishingHelp() {}

    /** A vertical video, built, for the platform groups when "reels" didn't run first. */
    static String verticalReel(TestContext ctx) {
        String have = ctx.str("vertical_reel");
        if (have != null) return have;
        JsonValue r = Api.newReel("cinematic-nature", "Leopard <dawn>");
        Api.importAndWait(r, 0, ctx.tall);
        Api.importAndWait(Api.newReel("cinematic-nature", "unused"), 0, ctx.tall);
        Api.built(r);
        ctx.kept.put("vertical_reel", r.str("id"));
        return r.str("id");
    }

    /** A video's record for one account. */
    static JsonValue record(String rid, String platform, String aid) { return Api.reel(rid).get("publish").get(platform).get(aid); }

    /** The id of the YouTube channel with this title. */
    static String channel(String title) {
        return Api.state().get("accounts").get("youtube").find(c -> c.get("channel_title").is(title)).str("id");
    }

    /** The stand-ins saw exactly this. */
    static boolean saw(Object... entry) { return Mock.logged((String) entry[0]).contains(List.of(entry)); }

    /** Only the owner may read and write the file (0600). */
    static boolean ownerOnly(Path f) {
        return testsupport.helpers.FileModes.ownerOnly(f);
    }

    /** A time as Python's isoformat(timespec="seconds") writes it. */
    static String iso(OffsetDateTime t) {
        return t.truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
    }

    /** Send a file's bytes under a name. */
    static Http.Res send(String path, Path file, String name) {
        return Http.raw("POST", path, Text.bytes(file), Map.of("X-Filename", name));
    }
}
