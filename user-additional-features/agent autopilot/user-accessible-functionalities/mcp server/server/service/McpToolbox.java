package pixelstudios.addons.autopilot.mcp.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.chat.AutopilotPageJobs;
import pixelstudios.addons.autopilot.chat.AutopilotPageRunner;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.mcp.dao.McpData;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Tool;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which of Auto-pilot's tools an AI assistant is offered over MCP, and running one (2026-12-24, the owner: "a thin
 * adapter offering Auto-pilot's existing studio tools over MCP"). A tool is offered when its group is one the owner
 * picked for the MCP server, its folder is installed, and Settings → Permissions has it at Allowed: MCP has no card to
 * ask on, so Ask me and Never both keep it back. The first version covers reading and editing; building, deleting,
 * drawing and the rest stay with Auto-pilot's own chats for now, and publishing never comes. (2026-12-26, the owner:
 * "yes, add them") The 3D tools too: what a studio page has to draw is made by an open Auto-pilot tab or the hidden page,
 * as for a chat, and the call waits for it.
 */
public final class McpToolbox {
    private McpToolbox() {}

    /** The groups the MCP server can offer in this first version (2026-12-24, the owner: read and edit first). */
    public static final List<String> GROUPS = List.copyOf(both());
    private static List<String> both() { List<String> g = new ArrayList<>(McpData.READ_GROUPS); g.addAll(McpData.EDIT_GROUPS); g.addAll(McpData.BUILD_GROUPS); return g; }

    /** Tools of those groups that need an Auto-pilot chat (its models, its open page, its turns), with why. */
    static final Map<String, String> HELD_BACK = Map.of(
            "load_tools", "every tool the owner allows is offered from the start",
            "finish_step", "only a workflow's step hands over output",
            "next_line", "only a workflow's step reads line by line",
            "ask_guides", "it asks one of Auto-pilot's models; read the guide with read_guide instead",
            "write_video_document", "it has Auto-pilot's writing model write the document; write it yourself and keep it with save_draft",
            "review_video", "it has one of Auto-pilot's models watch the video; read check_built_video or build_status instead",
            "undo_turn", "it undoes one of an Auto-pilot chat's turns");

    private static final String DOCUMENT = "document";

    /** Groups whose tools change nothing. */
    static final Set<String> READ_ONLY = Set.of("reading", "guides", "pictures", "look3d");

    /** MCP's own tool: a document the assistant wrote, kept as a draft of its session (the writing model does this in a chat). */
    static final Tool SAVE_DRAFT = new Tool("save_draft", "drafting",
            "Keep a video document you wrote (the JSON format read_guide video-json.md describes) as a draft of this session, and get its draft id for "
            + "check_video_document, create_video and update_video. Nothing is made yet. Give draft_id to replace a draft of this session.",
            AutopilotTools.schema("document", "object", "The whole video document (title, script, setup, scenes…)", true, "draft_id", "string", "A draft of this session to replace", false));

    /** The tools offered now, in Auto-pilot's own order (save_draft after the drafting group's). */
    public static List<Tool> offered() {
        Map<String, Object> ap = AutopilotData.settings();
        Set<String> chosen = new LinkedHashSet<>(McpData.groups(McpData.settings()));
        List<Tool> out = new ArrayList<>();
        for (Tool t : AutopilotToolOffering.tools()) {
            if (HELD_BACK.containsKey(t.name()) || !GROUPS.contains(t.group()) || !chosen.contains(t.group())) continue;
            if (AutopilotToolOffering.mode(ap, t).equals("allowed")) out.add(t);
        }
        if (chosen.contains("drafting") && AutopilotToolOffering.installed().contains("drafting") && AutopilotToolOffering.mode(ap, SAVE_DRAFT).equals("allowed")) {
            int at = 0;
            for (int i = 0; i < out.size(); i++) if (out.get(i).group().equals("drafting")) at = i + 1;
            out.add(at, SAVE_DRAFT);
        }
        return out;
    }

    /** Why a tool isn't offered (the assistant asked for one it wasn't given), for its error. */
    static String whyNot(String name) {
        if (HELD_BACK.containsKey(name)) return name + " isn't offered over MCP: " + HELD_BACK.get(name) + ".";
        Tool t = name.equals(SAVE_DRAFT.name()) ? SAVE_DRAFT : AutopilotToolOffering.tool(name);
        if (t == null) return "There is no tool " + name + " in this studio.";
        if (!GROUPS.contains(t.group())) return name + " is in a group the MCP server doesn't offer yet (" + t.group() + "): ask the owner to use Auto-pilot for it.";
        if (!McpData.groups(McpData.settings()).contains(t.group())) return name + "'s group (" + t.group() + ") is switched off for MCP in Site Settings → Auto-pilot → MCP server.";
        String m = AutopilotToolOffering.mode(AutopilotData.settings(), t);
        return name + " is set to " + (m.equals("ask") ? "Ask me" : "Never") + " in Site Settings → Auto-pilot → Permissions; over MCP only Allowed tools are offered.";
    }

    /** A tool as MCP's tools/list gives it. */
    static Map<String, Object> definition(Tool t) {
        boolean ro = READ_ONLY.contains(t.group());
        return Util.obj(Keys.NAME, t.name(), "description", t.description(), "inputSchema", t.schema(),
                "annotations", Util.obj("readOnlyHint", ro, "destructiveHint", false, "openWorldHint", false));
    }

    public static List<Map<String, Object>> definitions() { return offered().stream().map(McpToolbox::definition).toList(); }

