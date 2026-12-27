package pixelstudios.addons.devtests.api;

/** The field names of a test case, a result and the answers of /api/dev-test-studio. */
public final class TestStudioKeys {
    private TestStudioKeys() {}

    public static final String ID = "dev-test-studio";
    public static final String CASES = "cases", CASE = "case", FOLDERS = "folders", DELETED = "deleted";
    // a case
    public static final String START = "start", STEPS = "steps", EXPECT = "expect", CLEAN_UP = "clean_up", COVERS = "covers", MADE = "made", CHANGED = "changed", BY = "by";
    /** Where it comes from: "studio" (it comes with the add-on), "yours", or "changed" (the user's own copy of one that comes with it). */
    public static final String FROM = "from", STUDIO = "studio", YOURS = "yours", CHANGED_COPY = "changed";
    // a result
    public static final String RESULTS = "results", RESULT = "result", REASON = "reason", AT = "at", SCREENSHOT = "screenshot", LAST = "last";
    public static final String PASS = "pass", FAIL = "fail", BLOCKED = "blocked";
    /** Whether its last result still counts: it ran in the last 30 days, and the case hasn't changed since. */
    public static final String LATELY = "lately";
}
