package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.dao.AutopilotWords;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Out;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Part;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Tool;
import static pixelstudios.addons.autopilot.tools.AutopilotTools.*;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Auto-pilot: which tools there are (from the installed groups) and which a chat is offered; load_tools. */
public final class AutopilotToolOffering {
    private AutopilotToolOffering() {}

    /** The groups' folders that are installed (an add-on with a problem, e.g. not built, doesn't count). */
    static List<Part> parts() {
        List<Part> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.problem() == null && a.server() instanceof Part p) out.add(p);
        return out;
    }
    public static List<Tool> tools() {
        List<Tool> out = new ArrayList<>();
        // (2026-12-16) a tool that works through another add-on is left out while that add-on is off or missing (AutopilotAddOnNeeds)
        // (2027-01-02) nor a tool whose words are missing from its folder's words file (the log said which at start)
        for (Part p : parts()) for (Tool t : p.tools()) if (t.description() != null && AutopilotAddOnNeeds.groupUsable(t.group()) && AutopilotAddOnNeeds.usable(p, t)) out.add(t);
        if (!out.isEmpty() && LOAD.description() != null) out.add(LOAD);
        return out;
    }
    /** Groups that have at least one tool installed (and the add-ons they work through, AutopilotAddOnNeeds). */
    public static Set<String> installed() {
        Set<String> out = new LinkedHashSet<>();
        for (Tool t : tools()) if (t != LOAD) out.add(t.group());
        return out;
    }

    /**
     * (2026-12-09, found testing on FreeLLMAPI: one question cost 467,000 tokens with 116 tools sent on every call) A chat
     * starts with the everyday groups; the rest are loaded when the task needs them (load_tools), and stay for that chat.
     */
    static final Set<String> CORE = Set.of("reading", "guides", "pictures", "drafting", "creating");
    static final Tool LOAD = AutopilotTools.tool("load_tools", "tools",
            schema("groups", "array", true));

    /**
     * (2026-12-19) A workflow's step hands its output over with this tool (only a step's chat is offered it; the output is
     * checked against the step's output schema before the next step starts).
     */
    public static final Tool FINISH = AutopilotTools.tool("finish_step", "steps",
            schema("output", "object", true, "summary", "string", false));

    /** (2026-12-27) How a workflow's step reads one of its inputs line by line (one_by_one; only such a step is offered it). */
    public static final Tool NEXT_LINE = AutopilotTools.tool("next_line", "steps",
            schema("swipe", "boolean", false, "expect", "string", false, "why", "string", false));

    /** (2026-12-19, 2026-12-21) Tools that ask the owner first even when their group is allowed, until the owner sets them themselves. */
    static final Set<String> ASK_FIRST = Set.of("run_workflow", "raise_issue");   // (2026-12-21) raising an issue sends words out of the studio

    /** The groups a chat can load: installed, not core, not set to never. */
    static List<ToolGroup> loadable(Map<String, Object> settings) {
        Set<String> have = installed();
        List<ToolGroup> out = new ArrayList<>();
        for (ToolGroup g : ToolGroup.ALL) if (!CORE.contains(g.id()) && have.contains(g.id()) && !Util.str(Util.map(settings.get(AutopilotKeys.PERMISSIONS)), g.id()).equals("never")
                && !(Util.str(Util.map(settings.get(AutopilotKeys.PERMISSIONS)), g.id()).isEmpty() && g.mode().equals("never"))
                && !(g.id().equals(AutopilotKeys.WORKFLOWS) && !Util.truthy(settings, AutopilotKeys.WORKFLOWS))) out.add(g);   // (2026-12-19) only while Workflows are on
        return out;
    }

    /** The "More tools" lines for the chat model's instructions. */
    public static String moreTools(Map<String, Object> settings) {
        StringBuilder b = new StringBuilder();
        for (ToolGroup g : loadable(settings)) b.append("- ").append(g.id()).append(": ").append(AutopilotWords.groupName(g.id())).append(". ").append(AutopilotWords.groupWhat(g.id())).append("\n");
        return b.toString();
    }

    static Out loadTools(AutopilotContext ctx, Map<String, Object> a) {
        Map<String, Object> s = AutopilotData.settings();
        List<String> ok = new ArrayList<>(), bad = new ArrayList<>();
        Set<String> can = new LinkedHashSet<>();
        for (ToolGroup g : loadable(s)) can.add(g.id());
        List<Object> loaded = Util.list(ctx.c.get(AutopilotKeys.TOOL_GROUPS));
        for (Object o : Util.list(a.get(AutopilotKeys.GROUPS))) { String g = String.valueOf(o).strip(); if (can.contains(g)) { if (!loaded.contains(g)) loaded.add(g); ok.add(g); } else bad.add(g); }
        ctx.c.put(AutopilotKeys.TOOL_GROUPS, new ArrayList<>(loaded));
        List<String> names = new ArrayList<>();
        for (Tool t : tools()) if (ok.contains(t.group())) names.add(t.name());
        // (2026-12-09) say plainly why a group can't be loaded: its folder isn't installed, the owner switched it off, or no such group
        Set<String> have = installed();
        List<String> why = new ArrayList<>();
        for (String g : bad) {
            ToolGroup known = null;
            for (ToolGroup x : ToolGroup.ALL) if (x.id().equals(g)) known = x;
            why.add(known == null ? g + ": no such group"
                    : CORE.contains(g) && have.contains(g) ? g + ": already yours"
                    : !AutopilotAddOnNeeds.missingFor(g).isEmpty() ? g + " (" + AutopilotWords.groupName(known.id()) + "): needs " + AutopilotAddOnNeeds.missingFor(g) + ", which isn't installed in this studio, so its tools aren't available; tell the owner to contact the app administrator"
                    : !have.contains(g) ? g + " (" + AutopilotWords.groupName(known.id()) + "): not installed in this studio, so its tools aren't available; tell the owner it would need adding"
                    : g.equals(AutopilotKeys.WORKFLOWS) && !Util.truthy(s, AutopilotKeys.WORKFLOWS) ? g + " (" + AutopilotWords.groupName(known.id()) + "): Workflows are off; the owner turns them on in Site Settings → Auto-pilot → Workflows"
                    : g + " (" + AutopilotWords.groupName(known.id()) + "): switched off by the owner");
        }
        String whyText = String.join("; ", why);
        return ok.isEmpty() ? Out.err("Can't load " + whyText + ". You can load: " + can + ".")
                : Out.ok("Loaded " + ok + (bad.isEmpty() ? "" : " (not " + whyText + ")") + ". Their tools are yours from your next step (added after the ones you had): " + String.join(", ", names) + ".");
    }
    static Part partOf(String tool) {
        for (Part p : parts()) for (Tool t : p.tools()) if (t.name().equals(tool)) return p;
        return null;
    }

    /** "the Film editor add-on" when a group can't work because the add-on it works through is missing, else "". */
    public static String needs(String group) { return AutopilotAddOnNeeds.missingFor(group); }

    public static Tool tool(String name) { if (FINISH.name().equals(name)) return FINISH; if (NEXT_LINE.name().equals(name)) return NEXT_LINE; for (Tool t : tools()) if (t.name().equals(name)) return t; return null; }

    /** allowed | ask | never for a tool: its own setting, else its group's. The pause switch makes every tool wait. */
    public static String mode(Map<String, Object> settings, Tool t) {
        if (t == LOAD || t == FINISH || t == NEXT_LINE) return "allowed";
        Map<String, Object> perm = Util.map(settings.get(AutopilotKeys.PERMISSIONS));
        String own = Util.str(perm, "tool:" + t.name());
        String m = List.of("allowed", "ask", "never").contains(own) ? own : Util.str(perm, t.group());
        m = List.of("allowed", "ask", "never").contains(m) ? m : ToolGroup.DEFAULTS.getOrDefault(t.group(), "ask");
        return m.equals("allowed") && own.isEmpty() && ASK_FIRST.contains(t.name()) ? "ask" : m;
    }

    /** The tools offered to the model: every installed one not set to never. */
    static List<Map<String, Object>> offered(Map<String, Object> settings) { return offered(settings, null); }

    /**
     * loaded: the groups this chat loaded (null = every group, as before). (2026-12-16, owner: model memory) The order is fixed:
     * the core tools, load_tools, then each loaded group's tools in the order the groups were loaded. Loading a group only
     * adds to the end of the list, so the definitions before it stay byte for byte as they were (a provider that remembers the
     * start of a request keeps it) and the history that follows them is the only part sent again.
     */
    public static List<Map<String, Object>> offered(Map<String, Object> settings, List<Object> loaded) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Tool> all = tools(), order = new ArrayList<>();
        if (loaded == null) order.addAll(all);
        else {
            for (Tool t : all) if (t != LOAD && CORE.contains(t.group())) order.add(t);
            if (all.contains(LOAD)) order.add(LOAD);
            for (Object g : new LinkedHashSet<>(loaded)) for (Tool t : all) if (t != LOAD && !CORE.contains(t.group()) && t.group().equals(String.valueOf(g))) order.add(t);
        }
        for (Tool t : order) {
            if (mode(settings, t).equals("never")) continue;
            if (loaded == null && t == LOAD) continue;
            out.add(Util.obj(Keys.NAME, t.name(), Keys.DESCRIPTION, t.description(), AutopilotKeys.SCHEMA, t.schema()));
        }
        return out;
    }

    /**
     * (2026-12-19) What a workflow's step is offered: only the tools of the groups it was given (never load_tools), in the
     * order of ToolGroup.ALL so the list stays the same at every call, then finish_step. The owner's Never still holds.
     */
    public static List<Map<String, Object>> offeredStep(Map<String, Object> settings, List<Object> groups) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ToolGroup g : ToolGroup.ALL) if (groups.contains(g.id())) for (Tool t : tools())
            if (t != LOAD && t.group().equals(g.id()) && !mode(settings, t).equals("never")) out.add(Util.obj(Keys.NAME, t.name(), Keys.DESCRIPTION, t.description(), AutopilotKeys.SCHEMA, t.schema()));
        if (FINISH.description() != null) out.add(Util.obj(Keys.NAME, FINISH.name(), Keys.DESCRIPTION, FINISH.description(), AutopilotKeys.SCHEMA, FINISH.schema()));
        return out;
    }

    /** Whether a step given these groups may use this tool (null: any chat that isn't a step). */
    public static boolean stepMay(List<Object> groups, Tool t) { return groups == null || t == FINISH || t == NEXT_LINE || (t != LOAD && groups.contains(t.group())); }

    /** A one-line description of a call for the chat ("Imported a draft into video r-1a2b3c"). */
    public static String summary(String name, Map<String, Object> a) {
        if (name.equals(NEXT_LINE.name())) return Util.str(a, AutopilotKeys.EXPECT).isBlank() ? "Read the first line" : (Util.truthy(a, AutopilotKeys.SWIPE) ? "Would swipe here" : "Stays") + "; expects: " + Util.cut(Util.str(a, AutopilotKeys.EXPECT), 200);
        Part p = partOf(name);
        String s = p == null ? null : p.summary(name, a);
        return s == null ? name : s;
    }
}
