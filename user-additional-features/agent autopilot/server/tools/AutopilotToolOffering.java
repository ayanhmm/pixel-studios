package pixelstudios.addons.autopilot.tools;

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
        for (Part p : parts()) for (Tool t : p.tools()) if (AutopilotAddOnNeeds.groupUsable(t.group()) && AutopilotAddOnNeeds.usable(p, t)) out.add(t);
        if (!out.isEmpty()) out.add(LOAD);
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
    static final Tool LOAD = new Tool("load_tools", "tools", "Load more groups of tools for this chat when the task needs them (they stay loaded). The groups are listed in your instructions under “More tools”.",
            schema("groups", "array", "Group ids, e.g. [\"drawing\", \"templates\"]", true));

    /** The groups a chat can load: installed, not core, not set to never. */
    static List<ToolGroup> loadable(Map<String, Object> settings) {
        Set<String> have = installed();
        List<ToolGroup> out = new ArrayList<>();
        for (ToolGroup g : ToolGroup.ALL) if (!CORE.contains(g.id()) && have.contains(g.id()) && !Util.str(Util.map(settings.get(AutopilotKeys.PERMISSIONS)), g.id()).equals("never")
                && !(Util.str(Util.map(settings.get(AutopilotKeys.PERMISSIONS)), g.id()).isEmpty() && g.mode().equals("never"))) out.add(g);
        return out;
    }

    /** The "More tools" lines for the chat model's instructions. */
    public static String moreTools(Map<String, Object> settings) {
        StringBuilder b = new StringBuilder();
        for (ToolGroup g : loadable(settings)) b.append("- ").append(g.id()).append(": ").append(g.name()).append(". ").append(g.what()).append("\n");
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
                    : !AutopilotAddOnNeeds.missingFor(g).isEmpty() ? g + " (" + known.name() + "): needs " + AutopilotAddOnNeeds.missingFor(g) + ", which isn't installed in this studio, so its tools aren't available; tell the owner to contact the app administrator"
                    : !have.contains(g) ? g + " (" + known.name() + "): not installed in this studio, so its tools aren't available; tell the owner it would need adding"
                    : g + " (" + known.name() + "): switched off by the owner");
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

    public static Tool tool(String name) { for (Tool t : tools()) if (t.name().equals(name)) return t; return null; }

    /** allowed | ask | never for a tool: its own setting, else its group's. The pause switch makes every tool wait. */
    public static String mode(Map<String, Object> settings, Tool t) {
        if (t == LOAD) return "allowed";
        Map<String, Object> perm = Util.map(settings.get(AutopilotKeys.PERMISSIONS));
        String own = Util.str(perm, "tool:" + t.name());
        String m = List.of("allowed", "ask", "never").contains(own) ? own : Util.str(perm, t.group());
        return List.of("allowed", "ask", "never").contains(m) ? m : ToolGroup.DEFAULTS.getOrDefault(t.group(), "ask");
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

    /** A one-line description of a call for the chat ("Imported a draft into video r-1a2b3c"). */
    public static String summary(String name, Map<String, Object> a) {
        Part p = partOf(name);
        String s = p == null ? null : p.summary(name, a);
        return s == null ? name : s;
    }
}
