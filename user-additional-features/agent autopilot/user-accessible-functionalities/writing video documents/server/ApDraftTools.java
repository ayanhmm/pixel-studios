package pixelstudios.addons.autopilot.drafts;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: writing video documents (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApDraftTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("write_video_document", "drafting", "Have the writing model write a whole video document (title, script, setup, scenes…) from a brief, following the format and the owner's rules. It is checked against the project and kept as a draft (draft id); nothing is made yet. Give a fix to change an existing draft.", ApTools.schema("project_id", "string", "The project it is for", true, "brief", "string", "What the video is: topic, length, characters, style, anything the owner said", true, "draft_id", "string", "An existing draft to change instead", false, "fix", "string", "What to change in that draft", false, "video_id", "string", "An existing video to start from (its document is the starting point)", false)),
        new ApTools.Tool("check_video_document", "drafting", "Check a draft against a project (new video) or an existing video, without changing anything: the summary and every issue with its default fix.", ApTools.schema("draft_id", "string", "The draft", true, "project_id", "string", "For a new video: the project", false, "video_id", "string", "For an existing video: its id", false)),
        new ApTools.Tool("show_draft", "drafting", "Read a draft's JSON (long ones in parts).", ApTools.schema("draft_id", "string", "The draft", true, "part", "integer", "Which part (1, 2…)", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String d = U.str(a, AutopilotKeys.DRAFT_ID);
        return switch (name) {
            case "write_video_document" -> d.isEmpty() ? "Wrote a video document for project " + U.str(a, Keys.PROJECT_ID) : "Changed draft " + d;
            case "check_video_document" -> "Checked draft " + d;
            case "show_draft" -> "Read draft " + d;
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "write_video_document" -> ctx.writeDocument(a);
            case "check_video_document" -> check(ctx, a);
            case "show_draft" -> {
                Map<String, Object> d = ctx.draft(U.str(a, AutopilotKeys.DRAFT_ID));
                yield d == null ? ApTools.Out.err("No draft " + U.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.") : ApTools.Out.ok(ApTools.part(Json.pretty(d), a));
            }
            default -> ApTools.Out.err("No tool " + name);
        };
    }

    private static ApTools.Out check(ApCtx ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(U.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return ApTools.Out.err("No draft " + U.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        Resp r = !U.str(a, Keys.VIDEO_ID).isBlank() ? ApTools.api("POST", U.obj(Keys.DOC, d), "reels", U.str(a, Keys.VIDEO_ID), "import")
                : ApTools.api("POST", U.obj(Keys.PROJECT_ID, U.str(a, Keys.PROJECT_ID), Keys.DOC, d), "reels", "import");
        return r.status() == 200 ? ApTools.Out.ok(ApResources.issues(U.map(r.body()))) : ApTools.Out.err(ApTools.bad(r));
    }
}
