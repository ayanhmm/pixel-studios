package addontests.publishing.unit;

import pixelstudios.addons.publishing.channel.PlatformAnswers;
import pixelstudios.addons.publishing.validation.ScheduleValidator;
import pixelstudios.util.Net;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.fail;

/** Unit tests: when a post can be scheduled, and reading a platform's answer. */
public final class PublishingValidatorsTest {
    private PublishingValidatorsTest() {}

    public static void run() {
        eq(ScheduleValidator.timeError(null), "at must be a date and time like 2026-12-01T18:30:00+05:30.");
        eq(ScheduleValidator.timeError(OffsetDateTime.now().minusHours(1)), "Pick a time at least a minute from now.");
        eq(ScheduleValidator.timeError(OffsetDateTime.now().plusDays(200)), "Pick a time within the next 6 months.");
        eq(ScheduleValidator.timeError(OffsetDateTime.now().plusDays(1)), null);
        eq(ScheduleValidator.modeError("studio", null), null);
        eq(ScheduleValidator.modeError("youtube", "youtube"), null);
        eq(ScheduleValidator.modeError("youtube", null), "mode must be 'studio'.");
        eq(ScheduleValidator.modeError("later", "youtube"), "mode must be 'studio' or 'youtube'.");

        try {
            eq(PlatformAnswers.jsonOrError(answer(200, "{\"id\": \"7\"}"), "Site", e -> false).get("id"), "7");
        } catch (Net.PubError e) {
            throw fail("a good answer was refused", e.getMessage());
        }
        try {
            PlatformAnswers.jsonOrError(answer(401, "{\"error\": {\"message\": \"gone\", \"code\": 190}}"), "Site", e -> false);
            throw fail("a 401 was accepted");
        } catch (Net.PubError e) {
            check(e.auth, "401 is a sign-in problem");
            eq(e.getMessage(), "Site 401: (code 190) gone");
        }
    }

    private static Net.Res answer(int status, String body) { return new Net.Res(status, Map.of(), body.getBytes(StandardCharsets.UTF_8)); }
}
