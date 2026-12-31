package pixelstudios.web.basics;

import testsupport.helpers.Group;

import java.util.Map;

/** The basics groups. */
public final class BasicsGroups {
    private BasicsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("basics", StartTests::basics);
        groups.put("security", StartTests::security);
        groups.put("settings", StartTests::settings);
        groups.put("migration", StartTests::migration);
        groups.put("saving", SavingOutlineTests::saving);
        groups.put("outline", SavingOutlineTests::outlineGroup);
        groups.put("layout", LayoutVersionsTests::layout);
        groups.put("versions", LayoutVersionsTests::versions);
        groups.put("cleanup", CleanupLimitsTests::cleanup);
        groups.put("route_limits", CleanupLimitsTests::routeLimits);
        groups.put("examples_kept", ExamplesKeptTests::examplesKept);
        groups.put("page_checks", PageChecksTests::pageChecks);
        groups.put("disk_reads", DiskReadsTests::diskReads);
        groups.put("rate_limit", RateLimitTests::rateLimit);
        groups.put("tool_only", ExamplesKeptTests::toolOnly);
        groups.put("one_file", OneFileTests::oneFile);
        groups.put("test_map", MapTests::testMap);
        groups.put("help_texts", HelpTextsTests::helpTexts);
        groups.put("layout_guard", LayoutGuardTests::layoutGuard);
        groups.put("web_safety", WebSafetyTests::webSafety);
        groups.put("deep_json", WebSafetyTests::deepJson);
        groups.put("no_outside_markup", WebSafetyTests::noOutsideMarkup);
        groups.put("intro_reduced_motion", IntroPageTests::introReducedMotion);
    }
}
