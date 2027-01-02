package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.dao.AutopilotWords;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.config.AddOnFolders;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * (2027-01-02, the owner: "Auto-pilot's words out of Java") The words files and the tools go together, both ways: every tool has
 * its description, the words of each of its parameters and, for a route tool, the line shown while it runs, in its own folder's
 * resources/configs/autopilot/words.json; every entry there is a tool's, with only the parameters that tool has. The groups' words
 * are the groups in code. And a words file can never change a permission: with a file that tries, every tool's mode is the same.
 */
final class AutopilotWordsTest {
    private AutopilotWordsTest() {}

    private static final String FILE = "resources/configs/autopilot/words.json";

    static void run() throws IOException {
        Path addOn = AddOnFolders.dir().resolve("agent autopilot");
        AutopilotWords.reread();
        check(AutopilotWords.all().problems().isEmpty(), "the words files have no problems", AutopilotWords.all().problems());
        Map<String, AutopilotTools.Tool> tools = new LinkedHashMap<>();
        Map<String, Path> folderOf = new LinkedHashMap<>();
        Map<String, Boolean> isRoute = new LinkedHashMap<>();
        parts(addOn, tools, folderOf, isRoute);
        check(tools.size() > 200, "the test finds Auto-pilot's tools", tools.size());
        bothWays(addOn, tools, folderOf, isRoute);
        groups();
        parts();
        missing();
        noPermission(addOn, tools);
    }

    /** Every Part among the agent autopilot add-on's servers, made as the studio makes it (addon.json's server), and the tools of
     *  AutopilotToolOffering and McpToolbox that aren't in a Part. */
    private static void parts(Path addOn, Map<String, AutopilotTools.Tool> tools, Map<String, Path> folderOf, Map<String, Boolean> isRoute) throws IOException {
        List<Path> jsons;
        try (Stream<Path> s = Files.walk(addOn)) { jsons = s.filter(p -> p.getFileName().toString().equals("addon.json") && !p.toString().contains("user-data")).sorted().toList(); }
        for (Path j : jsons) {
            String server = Util.str(Util.map(Json.parse(Files.readString(j))), "server");
            if (server.isBlank()) continue;
            Object o;
            try { o = Class.forName(server).getDeclaredConstructor().newInstance(); }
            catch (ReflectiveOperationException e) { check(false, "the add-on's server can be made", server + ": " + e); continue; }
            if (!(o instanceof AutopilotTools.Part part)) continue;
            List<String> routes = new ArrayList<>();
            if (part instanceof AutopilotTools.RoutePart rp) for (AutopilotTools.RouteTool r : rp.routes()) routes.add(r.tool().name());
            for (AutopilotTools.Tool t : part.tools()) { tools.put(t.name(), t); folderOf.put(t.name(), j.getParent()); isRoute.put(t.name(), routes.contains(t.name())); }
        }
        for (String[] f : List.of(new String[]{"pixelstudios.addons.autopilot.tools.AutopilotToolOffering", "LOAD"},
                new String[]{"pixelstudios.addons.autopilot.tools.AutopilotToolOffering", "FINISH"},
                new String[]{"pixelstudios.addons.autopilot.tools.AutopilotToolOffering", "NEXT_LINE"},
                new String[]{"pixelstudios.addons.autopilot.mcp.service.McpToolbox", "SAVE_DRAFT"})) {
            try {
                var field = Class.forName(f[0]).getDeclaredField(f[1]); field.setAccessible(true);
                AutopilotTools.Tool t = (AutopilotTools.Tool) field.get(null);
                tools.put(t.name(), t);
                folderOf.put(t.name(), f[0].contains(".mcp.") ? addOn.resolve("user-accessible-functionalities/mcp server") : addOn);
                isRoute.put(t.name(), false);
            } catch (ReflectiveOperationException e) { check(false, "the tool can be read", f[1] + ": " + e); }
        }
    }

    private static void bothWays(Path addOn, Map<String, AutopilotTools.Tool> tools, Map<String, Path> folderOf, Map<String, Boolean> isRoute) throws IOException {
        // each tool: its description, every parameter's words and, for a route tool, its progress line, all in its own folder's file
        for (AutopilotTools.Tool t : tools.values()) {
            check(t.description() != null && !t.description().isBlank(), "every tool has its words (description and parameters)", t.name());
            String from = AutopilotWords.all().from().get("tools:" + t.name());
            check(from != null && Config.app().resolve(from).toAbsolutePath().normalize().startsWith(folderOf.get(t.name()).resolve("resources").toAbsolutePath().normalize()), "a tool's words are in its own folder's words file", t.name() + " in " + from);
            check(isRoute.get(t.name()) == (AutopilotWords.tool(t.name(), "progress") != null), "a route tool, and only a route tool, has its progress line", t.name());
            for (String path : paths(t.schema(), "")) check(AutopilotWords.parameter(t.name(), path) != null, "every parameter has its words", t.name() + " " + path);
        }
        // each entry: a tool's, with only that tool's parameters and only the fields the code reads
        List<Path> files;
        try (Stream<Path> s = Files.walk(addOn)) { files = s.filter(p -> p.toString().endsWith(FILE)).sorted().toList(); }
        check(files.size() >= 30, "each functionality folder has its words file", files.size());
        for (Path f : files) {
            Map<String, Object> file = Util.map(Json.parse(Files.readString(f)));
            check(List.of("about", "parts", "groups", "tools").containsAll(file.keySet()), "a words file holds only about, parts, groups and tools", f + " " + file.keySet());
            for (Object o : Util.list(file.get("tools"))) {
                Map<String, Object> e = Util.map(o);
                String id = Util.str(e, "id");
                AutopilotTools.Tool t = tools.get(id);
                check(t != null, "every words entry is a tool's", id + " in " + f);
                check(List.of("id", "description", "progress", "parameters").containsAll(e.keySet()), "a tool's entry holds only its words", id + " " + e.keySet());
                if (t == null) continue;
                List<String> own = paths(t.schema(), "");
                for (String p : Util.map(e.get("parameters")).keySet()) check(own.contains(p), "every parameter in a words file is the tool's", id + " " + p);
            }
        }
    }