    /** One call, as tools/call asks it. One call at a time per session. */
    static AutopilotTools.Out call(McpSessionContext s, String name, Map<String, Object> args) {
        if (Util.truthy(AutopilotData.settings(), AutopilotKeys.PAUSED))
            return AutopilotTools.Out.err("Auto-pilot is paused in this studio (Site Settings → Auto-pilot → General), so its tools wait too. Ask the owner to turn it back on.");
        synchronized (s) {
            if (name.equals(SAVE_DRAFT.name())) return saveDraft(s, args);
            AutopilotTools.Out o = AutopilotTools.run(s, name, args);
            if (o.pageJob() != null && QUEUED.contains(Util.str(o.pageJob(), Keys.KIND))) return queued(s, AutopilotPageJobs.askOutside(s.c, o.pageJob()), o.text());
            if (o.pageJob() != null) return made(s, AutopilotPageJobs.askOutside(s.c, o.pageJob()));
            s.record(o.made(), Util.str(args, AutopilotKeys.DRAFT_ID));
            return o;
        }
    }

    /** (2027-01-01, the owner: "A build answers at once with a job") page jobs that take minutes: not waited for. */
    static final Set<String> QUEUED = Set.of("build");

    /** A build asked of the hidden page or an open tab: answered at once, with the job, and whether a page can take it now. */
    private static AutopilotTools.Out queued(McpSessionContext s, String job, String said) {
        Map<String, Object> st = AutopilotPageRunner.status();
        String problem = Util.str(st, Keys.PROBLEM);
        String where = !Util.truthy(st, Keys.ON) ? " The hidden page is switched off in this studio (Site Settings → Auto-pilot), so nothing is made until the owner opens Auto-pilot in a browser."
                : !Util.truthy(st, pixelstudios.addons.autopilot.api.AutopilotKeys.CHROME) ? " Google Chrome isn't on this computer, so the hidden page can't open: nothing is made until the owner opens Auto-pilot in a browser."
                : problem.isBlank() ? "" : " " + problem;
        return AutopilotTools.Out.ok("Job " + job + ": " + said + " It runs on its own: call wait_for_page_jobs or build_status for how it went; don't ask for it again." + where);
    }

    /** Waits for a page to make it: long enough for most things, not so long that the assistant gives up on the call. */
    private static AutopilotTools.Out made(McpSessionContext s, String job) {
        long until = System.currentTimeMillis() + McpSessionContext.WAIT_MS;
        while (System.currentTimeMillis() < until) {
            Map<String, Object> j = AutopilotPageJobs.outsideJob(s.c, job);
            String state = Util.str(j, Keys.STATE), said = Util.str(j, "said");
            if (state.equals("failed")) return AutopilotTools.Out.err(said);
            if (state.equals("done")) return AutopilotTools.Out.ok(said + (Util.truthy(j, "model") ? " Check it: look_at_3d_object shows it from several sides." : ""));
            try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return AutopilotTools.Out.err("Interrupted."); }
        }
        String problem = Util.str(AutopilotPageRunner.status(), Keys.PROBLEM);
        return AutopilotTools.Out.ok("It is still being made by a studio page (this takes a minute or two). Call wait_for_page_jobs for its result; don't ask for it again."
                + (Util.truthy(AutopilotPageRunner.status(), Keys.ON) ? "" : " The hidden page is switched off in this studio, so it waits until the owner opens Auto-pilot.") + (problem.isBlank() ? "" : " " + problem));
    }

    private static AutopilotTools.Out saveDraft(McpSessionContext s, Map<String, Object> a) {
        Object d = a.get(DOCUMENT);
        if (d instanceof String text) try { d = Json.parse(text); } catch (RuntimeException e) { return AutopilotTools.Out.err("document isn't readable JSON: " + e.getMessage()); }
        if (!(d instanceof Map<?, ?>) || Util.map(d).isEmpty()) return AutopilotTools.Out.err("Give document: the whole video document as a JSON object (read_guide video-json.md).");
        Map<String, Object> doc = new LinkedHashMap<>(Util.map(d));
        String id = s.keepDraft(doc, Util.str(a, AutopilotKeys.DRAFT_ID).strip());
        int scenes = Math.max(Util.list(doc.get(Keys.SCENES)).size(), Util.list(doc.get(Keys.CLIPS)).size());
        return AutopilotTools.Out.ok("Draft " + id + ": “" + Util.str(doc, Keys.TITLE) + "”, " + scenes + " scenes. Nothing is made yet: check it with check_video_document (draft_id " + id
                + " and the project_id or video_id), then create_video or update_video.");
    }

    /** For the settings panel: every Auto-pilot group, whether MCP can offer it, is offering it, and how many of its tools. */
    public static List<Map<String, Object>> groupStates() {
        Map<String, Object> ap = AutopilotData.settings();
        Set<String> have = AutopilotToolOffering.installed(), chosen = new LinkedHashSet<>(McpData.groups(McpData.settings()));
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Tool t : offered()) counts.merge(t.group(), 1, Integer::sum);
        List<Map<String, Object>> out = new ArrayList<>();
        for (ToolGroup g : ToolGroup.ALL) {
            String perm = Util.str(Util.map(ap.get(AutopilotKeys.PERMISSIONS)), g.id());
            out.add(Util.obj(Keys.ID, g.id(), Keys.NAME, g.name(), "what", g.what(), "over_mcp", GROUPS.contains(g.id()), "builds", McpData.BUILD_GROUPS.contains(g.id()), "installed", have.contains(g.id()),
                    "chosen", chosen.contains(g.id()), "permission", perm.isBlank() ? g.mode() : perm, "tools", (long) counts.getOrDefault(g.id(), 0)));
        }
        return out;
    }
}
