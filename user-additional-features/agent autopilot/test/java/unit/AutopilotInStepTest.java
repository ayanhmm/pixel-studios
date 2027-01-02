package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.dao.AutopilotWords;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.config.AddOnFolders;
import pixelstudios.config.Config;
import pixelstudios.util.Computer;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * What must be added together (2026-12-26, the owner: everything that depends on each other is handled; docs/creation-context/when-you-add-something.md): a page
 * job's kind on the server and on the page, every add-on (Auto-pilot's folders of tools too) and its on/off flag, a tool group and its name in the user guide.
 */
final class AutopilotInStepTest {
    private AutopilotInStepTest() {}

    static void run() throws IOException {
        Path addOn = AddOnFolders.dir().resolve("agent autopilot");
        jobs(Files.readString(addOn.resolve("page/page-jobs.js")));
        flags(AddOnFolders.dir());
        groups(Computer.words(Files.readString(Config.app().resolve("docs/guide/06-ai-scripts-and-auto-pilot.md"))));   // (as this computer's owner reads it: "this PC" on Windows, like the groups' names)
    }

    private static void jobs(String page) {
        Matcher m = Pattern.compile("const JOBS = \\{([^}]*)\\}").matcher(page);
        check(m.find(), "page-jobs.js has its JOBS list");
        TreeSet<String> there = new TreeSet<>(), here = new TreeSet<>();
        for (String x : m.group(1).split(",")) there.add(x.split(":")[0].strip());
        for (PageJobKind k : PageJobKind.ALL) here.add(k.id());
        eq(there.toString(), here.toString());
    }

    private static void flags(Path folders) throws IOException {
        String flags = Files.readString(Config.app().resolve("src/main/resources/configs/features/feature-flags.json"));
        List<String> missing = new ArrayList<>();
        try (Stream<Path> all = Files.walk(folders, 6)) {
            for (Path f : all.filter(x -> !x.toString().contains("user-data") && Files.isRegularFile(x.resolve("addon.json"))).toList()) {
                Map<String, Object> a = Util.map(Json.parse(Files.readString(f.resolve("addon.json"))));
                if (!flags.contains("\"" + Util.str(a, "id") + "\"")) missing.add(Util.str(a, "id"));
            }
        }
        check(missing.isEmpty(), "not in feature-flags.json", missing);
    }

    private static void groups(String guide) {
        List<String> missing = ToolGroup.ALL.stream().map(g -> AutopilotWords.groupName(g.id())).filter(n -> !guide.contains("*" + n + "*")).toList();
        check(missing.isEmpty(), "tool groups the user guide's Permissions list doesn't name", missing);
    }
}
