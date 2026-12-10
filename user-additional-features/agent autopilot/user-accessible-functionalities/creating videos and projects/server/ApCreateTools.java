package pixelstudios.addons.autopilot.creating;

import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.ApChat;
import pixelstudios.addons.autopilot.ApTools;
import pixelstudios.addons.autopilot.tools.ApDocFixes;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: creating videos and projects (2026-12-09, Ayan). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApCreateTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("create_video", "creating", "Make a new video in a project from a draft (after checking it). choices: issue id → choice, for issues you want fixed otherwise than the default.", ApTools.schema("draft_id", "string", "The draft", true, "project_id", "string", "The project", true, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new ApTools.Tool("update_video", "creating", "Import a draft into an existing video (mode update: change matching scenes and add new ones; append: add scenes at the end). The video as it was is kept so this chat can be reverted.", ApTools.schema("draft_id", "string", "The draft", true, "video_id", "string", "The video", true, "mode", "string", "update (default) or append", false, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new ApTools.Tool("create_project", "creating", "Make a new project from a project document (format pixel-studios-project; see read_guide video-json.md → A whole new project). Checked first; made when it has no blocking issue.", ApTools.schema("document_json", "string", "The project document as JSON", true, "apply", "boolean", "false = only check (default true)", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String d = U.str(a, "draft_id");
        return switch (name) {
            case "create_video" -> "Made a video from draft " + d + " in project " + U.str(a, "project_id");
            case "update_video" -> "Imported draft " + d + " into video " + U.str(a, "video_id");
            case "create_project" -> U.truthy(a, "apply") || !a.containsKey("apply") ? "Made a project" : "Checked a project document";
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "create_video" -> createVideo(ctx, a);
            case "update_video" -> updateVideo(ctx, a);
            case "create_project" -> createProject(a);
            default -> ApTools.Out.err("No tool " + name);
        };
    }

    /**
     * (2026-12-09, found testing: a model saw "these scenes' characters don't move" on its draft and made the video anyway,
     * six scenes of characters standing still) the owner's rules checked before a draft becomes a video: characters act and
     * no emoji-like icons, unless the owner asked for it (as_is).
     */
    static String notYet(Map<String, Object> d, Map<String, Object> a, Map<String, Object> check, boolean isNew) {
        if (U.truthy(a, "as_is")) return null;
        String noCover = isNew ? ApDocFixes.coverNote(d) : "";
        String still = ApDocFixes.stillCharacters(d);
        List<String> icons = ApDocFixes.iconsIn(d);
        // (2026-12-09, found testing: casts with "talk"/"idle" in moves were left out of every scene and the video made anyway)
        List<String> casts = new ArrayList<>();
        for (String l : ApDocFixes.lossy(check)) if (l.contains("cast")) casts.add(l);
        if (still.isEmpty() && icons.isEmpty() && casts.isEmpty() && noCover.isEmpty()) return null;
        return "Not made yet:" + still + noCover + (casts.isEmpty() ? "" : " The check would leave out these casts (the characters wouldn't move): " + String.join(" | ", casts) + ".") + (icons.isEmpty() ? "" : " It uses emoji-like icon pictures the owner doesn't want: " + String.join(", ", icons) + ".")
                + " Fix the draft with write_video_document (draft_id + fix), then try again. Only if the owner asked for this, pass as_is: true.";
    }

    private static ApTools.Out createVideo(ApChat.Ctx ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(U.str(a, "draft_id"));
        if (d == null) return ApTools.Out.err("No draft " + U.str(a, "draft_id") + " in this chat.");
        Resp dry = ApTools.api("POST", U.obj("project_id", U.str(a, "project_id"), "doc", d), "reels", "import");
        String notYet = notYet(d, a, dry.status() == 200 ? U.map(dry.body()) : Map.of(), true);
        if (notYet != null) return ApTools.Out.err(notYet);
        Resp r = ApTools.api("POST", U.obj("project_id", U.str(a, "project_id"), "doc", d, "apply", true, "choices", ApResources.choices(a)), "reels", "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        Map<String, Object> reel = U.map(U.map(r.body()).get("reel"));
        return new ApTools.Out("Made video " + U.str(reel, "id") + " (“" + U.str(reel, "title") + "”). " + ApResources.issues(U.map(r.body())), false,
                U.obj("kind", "video", "id", U.str(reel, "id"), "name", U.str(reel, "title"), "project", U.str(reel, "project_id"), "action", "created"), null);
    }

    private static ApTools.Out updateVideo(ApChat.Ctx ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(U.str(a, "draft_id"));
        if (d == null) return ApTools.Out.err("No draft " + U.str(a, "draft_id") + " in this chat.");
        String rid = U.str(a, "video_id"), mode = U.str(a, "mode").equals("append") ? "append" : "update";
        Resp before = ApTools.api("GET", null, "reels", rid, "export");
        if (before.status() != 200) return ApTools.Out.err(ApTools.bad(before));
        Resp dry = ApTools.api("POST", U.obj("doc", d, "mode", mode), "reels", rid, "import");
        String notYet = notYet(d, a, dry.status() == 200 ? U.map(dry.body()) : Map.of(), false);
        if (notYet != null) return ApTools.Out.err(notYet);
        String snap = ctx.keepSnapshot(rid, U.map(before.body()));
        Resp r = ApTools.api("POST", U.obj("doc", d, "apply", true, "mode", mode, "choices", ApResources.choices(a)), "reels", rid, "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        return new ApTools.Out("Imported into video " + rid + ". " + ApResources.issues(U.map(r.body())), false,
                U.obj("kind", "video", "id", rid, "name", U.str(U.map(before.body()), "title"), "action", "changed", "snapshot", snap), null);
    }

    private static ApTools.Out createProject(Map<String, Object> a) throws IOException {
        Map<String, Object> doc;
        try { doc = U.map(Json.parse(U.str(a, "document_json"))); } catch (RuntimeException e) { return ApTools.Out.err("document_json isn't valid JSON: " + e.getMessage()); }
        boolean apply = !a.containsKey("apply") || U.truthy(a, "apply");
        Resp check = ApTools.api("POST", U.obj("doc", doc), "projects", "import");
        if (check.status() != 200) return ApTools.Out.err(ApTools.bad(check));
        if (!apply || U.truthy(U.map(check.body()), "blocked")) return ApTools.Out.ok((apply ? "Not made: it is blocked. " : "") + ApResources.issues(U.map(check.body())));
        Resp r = ApTools.api("POST", U.obj("doc", doc, "apply", true), "projects", "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        Map<String, Object> p = U.map(U.map(r.body()).get("project"));
        return new ApTools.Out("Made project " + U.str(p, "id") + ". " + ApResources.issues(U.map(r.body())), false, U.obj("kind", "project", "id", U.str(p, "id"), "name", U.str(p, "name"), "action", "created"), null);
    }
}
