package pixelstudios.addons.autopilot.guides;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotSteps;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: reading the guides (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 */
public final class AutopilotGuideTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        AutopilotTools.tool("list_guides", "guides", AutopilotTools.schema()),
        AutopilotTools.tool("read_guide", "guides", AutopilotTools.schema("name", "string", true, "part", "integer", false)),
        AutopilotTools.tool("step_guide", "guides", AutopilotTools.schema("stage", "string", true, "video_id", "string", false, "project_id", "string", false)),
        AutopilotTools.tool("ask_guides", "guides", AutopilotTools.schema("question", "string", true, "files", "array", false)));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "list_guides" -> "Listed the guides";
            case "step_guide" -> "Read the " + Util.str(a, "stage") + " step" + (Util.str(a, Keys.VIDEO_ID).isBlank() ? "" : " for video " + Util.str(a, Keys.VIDEO_ID));
            case "read_guide" -> "Read " + Util.str(a, Keys.NAME) + (Util.num(a, Keys.PART) > 1 ? " (part " + (long) Util.num(a, Keys.PART) + ")" : "");
            case "ask_guides" -> "Asked the guides: " + Util.cut(Util.str(a, AutopilotKeys.QUESTION), 80);
            default -> null;
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "list_guides" -> listGuides();
            case "read_guide" -> { String t = AutopilotResources.guideText(Util.str(a, Keys.NAME)); yield t == null ? AutopilotTools.Out.err("No guide " + Util.str(a, Keys.NAME) + ". list_guides lists them.") : AutopilotTools.Out.ok(AutopilotTools.part(t, a)); }
            case "step_guide" -> {
                Map<String, Object> s = AutopilotSteps.step(Util.str(a, "stage").strip().toLowerCase(java.util.Locale.ROOT), Util.str(a, Keys.VIDEO_ID).strip(), Util.str(a, Keys.PROJECT_ID).strip());
                yield s == null ? AutopilotTools.Out.err("No stage " + Util.cut(Util.str(a, "stage"), 30) + ": setup, audio, scenes or check.") : AutopilotTools.Out.ok(AutopilotSteps.asText(s));
            }
            case "ask_guides" -> ctx.askGuides(Util.str(a, AutopilotKeys.QUESTION), Util.list(a.get(Keys.FILES)));
            default -> AutopilotTools.Out.err("No tool " + name);
        };
    }

    private static AutopilotTools.Out listGuides() throws IOException {
        Path dir = AddOns.agentDocs();
        List<Object> files = new ArrayList<>();
        if (dir != null) try (var ds = Files.newDirectoryStream(dir, "*.md")) { for (Path f : ds) files.add(f.getFileName() + " (" + Files.size(f) / 1000 + " kB)"); }
        List<Object> own = new ArrayList<>();
        for (Map<String, Object> x : AutopilotResources.guides()) own.add(Util.clean(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.TITLE, Util.str(x, Keys.TITLE), Keys.WHEN, Util.str(x, Keys.WHEN))));
        return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(Util.obj(AutopilotKeys.AGENT_GUIDE_FILES, files, AutopilotKeys.START_WITH, "main.md", AutopilotKeys.OWNERS_GUIDES, own)), Map.of()));
    }
}
