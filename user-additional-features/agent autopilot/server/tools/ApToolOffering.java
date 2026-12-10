package pixelstudios;

import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pixelstudios.ApTools.*;
import pixelstudios.ApChat.*;
import static pixelstudios.ApTools.*;
import static pixelstudios.ApChat.*;
import static pixelstudios.ApRouteTools.*;
import static pixelstudios.ApResources.*;
import static pixelstudios.ApDocFixes.*;
import static pixelstudios.ApOwnerActions.*;
import static pixelstudios.ApPrompt.*;
import static pixelstudios.ApWriteDocument.*;
import static pixelstudios.ApSpending.*;
import static pixelstudios.ApTurn.*;
import static pixelstudios.ApPageJobs.*;

/** Auto-pilot: which tools there are (from the installed groups) and which a chat is offered; load_tools. */
final class ApToolOffering {
    private ApToolOffering() {}

    /** The groups' folders that are installed (an add-on with a problem, e.g. not built, doesn't count). */
    static List<Part> parts() {
        List<Part> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.problem() == null && a.server() instanceof Part p) out.add(p);
        return out;
    }
    static List<Tool> tools() {
        List<Tool> out = new ArrayList<>();
        for (Part p : parts()) out.addAll(p.tools());
        if (!out.isEmpty()) out.add(LOAD);
        return out;
    }
    /** Groups that have at least one tool installed. */
    static Set<String> installed() {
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
    static List<Group> loadable(Map<String, Object> settings) {
        Set<String> have = installed();
        List<Group> out = new ArrayList<>();
        for (Group g : GROUPS) if (!CORE.contains(g.id()) && have.contains(g.id()) && !U.str(U.map(settings.get("permissions")), g.id()).equals("never")
                && !(U.str(U.map(settings.get("permissions")), g.id()).isEmpty() && g.mode().equals("never"))) out.add(g);
        return out;
    }

    /** The "More tools" lines for the chat model's instructions. */
    static String moreTools(Map<String, Object> settings, List<Object> loaded) {
        StringBuilder b = new StringBuilder();
        for (Group g : loadable(settings)) b.append("- ").append(g.id()).append(loaded.contains(g.id()) ? " (loaded)" : "").append(": ").append(g.name()).append(". ").append(g.what()).append("\n");
        return b.toString();
    }

    static Out loadTools(ApChat.Ctx ctx, Map<String, Object> a) {
        Map<String, Object> s = ApData.settings();
        List<String> ok = new ArrayList<>(), bad = new ArrayList<>();
        Set<String> can = new LinkedHashSet<>();
        for (Group g : loadable(s)) can.add(g.id());
        List<Object> loaded = U.list(ctx.c.get("tool_groups"));
        for (Object o : U.list(a.get("groups"))) { String g = String.valueOf(o).strip(); if (can.contains(g)) { if (!loaded.contains(g)) loaded.add(g); ok.add(g); } else bad.add(g); }
        ctx.c.put("tool_groups", new ArrayList<>(loaded));
        List<String> names = new ArrayList<>();
        for (Tool t : tools()) if (ok.contains(t.group())) names.add(t.name());
        // (2026-12-09) say plainly why a group can't be loaded: its folder isn't installed, the owner switched it off, or no such group
        Set<String> have = installed();
        List<String> why = new ArrayList<>();
        for (String g : bad) {
            Group known = null;
            for (Group x : GROUPS) if (x.id().equals(g)) known = x;
            why.add(known == null ? g + ": no such group"
                    : CORE.contains(g) && have.contains(g) ? g + ": already yours"
                    : !have.contains(g) ? g + " (" + known.name() + "): not installed in this studio, so its tools aren't available; tell the owner it would need adding"
                    : g + " (" + known.name() + "): switched off by the owner");
        }
        String whyText = String.join("; ", why);
        return ok.isEmpty() ? Out.err("Can't load " + whyText + ". You can load: " + can + ".")
                : Out.ok("Loaded " + ok + (bad.isEmpty() ? "" : " (not " + whyText + ")") + ". Their tools are yours from your next step: " + String.join(", ", names) + ".");
    }
    static Part partOf(String tool) {
        for (Part p : parts()) for (Tool t : p.tools()) if (t.name().equals(tool)) return p;
        return null;
    }

    static Tool tool(String name) { for (Tool t : tools()) if (t.name().equals(name)) return t; return null; }

    /** allowed | ask | never for a tool: its own setting, else its group's. The pause switch makes every tool wait. */
    static String mode(Map<String, Object> settings, Tool t) {
        if (t == LOAD) return "allowed";
        Map<String, Object> perm = U.map(settings.get("permissions"));
        String own = U.str(perm, "tool:" + t.name());
        String m = List.of("allowed", "ask", "never").contains(own) ? own : U.str(perm, t.group());
        return List.of("allowed", "ask", "never").contains(m) ? m : GROUP_DEFAULTS.getOrDefault(t.group(), "ask");
    }

    /** The tools offered to the model: every installed one not set to never. */
    static List<Map<String, Object>> offered(Map<String, Object> settings) { return offered(settings, null); }

    /** loaded: the groups this chat loaded (null = every group, as before). */
    static List<Map<String, Object>> offered(Map<String, Object> settings, List<Object> loaded) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Tool t : tools()) {
            if (mode(settings, t).equals("never")) continue;
            if (loaded != null && t != LOAD && !CORE.contains(t.group()) && !loaded.contains(t.group())) continue;
            if (loaded == null && t == LOAD) continue;
            out.add(U.obj("name", t.name(), "description", t.description(), "schema", t.schema()));
        }
        return out;
    }

    /** A one-line description of a call for the chat ("Imported a draft into video r-1a2b3c"). */
    static String summary(String name, Map<String, Object> a) {
        Part p = partOf(name);
        String s = p == null ? null : p.summary(name, a);
        return s == null ? name : s;
    }
}
