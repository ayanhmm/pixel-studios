package pixelstudios.addons.autopilot.guides;

import pixelstudios.addons.autopilot.ApChat;
import pixelstudios.addons.autopilot.ApTools;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.AddOns;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: reading the guides (2026-12-09, Ayan). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApGuideTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("list_guides", "guides", "The guide files for AI agents (how the studio works, the video document format, media, rules) and the owner's own how-to guides.", ApTools.schema()),
        new ApTools.Tool("read_guide", "guides", "Read one guide file (e.g. video-json.md) or one of the owner's guides by id (gd-…). Long files come in parts.", ApTools.schema("name", "string", "File name or guide id", true, "part", "integer", "Which part (1, 2…)", false)),
        new ApTools.Tool("ask_guides", "guides", "Ask a question about the studio's guides; a reading model reads the files and answers, so you don't have to read them whole.", ApTools.schema("question", "string", "What you want to know", true, "files", "array", "Guide files to read (e.g. video-json.md, media.md); the main ones when left out", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "list_guides" -> "Listed the guides";
            case "read_guide" -> "Read " + U.str(a, "name") + (U.num(a, "part") > 1 ? " (part " + (long) U.num(a, "part") + ")" : "");
            case "ask_guides" -> "Asked the guides: " + U.cut(U.str(a, "question"), 80);
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "list_guides" -> listGuides();
            case "read_guide" -> { String t = ApResources.guideText(U.str(a, "name")); yield t == null ? ApTools.Out.err("No guide " + U.str(a, "name") + ". list_guides lists them.") : ApTools.Out.ok(ApTools.part(t, a)); }
            case "ask_guides" -> ctx.askGuides(U.str(a, "question"), U.list(a.get("files")));
            default -> ApTools.Out.err("No tool " + name);
        };
    }

    private static ApTools.Out listGuides() throws IOException {
        Path dir = AddOns.agentDocs();
        List<Object> files = new ArrayList<>();
        if (dir != null) try (var ds = Files.newDirectoryStream(dir, "*.md")) { for (Path f : ds) files.add(f.getFileName() + " (" + Files.size(f) / 1000 + " kB)"); }
        Map<String, Object> g = U.map(ApTools.api("GET", null, "guides").body());
        List<Object> own = new ArrayList<>();
        for (Map<String, Object> x : U.maps(g.get("guides"))) own.add(U.clean(U.obj("id", U.str(x, "id"), "title", U.str(x, "title"), "when", U.str(x, "when"))));
        return ApTools.Out.ok(ApTools.part(ApTools.json(U.obj("agent_guide_files", files, "start_with", "main.md", "owners_guides", own)), Map.of()));
    }
}
