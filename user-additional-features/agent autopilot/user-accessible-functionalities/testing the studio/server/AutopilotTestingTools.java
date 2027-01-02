package pixelstudios.addons.autopilot.testing;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: testing the studio (2026-12-27, owner: "simple instructions that an ai agent could follow to test different things - like qa").
 * The Dev test studio keeps the cases and the results; these tools read a case, save what the agent saw, and write or change a case. Following
 * the steps is the agent's own work: most cases need a browser, so they suit an assistant over MCP (Claude Code) more than an Auto-pilot chat.
 */
public final class AutopilotTestingTools implements AddOns.Server, AutopilotTools.Part {
    private static final String STUDIO = "dev-test-studio", CASES = "cases", GROUP = "testing", FOLDER = "folder", FOLDERS = "folders", LAST = "last", RESULT = "result", WORDS = "words";

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        AutopilotTools.tool("list_test_cases", GROUP,
            AutopilotTools.schema(FOLDER, "string", false, "state", "string", false, WORDS, "string", false, Keys.PART, "integer", false)),
        AutopilotTools.tool("open_test_case", GROUP,
            AutopilotTools.schema(Keys.ID, "string", true)),
        AutopilotTools.tool("save_test_result", GROUP,
            AutopilotTools.schema(Keys.ID, "string", true, RESULT, "string", true, "reason", "string", false, "by", "string", true)),
        AutopilotTools.tool("add_test_case", GROUP, AutopilotTools.schema(fields(true))),
        AutopilotTools.tool("change_test_case", GROUP, AutopilotTools.schema(withId(fields(false)))));

    private static Object[] fields(boolean all) {
        return new Object[] {Keys.NAME, "string", all, Keys.DESCRIPTION, "string", all, FOLDERS, "array", false, "start", "string", false,
            "steps", "array", all, "expect", "string", all, "clean_up", "string", false, "covers", "array", false};
    }
    private static Object[] withId(Object[] f) {
        Object[] out = new Object[f.length + 3];
        System.arraycopy(new Object[] {Keys.ID, "string", true}, 0, out, 0, 3);
        System.arraycopy(f, 0, out, 3, f.length);
        return out;
    }

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String needs() { return STUDIO; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "list_test_cases" -> "Read the test cases";
            case "open_test_case" -> "Opened the test case " + Util.cut(Util.str(a, Keys.ID), 60);
            case "save_test_result" -> "Saved a test result: " + Util.cut(Util.str(a, RESULT), 20);
            case "add_test_case" -> "Wrote the test case “" + Util.cut(Util.str(a, Keys.NAME), 60) + "”";
            default -> "Changed the test case " + Util.cut(Util.str(a, Keys.ID), 60);
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        String id = Util.str(a, Keys.ID).strip();
        Response r = switch (name) {
            case "list_test_cases" -> AutopilotTools.api("GET", null, STUDIO, CASES);
            case "open_test_case" -> AutopilotTools.api("GET", null, STUDIO, CASES, id);
            case "save_test_result" -> AutopilotTools.api("POST", a, STUDIO, CASES, id, "results");
            case "add_test_case" -> AutopilotTools.api("POST", a, STUDIO, CASES);
            default -> AutopilotTools.api("POST", a, STUDIO, CASES, id);
        };
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        Map<String, Object> m = Util.map(r.body());
        return AutopilotTools.Out.ok(switch (name) {
            case "list_test_cases" -> AutopilotTools.part(list(m, a), a);
            case "open_test_case" -> AutopilotTools.json(shorter(m));
            case "save_test_result" -> "Saved: " + Util.str(m, RESULT) + ". To keep a screenshot with it, send the PNG or JPEG itself (6 MB at most) as the body of POST http://127.0.0.1:" + Config.port()
                + "/api/" + String.join("/", STUDIO, CASES, id, "results", Util.str(m, Keys.ID), "screenshot") + ", with an X-Filename header.";
            default -> "Saved the test case " + Util.str(m, Keys.ID) + " “" + Util.str(m, Keys.NAME) + "”, in " + (Util.list(m.get(FOLDERS)).isEmpty() ? "no folder" : Util.list(m.get(FOLDERS))) + ".";
        });
    }

    /** The case with its five newest results. */
    private static Map<String, Object> shorter(Map<String, Object> c) {
        List<Object> runs = Util.list(c.get("results"));
        c.put("results", runs.subList(0, Math.min(5, runs.size())));
        c.remove(LAST);
        return c;
    }

    private static String state(Map<String, Object> c) {
        String last = Util.str(Util.map(c.get(LAST)), RESULT);
        return last.equals("fail") || Util.truthy(c, "lately") ? last : "stale";
    }

    private static String list(Map<String, Object> all, Map<String, Object> a) {
        String folder = Util.str(a, FOLDER).strip(), state = Util.str(a, "state").strip();
        List<String> words = List.of(Util.str(a, WORDS).toLowerCase(java.util.Locale.ROOT).strip().split("\\s+"));
        StringBuilder t = new StringBuilder();
        int n = 0;
        for (Map<String, Object> c : Util.maps(all.get(CASES))) {
            List<String> in = Util.list(c.get(FOLDERS)).stream().map(String::valueOf).toList();
            if (!folder.isEmpty() && in.stream().noneMatch(f -> f.equalsIgnoreCase(folder) || f.toLowerCase(java.util.Locale.ROOT).startsWith(folder.toLowerCase(java.util.Locale.ROOT) + "/"))) continue;
            if (!state.isEmpty() && !state.equals(state(c))) continue;
            String text = AutopilotTools.json(c).toLowerCase(java.util.Locale.ROOT);
            if (!words.stream().allMatch(text::contains)) continue;
            Map<String, Object> last = Util.map(c.get(LAST));
            t.append("- ").append(Util.str(c, Keys.ID)).append(": ").append(Util.str(c, Keys.NAME)).append(" [").append(state(c)).append("] in ").append(in.isEmpty() ? "no folder" : String.join(", ", in));
            if (Util.truthy(last, "reason")) t.append(" (").append(Util.cut(Util.str(last, "reason"), 160)).append(")");
            t.append('\n');
            n++;
        }
        return n == 0 ? "No test case fits that. Folders: " + Util.list(all.get(FOLDERS)) : n + " test case(s). open_test_case shows one in full.\n" + t;
    }
}
