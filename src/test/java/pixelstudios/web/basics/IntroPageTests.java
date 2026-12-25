package pixelstudios.web.basics;

import static testsupport.helpers.Check.check;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Programs;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;

/** The welcome page with reduced motion. Test group: intro_reduced_motion. */
final class IntroPageTests {
    private IntroPageTests() {}

    /** The <video> tags of the welcome page as headless Chrome sees it. */
    private static List<String> videos(String... flags) {
        Path profile = TempDirs.make("pixelstudios-chrome-");
        try {
            List<Object> cmd = new ArrayList<>(List.of(TestEnvironment.CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check"));
            cmd.addAll(List.of(flags));
            cmd.addAll(List.of("--user-data-dir=" + profile, "--virtual-time-budget=3000", "--dump-dom", TestEnvironment.B + "/intro.html"));
            return Text.findAll("<video[^>]*>", Programs.run(Programs.builder(cmd.toArray()), 60).stdout());
        } finally {
            TempDirs.remove(profile);
        }
    }
    /**
     * Code review 2026-12-08 #43: the welcome page's clips have their controls, and with reduced motion asked for they
     * don't loop or load ahead (and aren't started: the page's script skips play() then).
     */
    static void introReducedMotion(TestContext ctx) {
        if (!TestEnvironment.chromeThere()) {
            TestEnvironment.skip("the welcome page check (Google Chrome isn't installed)");
            return;
        }
        List<String> still = videos("--force-prefers-reduced-motion"), moving = videos("--force-prefers-no-reduced-motion");   // (said outright: a computer with its animations off, like GitHub's Windows, asks for less motion itself)
        check(still.size() == 3 && moving.size() == 3, still, moving);
        check(still.stream().allMatch(v -> v.contains(" controls") && !v.contains(" loop") && v.contains("preload=\"metadata\"") && !v.contains("autoplay")), still);
        check(moving.stream().allMatch(v -> v.contains(" controls") && v.contains(" loop")), moving);
    }
}
