package pixelstudios.addons.autopilot.guides;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.autopilot.tools.ApSteps;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: reading the guides (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApGuideTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("list_guides", "guides", "The guide files for AI agents (how the studio works, the video document format, media, rules) and the owner's own how-to guides.", ApTools.schema()),
        new ApTools.Tool("read_guide", "guides", "Read one guide file (e.g. video-json.md) or one of the owner's guides by id (gd-…). Long files come in parts.", ApTools.schema("name", "string", "File name or guide id", true, "part", "integer", "Which part (1, 2…)", false)),
        new ApTools.Tool("step_guide", "guides", "Build a video step by step instead of in one document (2026-12-17): stage setup (project, video, voice, cards), audio (music, sound effects, voices, credit), scenes (one at a time, with the story so far), check (warnings, then compile and measure). Each answer is that stage's rules only and what the video has so far (cards, voices, scenes, warnings). Use it for a long video or one you change scene by scene; a short one can still be written whole with write_video_document.", ApTools.schema("stage", "string", "setup, audio, scenes or check", true, "video_id", "string", "The video (once it exists)", false, "project_id", "string", "The project (before the video exists)", false)),
        new ApTools.Tool("ask_guides", "guides", "Ask a question about the studio's guides; a reading model reads the files and answers, so you don't have to read them whole.", ApTools.schema("question", "string", "What you want to know", true, "files", "array", "Guide files to read (e.g. video-json.md, media.md); the main ones when left out", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "list_guides" -> "Listed the guides";
            case "step_guide" -> "Read the " + U.str(a, "stage") + " step" + (U.str(a, Keys.VIDEO_ID).isBlank() ? "" : " for video " + U.str(a, Keys.VIDEO_ID));
            case "read_guide" -> "Read " + U.str(a, Keys.NAME) + (U.num(a, Keys.PART) > 1 ? " (part " + (long) U.num(a, Keys.PART) + ")" : "");
            case "ask_guides" -> "Asked the guides: " + U.cut(U.str(a, AutopilotKeys.QUESTION), 80);
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "list_guides" -> listGuides();
            case "read_guide" -> { String t = ApResources.guideText(U.str(a, Keys.NAME)); yield t == null ? ApTools.Out.err("No guide " + U.str(a, Keys.NAME) + ". list_guides lists them.") : ApTools.Out.ok(ApTools.part(t, a)); }
            case "step_guide" -> {
                Map<String, Object> s = ApSteps.step(U.str(a, "stage").strip().toLowerCase(java.util.Locale.ROOT), U.str(a, Keys.VIDEO_ID).strip(), U.str(a, Keys.PROJECT_ID).strip());
                yield s == null ? ApTools.Out.err("No stage " + U.cut(U.str(a, "stage"), 30) + ": setup, audio, scenes or check.") : ApTools.Out.ok(ApSteps.asText(s));
            }
            case "ask_guides" -> ctx.askGuides(U.str(a, AutopilotKeys.QUESTION), U.list(a.get(Keys.FILES)));
            default -> ApTools.Out.err("No tool " + name);
        };
    }

    private static ApTools.Out listGuides() throws IOException {
        Path dir = AddOns.agentDocs();
        List<Object> files = new ArrayList<>();
        if (dir != null) try (var ds = Files.newDirectoryStream(dir, "*.md")) { for (Path f : ds) files.add(f.getFileName() + " (" + Files.size(f) / 1000 + " kB)"); }
        Map<String, Object> g = U.map(ApTools.api("GET", null, "guides").body());
        List<Object> own = new ArrayList<>();
        for (Map<String, Object> x : U.maps(g.get(Keys.GUIDES))) own.add(U.clean(U.obj(Keys.ID, U.str(x, Keys.ID), Keys.TITLE, U.str(x, Keys.TITLE), Keys.WHEN, U.str(x, Keys.WHEN))));
        return ApTools.Out.ok(ApTools.part(ApTools.json(U.obj(AutopilotKeys.AGENT_GUIDE_FILES, files, AutopilotKeys.START_WITH, "main.md", AutopilotKeys.OWNERS_GUIDES, own)), Map.of()));
    }
}
