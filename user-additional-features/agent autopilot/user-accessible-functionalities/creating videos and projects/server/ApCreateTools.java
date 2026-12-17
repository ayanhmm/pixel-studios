package pixelstudios.addons.autopilot.creating;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApDocFixes;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.addons.autopilot.tools.ApWarnings;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: creating videos and projects (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApCreateTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("create_video", "creating", "Make a new video in a project from a draft (after checking it). choices: issue id → choice, for issues you want fixed otherwise than the default.", ApTools.schema("draft_id", "string", "The draft", true, "project_id", "string", "The project", true, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new ApTools.Tool("start_video", "creating", "Make an empty video in a project, to build it step by step (step_guide): cards, audio, then scenes one at a time. To make a whole video at once, write a draft and use create_video.", ApTools.schema("project_id", "string", "The project", true, "title", "string", "The video's title", true)),
        new ApTools.Tool("update_video", "creating", "Import a draft into an existing video (mode update: change matching scenes and add new ones; append: add scenes at the end). The video as it was is kept so this chat can be reverted.", ApTools.schema("draft_id", "string", "The draft", true, "video_id", "string", "The video", true, "mode", "string", "update (default) or append", false, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new ApTools.Tool("create_project", "creating", "Make a new project from a project document (format pixel-studios-project; see read_guide video-json.md → A whole new project). Checked first; made when it has no blocking issue.", ApTools.schema("document_json", "string", "The project document as JSON", true, "apply", "boolean", "false = only check (default true)", false)),
        // (2026-12-17) its own undo, for when a change made things worse
        new ApTools.Tool("undo_turn", "creating", "Undo everything your answer to the owner's message did: the videos it changed go back to how they were before it, and the videos, projects and pictures it made go to Recently deleted. Use it when your changes made a video worse (a regression) and fixing forward is harder; which = this (default: what you did since the owner's last message) or previous (what you did for the message before it). Say in your report what you undid.", ApTools.schema("which", "string", "this (default) or previous", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String d = U.str(a, AutopilotKeys.DRAFT_ID);
        return switch (name) {
            case "create_video" -> "Made a video from draft " + d + " in project " + U.str(a, Keys.PROJECT_ID);
            case "update_video" -> "Imported draft " + d + " into video " + U.str(a, Keys.VIDEO_ID);
            case "undo_turn" -> U.str(a, "which").equals("previous") ? "Undid what it did for the message before" : "Undid what it did for this message";
            case "start_video" -> "Made an empty video “" + U.cut(U.str(a, Keys.TITLE), 60) + "” in project " + U.str(a, Keys.PROJECT_ID);
            case "create_project" -> U.truthy(a, Keys.APPLY) || !a.containsKey(Keys.APPLY) ? "Made a project" : "Checked a project document";
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "create_video" -> createVideo(ctx, a);
            case "update_video" -> updateVideo(ctx, a);
            case "start_video" -> startVideo(a);
            case "undo_turn" -> ctx.undoTurn(U.str(a, "which").equals("previous"));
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
        if (U.truthy(a, AutopilotKeys.AS_IS)) return null;
        String noCover = isNew ? ApDocFixes.coverNote(d, check) : ApDocFixes.coverLeftOut(check);
        String still = ApDocFixes.stillCharacters(d);
        List<String> icons = ApDocFixes.iconsIn(d);
        // (2026-12-09, found testing: casts with "talk"/"idle" in moves were left out of every scene and the video made anyway)
        List<String> casts = new ArrayList<>();
        for (String l : ApDocFixes.lossy(check)) if (l.contains("cast")) casts.add(l);
        if (still.isEmpty() && icons.isEmpty() && casts.isEmpty() && noCover.isEmpty()) return null;
        return "Not made yet:" + still + noCover + (casts.isEmpty() ? "" : " The check would leave out these casts (the characters wouldn't move): " + String.join(" | ", casts) + ".") + (icons.isEmpty() ? "" : " It uses emoji-like icon pictures the owner doesn't want: " + String.join(", ", icons) + ".")
                + " Fix the draft with write_video_document (draft_id + fix), then try again. Only if the owner asked for this, pass as_is: true.";
    }

    private static ApTools.Out createVideo(ApCtx ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(U.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return ApTools.Out.err("No draft " + U.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        Resp dry = ApTools.api("POST", U.obj(Keys.PROJECT_ID, U.str(a, Keys.PROJECT_ID), Keys.DOC, d), "reels", "import");
        String notYet = notYet(d, a, dry.status() == 200 ? U.map(dry.body()) : Map.of(), true);
        if (notYet != null) return ApTools.Out.err(notYet);
        Resp r = ApTools.api("POST", U.obj(Keys.PROJECT_ID, U.str(a, Keys.PROJECT_ID), Keys.DOC, d, Keys.APPLY, true, Keys.CHOICES, ApResources.choices(a)), "reels", "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        Map<String, Object> reel = U.map(U.map(r.body()).get(Keys.REEL));
        return new ApTools.Out("Made video " + U.str(reel, Keys.ID) + " (“" + U.str(reel, Keys.TITLE) + "”). " + ApResources.issues(U.map(r.body())) + ApWarnings.note(U.str(reel, Keys.ID), List.of(), null), false,
                U.obj(Keys.KIND, "video", Keys.ID, U.str(reel, Keys.ID), Keys.NAME, U.str(reel, Keys.TITLE), Keys.PROJECT, U.str(reel, Keys.PROJECT_ID), Keys.ACTION, "created"), null);
    }

    /** (2026-12-17) An empty video, for building step by step. */
    private static ApTools.Out startVideo(Map<String, Object> a) throws IOException {
        String title = U.str(a, Keys.TITLE).strip();
        if (title.isEmpty()) return ApTools.Out.err("Give the video a title.");
        Resp r = ApTools.api("POST", U.obj(Keys.PROJECT_ID, U.str(a, Keys.PROJECT_ID).strip(), Keys.TITLE, title, Keys.PROMPTS, new java.util.ArrayList<>()), "reels");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        Map<String, Object> b = U.map(r.body()), reel = U.map(b.get(Keys.REEL)).containsKey(Keys.ID) ? U.map(b.get(Keys.REEL)) : b;
        String rid = U.str(reel, Keys.ID);
        return new ApTools.Out("Made the empty video " + rid + " (“" + title + "”). Next: step_guide stage setup with video_id " + rid + " (its cards), then audio, scenes and check.", false,
                U.obj(Keys.KIND, "video", Keys.ID, rid, Keys.NAME, title, Keys.PROJECT, U.str(a, Keys.PROJECT_ID), Keys.ACTION, "created"), null);
    }

    private static ApTools.Out updateVideo(ApCtx ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(U.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return ApTools.Out.err("No draft " + U.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        String rid = U.str(a, Keys.VIDEO_ID), mode = U.str(a, Keys.MODE).equals("append") ? "append" : "update";
        Resp before = ApTools.api("GET", null, "reels", rid, "export");
        if (before.status() != 200) return ApTools.Out.err(ApTools.bad(before));
        Resp dry = ApTools.api("POST", U.obj(Keys.DOC, d, Keys.MODE, mode), "reels", rid, "import");
        String notYet = notYet(d, a, dry.status() == 200 ? U.map(dry.body()) : Map.of(), false);
        if (notYet != null) return ApTools.Out.err(notYet);
        String snap = ctx.keepSnapshot(rid, U.map(before.body()));
        List<Map<String, Object>> warnedBefore = ApWarnings.fetch(rid);
        Resp r = ApTools.api("POST", U.obj(Keys.DOC, d, Keys.APPLY, true, Keys.MODE, mode, Keys.CHOICES, ApResources.choices(a)), "reels", rid, "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        return new ApTools.Out("Imported into video " + rid + ". " + ApResources.issues(U.map(r.body())) + ApWarnings.note(rid, warnedBefore, null), false,
                U.obj(Keys.KIND, "video", Keys.ID, rid, Keys.NAME, U.str(U.map(before.body()), Keys.TITLE), Keys.ACTION, "changed", AutopilotKeys.SNAPSHOT, snap), null);
    }

    private static ApTools.Out createProject(Map<String, Object> a) throws IOException {
        Map<String, Object> doc;
        try { doc = U.map(Json.parse(U.str(a, AutopilotKeys.DOCUMENT_JSON))); } catch (RuntimeException e) { return ApTools.Out.err("document_json isn't valid JSON: " + e.getMessage()); }
        boolean apply = !a.containsKey(Keys.APPLY) || U.truthy(a, Keys.APPLY);
        Resp check = ApTools.api("POST", U.obj(Keys.DOC, doc), "projects", "import");
        if (check.status() != 200) return ApTools.Out.err(ApTools.bad(check));
        if (!apply || U.truthy(U.map(check.body()), Keys.BLOCKED)) return ApTools.Out.ok((apply ? "Not made: it is blocked. " : "") + ApResources.issues(U.map(check.body())));
        Resp r = ApTools.api("POST", U.obj(Keys.DOC, doc, Keys.APPLY, true), "projects", "import");
        if (r.status() != 200) return ApTools.Out.err(ApTools.bad(r));
        Map<String, Object> p = U.map(U.map(r.body()).get(Keys.PROJECT));
        return new ApTools.Out("Made project " + U.str(p, Keys.ID) + ". " + ApResources.issues(U.map(r.body())), false, U.obj(Keys.KIND, "project", Keys.ID, U.str(p, Keys.ID), Keys.NAME, U.str(p, Keys.NAME), Keys.ACTION, "created"), null);
    }
}
