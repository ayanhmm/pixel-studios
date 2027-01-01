package testsupport.helpers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Where the studio is, the test ports, and what every process a test starts is told. */
public final class TestEnvironment {
    private TestEnvironment() {}

    /** The app folder (src/test/run.sh starts the runner there). */
    public static final Path ROOT = Path.of(System.getProperty("ps.root", ".")).toAbsolutePath().normalize();

    // The studio under test and the stand-in sites. PS_TEST_PORT_BASE moves all ten, so two runs can go side by side.
    public static final int PORT = Integer.parseInt(System.getenv().getOrDefault("PS_TEST_PORT_BASE", "8799"));
    public static final int IG_PORT = PORT - 1, G_PORT = PORT - 2, OV_PORT = PORT - 3, CM_PORT = PORT - 4, LT_PORT = PORT - 5, AC_PORT = PORT - 6, NASA_PORT = PORT - 7, CREMAD_PORT = PORT - 8, GEMINI_PORT = PORT - 9, ONLINE_PORT = PORT - 10;
    public static final String B = "http://127.0.0.1:" + PORT;
    /** Small upload pieces, so a short test video needs several (and one can fail). */
    public static final int CHUNK = 262144;
    /** Google Chrome: PS_TEST_CHROME, else the Mac's, else one on Linux (CI, 2026-12-15); "" when there is none. */
    public static final String CHROME = chrome();
    /** On a Mac (the studio's home). Elsewhere (Linux CI) the Mac-only groups and parts are skipped and listed. */
    public static final boolean MAC = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    /** On Windows (2026-12-24): GitHub's Windows check runs a set of the groups there. */
    public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("win");
    /** Running on GitHub Actions (it sets GITHUB_ACTIONS=true): warnings become annotations on the run. */
    public static final boolean GITHUB = "true".equals(System.getenv("GITHUB_ACTIONS"));
    /** Stand-in models: one "on this Mac", one acting as a paid online provider (PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS). */
    public static final int AP_LOCAL = Programs.freePort();
    public static final int AP_REMOTE = otherPort(AP_LOCAL);

    /** Added to the environment of every process the tests start. */
    public static final Map<String, String> EXTRA = new LinkedHashMap<>();

    private static String chrome() {
        String own = System.getenv("PS_TEST_CHROME");
        if (own != null && !own.isBlank()) return own;
        for (String c : List.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome",
                "/usr/bin/google-chrome-stable", "/usr/bin/chromium", "/usr/bin/chromium-browser",
                "C:/Program Files/Google/Chrome/Application/chrome.exe", "C:/Program Files (x86)/Google/Chrome/Application/chrome.exe"))
            if (Files.isExecutable(Path.of(c))) return c;
        return "";
    }

    private static int otherPort(int not) {
        int p = Programs.freePort();
        while (p == not) p = Programs.freePort();
        return p;
    }

    /** The folder the studio under test is built into: never the real build/classes. */
    public static String classes() { return EXTRA.getOrDefault("PIXEL_STUDIOS_CLASSES", "build/classes"); }

    /** Parts left out for want of a tool (Chrome, numpy, node…): listed at the end, never passed quietly. */
    public static final List<String> SKIPPED = new ArrayList<>();
    public static volatile String running = "";

    public static synchronized void skip(String what) {
        String w = running + ": " + what;
        if (!SKIPPED.contains(w)) SKIPPED.add(w);
        System.out.println("    (skipped: " + what + ")");
    }

    public static boolean chromeThere() { return !CHROME.isEmpty() && Files.exists(Path.of(CHROME)); }

    /** True on a Mac; elsewhere lists the part as skipped (Mac only) and answers false, so the caller leaves it out. */
    public static boolean macOnly(String what) {
        if (MAC) return true;
        skip(what + " (Mac only)");
        return false;
    }

    /** Things that pass but want a look (listed at the end; on GitHub also shown on the run's page). */
    public static final List<String> WARNINGS = new ArrayList<>();

    public static synchronized void warn(String what) {
        String w = running + ": " + what;
        if (!WARNINGS.contains(w)) WARNINGS.add(w);
        System.out.println("    (warning: " + what.lines().findFirst().orElse("") + ")");
        if (GITHUB) System.out.println("::warning title=" + running + "::" + what.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A"));
    }
}
