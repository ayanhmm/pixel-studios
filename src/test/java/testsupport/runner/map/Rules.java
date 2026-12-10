package testsupport.runner.map;

import testsupport.helpers.J;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The few things about the map that are decided by hand. */
final class Rules {
    private Rules() {}

    private static final List<String> CORE_JAVA = List.of("web/Api", "web/ApiState", "web/StudioRoutes", "web/HttpDoor", "web/RequestExecutor", "app/Main",
            "web/SiteRoutes", "projects/validation/ProjectValidator", "web/ProjectRoutes", "web/ReelRoutes",
            "http/Req", "http/Resp", "http/Internal", "app/StartUp", "store/Store", "store/StoreChanges", "store/StoreFiles", "store/StoreLoader",
            "store/StoreSaves", "store/Layout", "addons/AddOns", "util/Json", "util/U", "config/Config");

    static boolean isCoreJava(String path) {
        return CORE_JAVA.stream().anyMatch(f -> path.equals("src/main/java/pixelstudios/" + f + ".java"));
    }

    /** Files that run everything when they change: the studio's starter, and the tests themselves. */
    static List<String> core(List<String> files) {
        List<String> out = new ArrayList<>(List.of("run.sh", "src/test/run.sh", "src/test/test-map/test-map.json",
                "src/test/test-map/test-map-methods.json", "src/test/resources/golden_f2.json", "src/test/resources/stand_in_host.py",
                "src/test/resources/read-counts.json"));
        for (String p : files)
            if (AppFiles.isTestCode(p)) out.add(p);
        return out;
    }

    /** A shared core file runs this broad set (the core routes and one group per add-on) plus the groups that run its changed methods. */
    static final List<String> SMOKE = List.of("basics", "security", "projects", "sites", "ideas", "settings", "reels", "saving", "editing", "media", "backup",
            "templates", "scenes", "generate", "page_checks", "addons", "publishing_addon", "watermarks_addon", "addons_3d",
            "voice_studio", "film_editor", "openverse", "commons", "lottie", "instagram", "youtube", "disk_reads", "unit", "layout_guard", "test_map");

    /** Files with no line of their own (new files land here too). */
    static J patterns() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("research/**", J.obj("how", "none", "why", "research notes, not part of the studio"));
        p.put("archive/**", J.obj("how", "none", "why", "the old Python tests, kept but no longer run"));
        p.put("defaults/local-model-hosts/**", J.obj("how", "none", "why", "a local model host: the tests use a stand-in host, so no test runs it"));
        p.put("defaults/**", J.obj("how", "everything", "why", "built-in data the studio copies in or reads at start-up"));
        p.put("templates/**", J.obj("how", "everything", "why", "built-in templates the studio reads at start-up"));
        return J.of(p);
    }

    static final Map<String, String> NOT_TESTED = Map.of(
            ".gitignore", "git's list of files to leave out",
            "src/test/test-map/test-trace.tsv", "the saved trace the map is rebuilt from",
            "src/test/test-map/test-trace-stamp.json", "what the saved trace was made from",
            "start.command", "the double-click starter (it only calls run.sh)");

    static final Map<String, String> EVERYTHING = Map.of("settings.txt", "every test server reads it at start-up");

    static boolean isDocument(String path) { return path.endsWith(".md") || path.endsWith(".txt") || path.endsWith("LICENSE"); }
}