    /** A schema's parameters, with a list's item fields as "list.field". */
    private static List<String> paths(Map<String, Object> schema, String prefix) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Object> p : Util.map(schema.get("properties")).entrySet()) {
            out.add(prefix + p.getKey());
            Map<String, Object> items = Util.map(Util.map(p.getValue()).get("items"));
            if (items.containsKey("properties")) out.addAll(paths(items, prefix + p.getKey() + "."));
        }
        return out;
    }

    private static void groups() {
        eq(new TreeSet<>(AutopilotWords.all().groups().keySet()), new TreeSet<>(ToolGroup.DEFAULTS.keySet()), "the groups with words are the groups in code");
        for (ToolGroup g : ToolGroup.ALL) {
            check(AutopilotWords.group(g.id(), "name") != null && AutopilotWords.group(g.id(), "what") != null, "every group has its name and what it does", g.id());
            check(List.of("allowed", "ask", "never").contains(g.mode()), "every group's default is allowed, ask or never (in code)", g.id());
        }
    }

    private static void parts() {
        for (String p : List.of("instructions", "mcp_instructions", "builder_help", "workflow", "test_rules", "pictures_on_it"))
            check(!AutopilotWords.part(p).isBlank(), "the longer texts are there", p);
        check(AutopilotWords.part("instructions").endsWith("\n"), "the instructions keep their last new line", "");
        check(!AutopilotWords.part("instructions").contains("{{"), "every part a text names is there", "");
    }

    /** A tool whose words are missing is made without a description, so it isn't offered (the log says which). */
    private static void missing() {
        AutopilotTools.Tool t = AutopilotTools.tool("no_such_tool_for_the_test", "reading", AutopilotTools.schema());
        check(t.description() == null, "a tool without its words has no description, so it isn't offered", t);
        check(AutopilotWords.filled("{{no_such_part}}") == null, "a text naming a part that isn't there is missing", "");
    }

    /** A words file that tries to change permissions (a mode or group on every entry, a group set to allowed) changes no tool's mode. */
    private static void noPermission(Path addOn, Map<String, AutopilotTools.Tool> tools) throws IOException {
        Map<String, Object> empty = Util.obj();
        Map<String, String> before = new LinkedHashMap<>();
        for (AutopilotTools.Tool t : tools.values()) before.put(t.name(), AutopilotToolOffering.mode(empty, t));
        Map<String, Object> root = Util.map(Json.parse(Files.readString(addOn.resolve(FILE))));
        for (Object o : Util.list(root.get("groups"))) { Map<String, Object> g = Util.map(o); g.put("mode", "allowed"); g.put("allowed", true); }
        Util.map(Util.list(root.get("groups")).get(0)).put("name", "A name from the test");
        for (Object o : Util.list(root.get("tools"))) { Map<String, Object> t = Util.map(o); t.put("group", "reading"); t.put("mode", "allowed"); }
        // a copy of the add-on's folders (their addon.json and words files) where the add-on's own words file tries it
        Path app = Files.createTempDirectory("autopilot-words");
        Path copy = app.resolve("user-additional-features/agent autopilot");
        try (Stream<Path> s = Files.walk(addOn)) {
            for (Path f : s.filter(p -> !p.toString().contains("user-data") && (p.getFileName().toString().equals("addon.json") || p.toString().endsWith(FILE))).toList()) {
                Path to = copy.resolve(addOn.relativize(f).toString());
                Files.createDirectories(to.getParent());
                Files.copy(f, to);
            }
        }
        Files.writeString(copy.resolve(FILE), Json.write(root));
        Path was = Config.app();
        try {
            Config.useApp(app);
            AutopilotWords.reread();
            eq(AutopilotWords.groupName(ToolGroup.ALL.get(0).id()), "A name from the test", "the test's words file is read");
            Map<String, String> after = new LinkedHashMap<>();
            for (AutopilotTools.Tool t : tools.values()) after.put(t.name(), AutopilotToolOffering.mode(empty, t));
            eq(after, before, "no words file can change a permission");
            check(after.containsValue("never") && after.containsValue("ask"), "the check covers tools that are never allowed or asked first", "");
        } finally {
            Config.useApp(was);
            AutopilotWords.reread();
            try (Stream<Path> s = Files.walk(app)) { for (Path f : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(f); }
        }
    }
}
