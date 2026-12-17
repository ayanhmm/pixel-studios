package addontests.publishing.instagram.unit;

import pixelstudios.addons.publishing.instagram.service.InstagramAccountServiceImpl;
import pixelstudios.addons.publishing.instagram.validation.InstagramAccountValidator;
import pixelstudios.addons.publishing.instagram.validation.ReelValidator;
import pixelstudios.util.Util;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: an Instagram account's details, and what can be a Reel. Nothing here reaches Instagram. */
public final class InstagramUnitTest {
    private InstagramUnitTest() {}

    public static void run() {
        eq(InstagramAccountValidator.userIdError("17841400000000000"), null);
        check(InstagramAccountValidator.userIdError("me/../x").startsWith("An Instagram user ID is a number"), "only digits");
        eq(InstagramAccountValidator.missingError(Util.obj("ig_user_id", "1784")), "An Instagram account needs its user ID (a number) and an access token.");
        eq(InstagramAccountValidator.missingError(Util.obj("ig_user_id", "1784", "access_token", "test-token")), null);

        eq(ReelValidator.unsuitable("vertical", 30, 1000), "");
        check(ReelValidator.unsuitable("landscape", 30, 1000).startsWith("Landscape"), "no landscape Reels");
        check(ReelValidator.unsuitable("vertical", 2, 1000).startsWith("Instagram Reels must be 3 seconds"), "too short");
        eq(ReelValidator.unsuitable("vertical", 30, 301L * 1024 * 1024), "Instagram Reels must be 300 MB or smaller.");

        InstagramAccountServiceImpl accounts = new InstagramAccountServiceImpl();
        eq((long) accounts.save("ig-ffffff", Util.obj()).status(), 404L);
        eq((long) accounts.save(null, Util.obj("ig_user_id", "abc")).status(), 400L);
        eq((long) accounts.save(null, Util.obj("ig_user_id", "1784")).status(), 400L);
    }
}
