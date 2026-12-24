package pixelstudios.addons.autopilot.drafts;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.AutopilotWarnings;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: writing video documents (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 */
public final class AutopilotDraftTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("write_video_document", "drafting", "Have the writing model write a whole video document (title, script, setup, scenes…) from a brief, following the format and the owner's rules. It is checked against the project and kept as a draft (draft id); nothing is made yet. Give a fix to change an existing draft.", AutopilotTools.schema("project_id", "string", "The project it is for", true, "brief", "string", "What the video is: topic, length, characters, style, anything the owner said", true, "draft_id", "string", "An existing draft to change instead", false, "fix", "string", "What to change in that draft", false, "video_id", "string", "An existing video to start from (its document is the starting point)", false)),
        new AutopilotTools.Tool("check_video_document", "drafting", "Check a draft against a project (new video) or an existing video, without changing anything: the summary and every issue with its default fix.", AutopilotTools.schema("draft_id", "string", "The draft (leave out to read a video's own warnings, with video_id)", false, "project_id", "string", "For a new video: the project", false, "video_id", "string", "For an existing video: its id", false)),
        new AutopilotTools.Tool("show_draft", "drafting", "Read a draft's JSON (long ones in parts).", AutopilotTools.schema("draft_id", "string", "The draft", true, "part", "integer", "Which part (1, 2…)", false)));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String d = Util.str(a, AutopilotKeys.DRAFT_ID);
        return switch (name) {
            case "write_video_document" -> d.isEmpty() ? "Wrote a video document for project " + Util.str(a, Keys.PROJECT_ID) : "Changed draft " + d;
            case "check_video_document" -> "Checked draft " + d;
            case "show_draft" -> "Read draft " + d;
            default -> null;
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "write_video_document" -> ctx.writeDocument(a);
            case "check_video_document" -> check(ctx, a);
            case "show_draft" -> {
                Map<String, Object> d = ctx.draft(Util.str(a, AutopilotKeys.DRAFT_ID));
                yield d == null ? AutopilotTools.Out.err("No draft " + Util.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.") : AutopilotTools.Out.ok(AutopilotTools.part(Json.pretty(d), a));
            }
            default -> AutopilotTools.Out.err("No tool " + name);
        };
    }

    private static AutopilotTools.Out check(AutopilotContext ctx, Map<String, Object> a) throws IOException {
        // (2026-12-24, found testing: a review step, which has no draft of its own, asked to check the video itself) a video is checked by its warnings
        String asked = Util.str(a, AutopilotKeys.DRAFT_ID).isBlank() ? Util.str(a, Keys.VIDEO_ID) : Util.str(a, AutopilotKeys.DRAFT_ID);
        if (asked.startsWith("r-") && ctx.draft(asked) == null) {
            if (AutopilotTools.api("GET", null, "reels", asked).status() != 200) return AutopilotTools.Out.err("No video " + asked + ".");
            String notes = AutopilotWarnings.all(AutopilotWarnings.fetch(asked));
            return AutopilotTools.Out.ok(asked + " is a video, not a draft: its document was checked when it was made. " + (notes.isBlank() ? "It has no warnings now." : "Its warnings now:" + notes));
        }
        Map<String, Object> d = ctx.draft(Util.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return AutopilotTools.Out.err("No draft " + Util.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        Response r = !Util.str(a, Keys.VIDEO_ID).isBlank() ? AutopilotTools.api("POST", Util.obj(Keys.DOC, d), "reels", Util.str(a, Keys.VIDEO_ID), "import")
                : AutopilotTools.api("POST", Util.obj(Keys.PROJECT_ID, Util.str(a, Keys.PROJECT_ID), Keys.DOC, d), "reels", "import");
        return r.status() == 200 ? AutopilotTools.Out.ok(AutopilotResources.issues(Util.map(r.body()))) : AutopilotTools.Out.err(AutopilotTools.bad(r));
    }
}
