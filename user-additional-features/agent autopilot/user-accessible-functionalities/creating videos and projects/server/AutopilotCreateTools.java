package pixelstudios.addons.autopilot.creating;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.AutopilotWarnings;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: creating videos and projects (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 */
public final class AutopilotCreateTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("create_video", "creating", "Make a new video in a project from a draft (after checking it). choices: issue id → choice, for issues you want fixed otherwise than the default.", AutopilotTools.schema("draft_id", "string", "The draft", true, "project_id", "string", "The project", true, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new AutopilotTools.Tool("start_video", "creating", "Make an empty video in a project, to build with step_guide.", AutopilotTools.schema("project_id", "string", "The project", true, "title", "string", "The video's title", true)),
        new AutopilotTools.Tool("update_video", "creating", "Import a draft into an existing video (mode update: change matching scenes and add new ones; append: add scenes at the end). The video as it was is kept so this chat can be reverted.", AutopilotTools.schema("draft_id", "string", "The draft", true, "video_id", "string", "The video", true, "mode", "string", "update (default) or append", false, "choices_json", "string", "Optional JSON object of issue id → choice", false, "as_is", "boolean", "true only when the owner asked for still characters or an emoji-like icon picture", false)),
        new AutopilotTools.Tool("create_project", "creating", "Make a new project from a project document (format pixel-studios-project; see read_guide video-json.md → A whole new project). Checked first; made when it has no blocking issue.", AutopilotTools.schema("document_json", "string", "The project document as JSON", true, "apply", "boolean", "false = only check (default true)", false)),
        // (2026-12-17) its own undo, for when a change made things worse
        new AutopilotTools.Tool("undo_turn", "creating", "Undo what you did for the owner's last message (which: this) or the one before (previous): changed videos go back, what you made goes to Recently deleted. For a regression that's harder to fix forward; say what you undid.", AutopilotTools.schema("which", "string", "this (default) or previous", false)));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        String d = Util.str(a, AutopilotKeys.DRAFT_ID);
        return switch (name) {
            case "create_video" -> "Made a video from draft " + d + " in project " + Util.str(a, Keys.PROJECT_ID);
            case "update_video" -> "Imported draft " + d + " into video " + Util.str(a, Keys.VIDEO_ID);
            case "undo_turn" -> Util.str(a, "which").equals("previous") ? "Undid what it did for the message before" : "Undid what it did for this message";
            case "start_video" -> "Made an empty video “" + Util.cut(Util.str(a, Keys.TITLE), 60) + "” in project " + Util.str(a, Keys.PROJECT_ID);
            case "create_project" -> Util.truthy(a, Keys.APPLY) || !a.containsKey(Keys.APPLY) ? "Made a project" : "Checked a project document";
            default -> null;
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "create_video" -> createVideo(ctx, a);
            case "update_video" -> updateVideo(ctx, a);
            case "start_video" -> startVideo(a);
            case "undo_turn" -> ctx.undoTurn(Util.str(a, "which").equals("previous"));
            case "create_project" -> createProject(a);
            default -> AutopilotTools.Out.err("No tool " + name);
        };
    }

    /**
     * (2026-12-09, found testing: a model saw "these scenes' characters don't move" on its draft and made the video anyway,
     * six scenes of characters standing still) the owner's rules checked before a draft becomes a video: characters act and
     * no emoji-like icons, unless the owner asked for it (as_is).
     */
    static String notYet(Map<String, Object> d, Map<String, Object> a, Map<String, Object> check, boolean isNew) {
        if (Util.truthy(a, AutopilotKeys.AS_IS)) return null;
        String noCover = isNew ? AutopilotDocumentFixes.coverNote(d, check) : AutopilotDocumentFixes.coverLeftOut(check);
        String still = AutopilotDocumentFixes.stillCharacters(d);
        List<String> icons = AutopilotDocumentFixes.iconsIn(d);
        // (2026-12-09, found testing: casts with "talk"/"idle" in moves were left out of every scene and the video made anyway)
        List<String> casts = new ArrayList<>();
        for (String l : AutopilotDocumentFixes.lossy(check)) if (l.contains("cast")) casts.add(l);
        // (2026-12-24, found in the owner's videos: a character that is one black shape stood in every scene)
        List<String> broken = AutopilotDocumentFixes.brokenIn(d);
        if (!broken.isEmpty()) return "Not made yet: these pictures' drawings are broken and come out as a black shape: " + String.join(", ", broken)
                + ". Draw each again (change_drawing on it, or compose_from_shapes for a new one), or use another Catalog picture, then change the draft with write_video_document (draft_id + fix) if its cards change.";
        if (still.isEmpty() && icons.isEmpty() && casts.isEmpty() && noCover.isEmpty()) return null;
        return "Not made yet:" + still + noCover + (casts.isEmpty() ? "" : " The check would leave out these casts (the characters wouldn't move): " + String.join(" | ", casts) + ".") + (icons.isEmpty() ? "" : " It uses emoji-like icon pictures the owner doesn't want: " + String.join(", ", icons) + ".")
                + " Fix the draft with write_video_document (draft_id + fix), then try again. Only if the owner asked for this, pass as_is: true.";
    }

    private static AutopilotTools.Out createVideo(AutopilotContext ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(Util.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return AutopilotTools.Out.err("No draft " + Util.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        String madeFrom = madeFrom(ctx, Util.str(a, AutopilotKeys.DRAFT_ID));
        if (madeFrom != null) return AutopilotTools.Out.err("Draft " + Util.str(a, AutopilotKeys.DRAFT_ID) + " already made video " + madeFrom
                + " in this chat. Change that one with update_video (draft_id + video_id " + madeFrom + "), or its scenes with change_scene; a second video from the same draft would be a copy.");
        Response dry = AutopilotTools.api("POST", Util.obj(Keys.PROJECT_ID, Util.str(a, Keys.PROJECT_ID), Keys.DOC, d), "reels", "import");
        String notYet = notYet(d, a, dry.status() == 200 ? Util.map(dry.body()) : Map.of(), true);
        if (notYet != null) return AutopilotTools.Out.err(notYet);
        Response r = AutopilotTools.api("POST", Util.obj(Keys.PROJECT_ID, Util.str(a, Keys.PROJECT_ID), Keys.DOC, d, Keys.APPLY, true, Keys.CHOICES, AutopilotResources.choices(a)), "reels", "import");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        Map<String, Object> reel = Util.map(Util.map(r.body()).get(Keys.REEL));
        return new AutopilotTools.Out("Made video " + Util.str(reel, Keys.ID) + " (“" + Util.str(reel, Keys.TITLE) + "”). " + AutopilotResources.issues(Util.map(r.body())) + AutopilotWarnings.note(Util.str(reel, Keys.ID), List.of(), null), false,
                Util.obj(Keys.KIND, "video", Keys.ID, Util.str(reel, Keys.ID), Keys.NAME, Util.str(reel, Keys.TITLE), Keys.PROJECT, Util.str(reel, Keys.PROJECT_ID), Keys.ACTION, "created", AutopilotKeys.DRAFT_ID, Util.str(a, AutopilotKeys.DRAFT_ID)), null);
    }

    /**
     * (2026-12-22, a starter workflow run on the owner's Mac) a model that got stuck on a video's warnings called create_video
     * again with the same draft, and the project got a second, identical video: the video this chat already made from that
     * draft, while it is still there (not deleted since), or null.
     */
    static String madeFrom(AutopilotContext ctx, String draft) throws IOException {
        for (Map<String, Object> m : Util.maps(ctx.c.get(Keys.MADE)))
            if ("created".equals(Util.str(m, Keys.ACTION)) && "video".equals(Util.str(m, Keys.KIND)) && !draft.isBlank() && draft.equals(Util.str(m, AutopilotKeys.DRAFT_ID))
                    && AutopilotTools.api("GET", null, "reels", Util.str(m, Keys.ID)).status() == 200) return Util.str(m, Keys.ID);
        return null;
    }

    /** (2026-12-17) An empty video, for building step by step. */
    private static AutopilotTools.Out startVideo(Map<String, Object> a) throws IOException {
        String title = Util.str(a, Keys.TITLE).strip();
        if (title.isEmpty()) return AutopilotTools.Out.err("Give the video a title.");
        Response r = AutopilotTools.api("POST", Util.obj(Keys.PROJECT_ID, Util.str(a, Keys.PROJECT_ID).strip(), Keys.TITLE, title, Keys.PROMPTS, new java.util.ArrayList<>()), "reels");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        Map<String, Object> b = Util.map(r.body()), reel = Util.map(b.get(Keys.REEL)).containsKey(Keys.ID) ? Util.map(b.get(Keys.REEL)) : b;
        String rid = Util.str(reel, Keys.ID);
        return new AutopilotTools.Out("Made the empty video " + rid + " (“" + title + "”). Next: step_guide stage setup with video_id " + rid + " (its cards), then audio, scenes and check.", false,
                Util.obj(Keys.KIND, "video", Keys.ID, rid, Keys.NAME, title, Keys.PROJECT, Util.str(a, Keys.PROJECT_ID), Keys.ACTION, "created"), null);
    }

    private static AutopilotTools.Out updateVideo(AutopilotContext ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> d = ctx.draft(Util.str(a, AutopilotKeys.DRAFT_ID));
        if (d == null) return AutopilotTools.Out.err("No draft " + Util.str(a, AutopilotKeys.DRAFT_ID) + " in this chat.");
        String rid = Util.str(a, Keys.VIDEO_ID), mode = Util.str(a, Keys.MODE).equals("append") ? "append" : "update";
        Response before = AutopilotTools.api("GET", null, "reels", rid, "export");
        if (before.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(before));
        Response dry = AutopilotTools.api("POST", Util.obj(Keys.DOC, d, Keys.MODE, mode), "reels", rid, "import");
        String notYet = notYet(d, a, dry.status() == 200 ? Util.map(dry.body()) : Map.of(), false);
        if (notYet != null) return AutopilotTools.Out.err(notYet);
        String snap = ctx.keepSnapshot(rid, Util.map(before.body()));
        List<Map<String, Object>> warnedBefore = AutopilotWarnings.fetch(rid);
        Response r = AutopilotTools.api("POST", Util.obj(Keys.DOC, d, Keys.APPLY, true, Keys.MODE, mode, Keys.CHOICES, AutopilotResources.choices(a)), "reels", rid, "import");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        return new AutopilotTools.Out("Imported into video " + rid + ". " + AutopilotResources.issues(Util.map(r.body())) + AutopilotWarnings.note(rid, warnedBefore, null), false,
                Util.obj(Keys.KIND, "video", Keys.ID, rid, Keys.NAME, Util.str(Util.map(before.body()), Keys.TITLE), Keys.ACTION, "changed", AutopilotKeys.SNAPSHOT, snap), null);
    }

    private static AutopilotTools.Out createProject(Map<String, Object> a) throws IOException {
        Map<String, Object> doc;
        try { doc = Util.map(Json.parse(Util.str(a, AutopilotKeys.DOCUMENT_JSON))); } catch (RuntimeException e) { return AutopilotTools.Out.err("document_json isn't valid JSON: " + e.getMessage()); }
        boolean apply = !a.containsKey(Keys.APPLY) || Util.truthy(a, Keys.APPLY);
        Response check = AutopilotTools.api("POST", Util.obj(Keys.DOC, doc), "projects", "import");
        if (check.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(check));
        if (!apply || Util.truthy(Util.map(check.body()), Keys.BLOCKED)) return AutopilotTools.Out.ok((apply ? "Not made: it is blocked. " : "") + AutopilotResources.issues(Util.map(check.body())));
        Response r = AutopilotTools.api("POST", Util.obj(Keys.DOC, doc, Keys.APPLY, true), "projects", "import");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        Map<String, Object> p = Util.map(Util.map(r.body()).get(Keys.PROJECT));
        return new AutopilotTools.Out("Made project " + Util.str(p, Keys.ID) + ". " + AutopilotResources.issues(Util.map(r.body())), false, Util.obj(Keys.KIND, "project", Keys.ID, Util.str(p, Keys.ID), Keys.NAME, Util.str(p, Keys.NAME), Keys.ACTION, "created"), null);
    }
}
