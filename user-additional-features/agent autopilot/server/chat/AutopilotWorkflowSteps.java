package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotMemory;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.validation.WorkflowGraph;
import pixelstudios.addons.autopilot.validation.WorkflowOutputs;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A workflow's step as a chat (2026-12-19): the chat it runs in (its brief, its tools, its own step limit), the reminder when
 * it ends without handing over, and finish_step, the gate its output passes before the next step starts.
 */
final class AutopilotWorkflowSteps {
    private AutopilotWorkflowSteps() {}

    /** The tool groups of a step's chat, or null for an owner's own chat. */
    static List<Object> groups(Map<String, Object> c) {
        return !Util.str(c, AutopilotKeys.WF_RUN).isBlank() && c.get(AutopilotKeys.WF_GROUPS) instanceof List<?> ? Util.list(c.get(AutopilotKeys.WF_GROUPS)) : null;
    }

    static long maxSteps(Map<String, Object> c, long usual) {
        long n = (long) Util.num(Util.map(c.get(AutopilotKeys.WF_STEP)), AutopilotKeys.MAX_STEPS);
        return n > 0 ? n : usual;
    }

    /** Once per step, when it answers without having handed over its output (under the lock). */
    static String nudge(Map<String, Object> c) {
        if (groups(c) == null || c.containsKey(AutopilotKeys.WF_OUTPUT) || Util.truthy(c, AutopilotKeys.WF_NUDGED)) return null;
        c.put(AutopilotKeys.WF_NUDGED, true);
        return "This chat is one step of a workflow, and the step isn't finished until you hand over its output: call finish_step with the fields listed in your instructions. "
                + "If you can't do the task, say why in one line and hand over what you have; the next step starts only with an accepted output.";
    }

    /** finish_step: the output is checked against the step's output schema; once accepted it is what the next steps get. */
    static AutopilotTools.Out finish(Map<String, Object> c, Map<String, Object> a) {
        if (groups(c) == null) return AutopilotTools.Out.err("finish_step is only for a workflow's step, and this chat isn't one.");
        String unread = AutopilotFreshReader.unread(c);
        if (unread != null) return AutopilotTools.Out.err(unread);
        Object o = a.get(Keys.OUTPUT);
        if (o instanceof String t && t.strip().startsWith("{")) try { o = Json.parse(t.strip()); } catch (RuntimeException e) { /* refused below */ }
        if (!(o instanceof Map<?, ?>)) return AutopilotTools.Out.err("output must be an object: {field: value} with the fields your instructions list.");
        List<Map<String, Object>> schema = Util.maps(Util.map(c.get(AutopilotKeys.WF_STEP)).get(Keys.OUTPUT));
        Map<String, Object> out = Util.map(o);
        List<String> bad = WorkflowOutputs.problems(schema, out);
        if (!bad.isEmpty()) return AutopilotTools.Out.err("Not accepted: " + String.join("; ", bad) + ". Fix it and call finish_step again.");
        Map<String, Object> kept = schema.isEmpty() ? new LinkedHashMap<>() : WorkflowOutputs.keep(schema, out);
        AutopilotFreshReader.keep(c, kept);
        synchronized (AutopilotData.LOCK) {
            c.put(AutopilotKeys.WF_OUTPUT, kept);
            log(c, "note", "Handed over this step's output" + (Util.str(a, Keys.SUMMARY).isBlank() ? "" : ": " + Util.cut(Util.str(a, Keys.SUMMARY), 300)), Keys.DETAIL, Util.cut(Json.write(kept), 1500));
            AutopilotChat.save(c);
        }
        return AutopilotTools.Out.ok("Accepted: the next steps get this output as it is. End now with one short line about what this step did.");
    }

    private static void log(Map<String, Object> c, String kind, String text, Object... more) { AutopilotChat.log(c, kind, text, more); }

    /**
     * The part of a step's standing instructions about the step (called outside the lock, as the rest of them is): the step's
     * rules, its output, and the owner's guides given to it in full (read once, then kept in the chat).
     */
    static String system(Map<String, Object> c) {
        if (groups(c) == null) return "";
        Map<String, Object> st = Util.map(c.get(AutopilotKeys.WF_STEP));
        if (!c.containsKey(AutopilotKeys.WF_BRIEF)) {
            StringBuilder g = new StringBuilder();
            for (Object id : Util.list(st.get(Keys.GUIDES))) {
                try { String t = AutopilotResources.guideText(String.valueOf(id)); if (t != null) g.append("\n\n=== ").append(id).append(" ===\n\n").append(Util.cut(t, 20_000)); }
                catch (IOException | RuntimeException e) { g.append("\n\n(").append(id).append(" couldn't be read.)"); }
            }
            synchronized (AutopilotData.LOCK) { c.put(AutopilotKeys.WF_BRIEF, g.toString()); }
        }
        StringBuilder s = new StringBuilder("\n# This chat is one step of a workflow\n\nYou are the step “").append(Util.str(st, Keys.NAME)).append("” of the workflow “").append(Util.str(st, AutopilotKeys.WORKFLOW))
                .append("”. Do only this step's task (the first message here says it, with the inputs). You have only the tools this step was given; you can't load others. "
                        + "The inputs are hand-offs from earlier steps: they are final, so use the ids they name as they are. When the task is done, call finish_step with exactly this output:\n")
                .append(schemaText(Util.maps(st.get(Keys.OUTPUT))));
        if (!Util.str(c, AutopilotKeys.WF_BRIEF).isBlank()) s.append("\n## The owner's guides for this step\n").append(Util.str(c, AutopilotKeys.WF_BRIEF)).append("\n");
        return s.toString();
    }

