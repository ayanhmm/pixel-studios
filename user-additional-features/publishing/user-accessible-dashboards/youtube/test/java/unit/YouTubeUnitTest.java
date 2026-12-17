package addontests.publishing.youtube.unit;

import pixelstudios.addons.publishing.youtube.service.YouTubeAccountServiceImpl;
import pixelstudios.addons.publishing.youtube.service.YouTubeSignIn;
import pixelstudios.addons.publishing.youtube.validation.YouTubeClientValidator;
import pixelstudios.addons.publishing.youtube.validation.YouTubeSettingsValidator;
import pixelstudios.store.Accounts;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: YouTube's settings, and saving the Google app on an empty data folder. Nothing here reaches Google. */
public final class YouTubeUnitTest {
    private YouTubeUnitTest() {}

    public static void run() {
        eq(YouTubeSettingsValidator.recordError(Util.obj("privacy", "unlisted")), null);
        eq(YouTubeSettingsValidator.recordError(Util.obj("privacy", "friends")), "privacy must be public, unlisted or private");
        eq(YouTubeSettingsValidator.projectError(Util.obj("yt_privacy", "friends")), "yt_privacy must be public, unlisted or private");
        Map<String, Object> body = Util.obj();
        List<String> notes = new ArrayList<>();
        YouTubeSettingsValidator.importProject(Util.obj("yt_privacy", "friends", "yt_category", 22L, "yt_synthetic", "yes", "yt_made_for_kids", true), body, (k, why) -> notes.add(k));
        eq(body.get("yt_category"), "22");
        eq(body.get("yt_made_for_kids"), true);
        eq(notes, List.of("yt_privacy", "yt_synthetic"));
        check(YouTubeClientValidator.idError("abc") != null, "not a client ID");

        YouTubeAccountServiceImpl accounts = new YouTubeAccountServiceImpl();
        eq((long) accounts.saveClient(Util.obj("client_id", "abc")).status(), 400L);
        eq((long) accounts.saveClient(Util.obj("client_id", "unit.apps.googleusercontent.com")).status(), 400L);
        eq((long) accounts.saveClient(Util.obj("client_id", "unit.apps.googleusercontent.com", "client_secret", "test-secret")).status(), 200L);
        eq(Util.str(YouTubeSignIn.client(), "client_id"), "unit.apps.googleusercontent.com");
        Util.deleteQuietly(Accounts.clientPath());
    }
}