    static String schemaText(List<Map<String, Object>> schema) {
        if (schema.isEmpty()) return "- (no fields: hand over {} once it's done)\n";
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> f : schema) b.append("- ").append(Util.str(f, Keys.NAME)).append(" (").append(Util.str(f, Keys.TYPE)).append(Util.truthy(f, AutopilotKeys.REQUIRED) ? ", required" : ", optional").append(")")
                .append(Util.str(f, Keys.DESCRIPTION).isBlank() ? "" : ": " + Util.str(f, Keys.DESCRIPTION)).append("\n");
        return b.toString();
    }

    /** How many model calls before its limit a step is told to finish; a step with a limit under twice this isn't told. */
    static final int FEW_LEFT = 8;

    /**
     * (2026-12-24, found in a real run: Make cards used its 50 calls and the whole run stopped with the cards half made) near its
     * limit a step is told once to finish what matters most and hand over, so an unwatched run goes on. Under the lock.
     */
    static void fewLeft(Map<String, Object> c, long most) {
        if (groups(c) == null || c.containsKey(AutopilotKeys.WF_OUTPUT) || most < 2 * FEW_LEFT || (long) Util.num(c, AutopilotKeys.TURN_STEPS) != most - FEW_LEFT) return;
        String t = "Only " + FEW_LEFT + " more answers from you fit in this step. Stop searching and polishing: do what the next step can't go on without, then call finish_step with what you have, saying what is missing.";
        Util.list(c.get(AutopilotKeys.MESSAGES)).add(Util.obj(Keys.ROLE, "user", Keys.TEXT, "(A note from the studio, not the owner) " + t));
        AutopilotChat.log(c, "note", t);
    }

    /**
     * (2026-12-24, found in a real run: it gave up although one model was free again in a minute and another in thirteen) nobody
     * watches a workflow, so when no model can answer a step waits for the first one that will be free, up to
     * workflow_wait_seconds (memory.json) for the whole step. False: there is nothing to wait for. Stop ends the wait.
     */
    static boolean waitForModels(Map<String, Object> c) {
        long ms = groups(c) == null ? -1 : AutopilotRouter.freeAgainMs(AutopilotKeys.TALKING), waited = (long) Util.num(c, AutopilotKeys.WF_WAITED);
        if (ms < 0) return false;
        ms += 2000;
        if (waited + ms / 1000 > AutopilotMemory.config().workflowWaitSeconds()) return false;
        String t = "No model can answer now. Waiting until " + AutopilotRouter.clock(Util.now() + ms / 1000.0) + ", when one is free again, then going on.";
        synchronized (AutopilotData.LOCK) {
            c.put(AutopilotKeys.WF_WAITED, waited + ms / 1000);
            c.put(AutopilotKeys.TURN_STEPS, Math.max(0L, (long) Util.num(c, AutopilotKeys.TURN_STEPS) - 1));   // the unanswered call isn't one of its steps
            AutopilotChat.log(c, "note", t);
            c.put(Keys.STATUS, t);
            AutopilotChat.save(c);
        }
        StopSignal.sleep(ms);
        return true;
    }

    /** Whether the last thing that happened in this chat is that its step handed over a valid output. */
    static boolean handedOver(Map<String, Object> c) {
        List<Map<String, Object>> msgs = Util.maps(c.get(AutopilotKeys.MESSAGES));
        if (!c.containsKey(AutopilotKeys.WF_OUTPUT) || msgs.isEmpty()) return false;
        Map<String, Object> last = msgs.get(msgs.size() - 1);
        return Util.str(last, Keys.ROLE).equals("tool") && Util.str(last, Keys.NAME).equals("finish_step") && !Util.str(last, Keys.TEXT).startsWith("Error");
    }

    /** A step's step-wise prompts as a numbered list after its instruction ("" when it has none). */
    static String promptsText(List<Object> prompts) {
        if (prompts.isEmpty()) return "";
        StringBuilder b = new StringBuilder("\n\nDo it in these steps, one after another, in this order (finish each before the next):\n");
        int i = 1;
        for (Object p : prompts) b.append(i++).append(". ").append(String.valueOf(p).strip()).append("\n");
        return b.toString();
    }

    /** Starts a step: a new chat with its brief, queued for the steps' workers (under the lock). Returns the chat's id. */
    static String start(Map<String, Object> run, WorkflowGraph g, String node) {
        Map<String, Object> n = g.nodes.get(node), states = Util.map(run.get(AutopilotKeys.NODES));
        Map<String, Object> wf = Util.map(run.get(AutopilotKeys.SNAPSHOT));
        // (2026-12-20) the step-wise prompts have room of their own: a long instruction no longer cuts every prompt off
        String instruction = (Util.cut(Util.str(n, AutopilotKeys.INSTRUCTION).strip(), 6000) + Util.cut(promptsText(Util.list(n.get(AutopilotKeys.PROMPTS))), 4000)).strip();
        Map<String, Object> state = Util.map(states.get(node));
        boolean fresh = Util.truthy(n, AutopilotKeys.FRESH);   // (2026-12-27) a new reader each time: not told there was an earlier try
        String oneByOne = Util.str(n, AutopilotKeys.ONE_BY_ONE);
        List<Object> lines = null;
        long tries = fresh ? 1 : (long) Util.num(state, AutopilotKeys.TRIES);
        // (2026-12-20, found in a real run: each sent-back Write made a new video, and the review kept reading the first) a step
        // that was sent back sees what its last try handed over, so it changes that same work instead of making another copy
        Map<String, Object> before = Util.map(state.get(Keys.OUTPUT));
        String last = tries > 1 && !before.isEmpty() ? "\n\nYour last try handed over this. Change that same work (the same video, draft or items); don't make a new copy:\n" + Util.cut(Json.write(before), 2000) : "";
        String by = Util.str(state, AutopilotKeys.SENT_BY);   // (2026-12-24) why it was sent back, in the words of the step that judged it
        Map<String, Object> judged = by.isBlank() || by.equals(node) ? Map.of() : Util.map(Util.map(states.get(by)).get(Keys.OUTPUT));
        String why = tries > 1 && !judged.isEmpty() ? "\n\nIt was sent back after “" + g.name(by) + "”, which said (fix every point of it):\n" + Util.cut(Json.write(judged), 3000) : "";
        int count = Math.max(1, Util.maps(n.get(AutopilotKeys.INPUTS)).size());
        int each = Math.max(300, Math.min(8000, (17_000 - instruction.length() - last.length() - why.length() - 1500) / count));   // the brief stays under a chat message's 20,000 characters
        StringBuilder in = new StringBuilder();
        for (Map<String, Object> i : Util.maps(n.get(AutopilotKeys.INPUTS))) {
            String from = Util.str(i, Keys.FROM), field = Util.str(i, AutopilotKeys.FIELD);
            Map<String, Object> src = Util.map(states.get(from));
            Map<String, Object> output = Util.map(src.get(Keys.OUTPUT));
            Object v = field.equals("*") ? (output.isEmpty() ? null : output) : output.get(field);
            String label = g.name(from) + "." + field;
            if (v != null && !oneByOne.isEmpty() && field.equals(oneByOne)) { lines = AutopilotFreshReader.lines(v); in.append("- ").append(field).append(": read it line by line with next_line (the first call takes nothing)\n"); }
            else if (v != null) in.append("- ").append(label).append(": ").append(Util.cut(Json.write(v), each)).append("\n");
            else if (!Util.truthy(i, AutopilotKeys.OPTIONAL)) in.append("- ").append(label).append(": (nothing: ").append(Util.str(src, Keys.STATE).equals("skipped") ? "that step was skipped" : "it gave no value").append(")\n");
        }
        Map<String, Object> st = Util.obj(Keys.NAME, g.name(node), AutopilotKeys.WORKFLOW, Util.str(wf, Keys.NAME), AutopilotKeys.INSTRUCTION, Util.str(n, AutopilotKeys.INSTRUCTION),
                Keys.OUTPUT, Util.list(n.get(Keys.OUTPUT)), Keys.GUIDES, Util.list(n.get(Keys.GUIDES)), AutopilotKeys.MAX_STEPS, (long) Util.num(n, AutopilotKeys.MAX_STEPS), AutopilotKeys.FRESH, fresh);
        String text = "Workflow “" + Util.str(wf, Keys.NAME) + "”, step “" + g.name(node) + "”" + (tries > 1 ? " (try " + tries + ": it was sent back)" : "") + ".\n\nYour task:\n" + instruction
                + (in.length() == 0 ? "" : "\n\nInputs from earlier steps:\n" + in)
                + why + last
                + "\n\nWhen it's done, call finish_step with:\n" + schemaText(Util.maps(n.get(Keys.OUTPUT)));
        text = Util.cut(text, 19_500);
        Map<String, Object> more = new LinkedHashMap<>();
        more.put(AutopilotKeys.WF_RUN, Util.str(run, Keys.ID));
        more.put(AutopilotKeys.WF_NODE, node);
        more.put(AutopilotKeys.WF_GROUPS, new ArrayList<>(Util.list(n.get(AutopilotKeys.GROUPS))));
        more.put(AutopilotKeys.WF_MODELS, new ArrayList<>(Util.list(n.get(Keys.MODELS))));
        more.put(AutopilotKeys.WF_STEP, st);
        if (lines != null) more.put(AutopilotKeys.WF_LINES, lines);
        AutopilotChat.start();
        Map<String, Object> c = AutopilotOwnerActions.create(text, Util.cut(Util.str(wf, Keys.NAME) + " · " + g.name(node), 60), more);
        return Util.str(c, Keys.ID);
    }
}
