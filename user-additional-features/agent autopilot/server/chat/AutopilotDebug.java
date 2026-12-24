package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.WorkflowDao;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-21, owner: "create one agent workflow which will be targeted at debugging agent chats or other agent workflows …
 * it will investigate what all happened in that and tell where the chat stuck or lagged behind or faced an issue")
 * Reads one chat, or one workflow run, and boils it down to what a debugging step needs: its state, the failed tool steps
 * and errors, tools that kept failing, the longest quiet gaps, what it waits on, its last lines, and a one-line guess at
 * where it got stuck. It only reads (the "debugging" tools call it through /api/autopilot/debug/…).
 * A chat is found by its id (ch-…) or by words of its title; a run by its id (run-…), or by a workflow's id or name
 * (its newest run).
 */
public final class AutopilotDebug {
    private AutopilotDebug() {}

    /** A gap shorter than this between two lines of a log isn't a lag. */
    static final long GAP_SECONDS = 60;
    /** A tool that failed this many times in one chat "kept failing". */
    static final int REPEATS = 3;
    private static final int CUT = 300;

    // ------------------------------------------------------------ chats
    /** The chat's digest, or null when no chat matches. */
    public static Map<String, Object> chat(String ref) {
        Map<String, Object> c = findChat(ref);
        return c == null ? null : chatDigest(c, true);
    }

    static Map<String, Object> findChat(String ref) {
        String r = ref == null ? "" : ref.strip();
        if (r.isEmpty()) return null;
        if (r.matches("ch-" + Util.ID_TAIL)) return AutopilotChat.chat(r);
        Map<String, Object> best = null;
        for (Map<String, Object> row : AutopilotChat.list(r, true)) {   // title or words in it; the step chats of runs too
            Map<String, Object> c = AutopilotChat.chat(Util.str(row, Keys.ID));
            if (c == null) continue;
            if (Util.str(c, Keys.TITLE).equalsIgnoreCase(r)) return c;
            if (best == null) best = c;
        }
        return best;
    }

    static Map<String, Object> chatDigest(Map<String, Object> c, boolean whole) {
        List<Map<String, Object>> log = Util.maps(c.get(Keys.LOG));
        List<Map<String, Object>> failures = new ArrayList<>();
        Map<String, Integer> failedTools = new LinkedHashMap<>();
        int steps = 0, errors = 0;
        for (Map<String, Object> l : log) {
            String kind = Util.str(l, Keys.KIND);
            if (kind.equals("step")) steps++;
            boolean failed = kind.equals("error") || (kind.equals("step") && l.containsKey("ok") && !Util.truthy(l, "ok"));
            if (kind.equals("error")) errors++;
            if (!failed) continue;
            String tool = Util.str(l, AutopilotKeys.TOOL);
            if (!tool.isEmpty()) failedTools.merge(tool, 1, Integer::sum);
            failures.add(line(l));
        }
        List<Map<String, Object>> open = new ArrayList<>();
        for (Map<String, Object> a : Util.maps(c.get(AutopilotKeys.APPROVALS)))
            if (Util.str(a, Keys.STATE).equals("open")) open.add(Util.obj(AutopilotKeys.TOOL, Util.str(a, AutopilotKeys.TOOL), Keys.TEXT, Util.cut(Util.str(a, Keys.TEXT), CUT), Keys.AT, Util.str(a, Keys.AT)));
        List<Map<String, Object>> repeats = new ArrayList<>();
        failedTools.forEach((t, n) -> { if (n >= REPEATS) repeats.add(Util.obj(AutopilotKeys.TOOL, t, "times", (long) n)); });
        List<Map<String, Object>> gaps = gaps(log);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(Keys.ID, Util.str(c, Keys.ID));
        d.put(Keys.TITLE, Util.str(c, Keys.TITLE));
        d.put(Keys.STATE, Util.str(c, Keys.STATE));
        d.put(Keys.STATUS, Util.str(c, Keys.STATUS));
        d.put("created", Util.str(c, "created"));
        d.put("updated", Util.str(c, "updated"));
        if (!Util.str(c, AutopilotKeys.WF_RUN).isEmpty()) d.put("workflow_run", Util.obj(AutopilotKeys.RUN, Util.str(c, AutopilotKeys.WF_RUN), AutopilotKeys.NODE, Util.str(c, AutopilotKeys.WF_NODE)));
        d.put("counts", Util.obj("messages", (long) Util.list(c.get("messages")).size(), "log_lines", (long) log.size(), "tool_steps", (long) steps,
                "failed", (long) failures.size(), "errors", (long) errors, "waiting_for_ok", (long) open.size()));
        d.put("verdict", chatVerdict(c, open, repeats, failures, gaps));
        if (!open.isEmpty()) d.put("waits_for", open);
        if (!repeats.isEmpty()) d.put("kept_failing", repeats);
        d.put("failures", tail(failures, whole ? 12 : 3));
        if (whole) {
            d.put("longest_gaps", gaps);
            List<Map<String, Object>> last = new ArrayList<>();
            for (Map<String, Object> l : tail(log, 10)) last.add(line(l));
            d.put("last_lines", last);
        }
        return d;
    }

    static String chatVerdict(Map<String, Object> c, List<Map<String, Object>> open, List<Map<String, Object>> repeats,
                              List<Map<String, Object>> failures, List<Map<String, Object>> gaps) {
        String state = Util.str(c, Keys.STATE);
        if (!open.isEmpty()) return "Stuck waiting for the owner's OK on " + Util.str(open.get(0), AutopilotKeys.TOOL) + " (" + Util.str(open.get(0), Keys.TEXT) + ").";
        if (!repeats.isEmpty()) return "Kept failing on " + Util.str(repeats.get(0), AutopilotKeys.TOOL) + " (" + Util.num(repeats.get(0), "times") + " times); the last failure: " + lastText(failures) + ".";
        if (state.equals("failed")) return "Stopped on an error: " + lastText(failures) + ".";
        if (state.equals("stopped")) return "Was stopped" + (Util.str(c, Keys.STATUS).isEmpty() ? "" : " (" + Util.str(c, Keys.STATUS) + ")") + (failures.isEmpty() ? "." : "; the last failure before that: " + lastText(failures) + ".");
        if (!gaps.isEmpty() && Util.num(gaps.get(0), "seconds") >= 300)
            return "Lagged: " + minutes(Util.num(gaps.get(0), "seconds")) + " with nothing between “" + Util.str(gaps.get(0), "before") + "” and “" + Util.str(gaps.get(0), "after") + "”.";
        if (!failures.isEmpty()) return failures.size() + " tool step" + (failures.size() == 1 ? "" : "s") + " failed but it went on; the last: " + lastText(failures) + ".";
        if (state.equals("working") || state.equals("running")) return "Still working; nothing in the log shows it stuck.";
        return "Nothing in the log shows it stuck or failing.";
    }

    // ------------------------------------------------------------ workflow runs
    /** The run's digest, or null when no run matches. */
    public static Map<String, Object> run(String ref) {
        Map<String, Object> r = findRun(ref);
        return r == null ? null : runDigest(r);
    }

    static Map<String, Object> findRun(String ref) {
        String r = ref == null ? "" : ref.strip();
        if (r.isEmpty()) return null;
        if (r.startsWith("run-")) return WorkflowDao.run(r);
        String low = r.toLowerCase(Locale.ROOT);
        for (Map<String, Object> run : WorkflowDao.runs()) {   // newest first
            String name = Util.str(run, Keys.NAME).toLowerCase(Locale.ROOT);
            if (Util.str(run, AutopilotKeys.WORKFLOW).equals(r) || name.equals(low)) return run;
        }
        for (Map<String, Object> run : WorkflowDao.runs()) if (Util.str(run, Keys.NAME).toLowerCase(Locale.ROOT).contains(low)) return run;
        return null;
    }

    static Map<String, Object> runDigest(Map<String, Object> run) {
        Map<String, String> names = new LinkedHashMap<>();
        for (Map<String, Object> n : Util.maps(Util.map(run.get(AutopilotKeys.SNAPSHOT)).get(AutopilotKeys.NODES))) names.put(Util.str(n, Keys.ID), Util.str(n, Keys.NAME));
        Map<String, Object> states = Util.map(run.get(AutopilotKeys.NODES));
        List<Map<String, Object>> nodes = new ArrayList<>();
        String failedAt = "", waitsAt = "", slowest = "";
        long slowSeconds = -1;
        for (Map.Entry<String, Object> e : states.entrySet()) {
            Map<String, Object> s = Util.map(e.getValue());
            String name = names.getOrDefault(e.getKey(), e.getKey()), st = Util.str(s, Keys.STATE);
            long secs = seconds(Util.str(s, AutopilotKeys.STARTED), Util.str(s, AutopilotKeys.ENDED));
            Map<String, Object> n = Util.obj(Keys.ID, e.getKey(), Keys.NAME, name, Keys.STATE, st, AutopilotKeys.TRIES, (long) Util.num(s, AutopilotKeys.TRIES));
            if (secs >= 0) n.put("seconds", secs);
            String chat = Util.str(s, "chat");
            if (!chat.isEmpty()) {
                n.put("chat", chat);
                Map<String, Object> c = AutopilotChat.chat(chat);
                if (c != null && (st.equals("failed") || st.equals("working") || st.equals("stopped") || Util.num(s, AutopilotKeys.TRIES) > 1)) n.put("chat_digest", chatDigest(c, false));
            }
            if (st.equals("failed") && failedAt.isEmpty()) failedAt = name;
            if (st.equals("approval") && waitsAt.isEmpty()) waitsAt = name;
            if (secs > slowSeconds) { slowSeconds = secs; slowest = name; }
            nodes.add(n);
        }
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(Keys.ID, Util.str(run, Keys.ID));
        d.put(AutopilotKeys.WORKFLOW, Util.str(run, AutopilotKeys.WORKFLOW));
        d.put(Keys.NAME, Util.str(run, Keys.NAME));
        d.put(Keys.STATE, Util.str(run, Keys.STATE));
        d.put(Keys.STATUS, Util.str(run, Keys.STATUS));
        d.put(AutopilotKeys.STARTED, Util.str(run, AutopilotKeys.STARTED));
        d.put(AutopilotKeys.ENDED, Util.str(run, AutopilotKeys.ENDED));
        if (run.get(AutopilotKeys.BACK) != null) d.put("sent_back", run.get(AutopilotKeys.BACK));
        String verdict;
        if (!waitsAt.isEmpty()) verdict = "Waits for the owner's OK before “" + waitsAt + "”.";
        else if (!failedAt.isEmpty()) verdict = "Failed at “" + failedAt + "”" + stepWhy(nodes, failedAt) + ".";
        else if (Util.str(run, Keys.STATE).equals("failed")) verdict = "Stopped at a gate: " + Util.str(run, Keys.STATUS);   // (2026-12-24) no step failed: a send-back at its limit
        else if (Util.str(run, Keys.STATE).equals("stopped")) verdict = "Was stopped" + (Util.str(run, Keys.STATUS).isEmpty() ? "." : ": " + Util.str(run, Keys.STATUS) + ".");
        else {
            String asking = "";
            for (Map<String, Object> n : nodes) if (Util.num(Util.map(Util.map(n.get("chat_digest")).get("counts")), "waiting_for_ok") > 0) { asking = Util.str(n, Keys.NAME); break; }
            verdict = !asking.isEmpty() ? "The step “" + asking + "” asks the owner for an OK in its chat."
                    : slowSeconds >= 600 ? "Nothing failed; the slowest step was “" + slowest + "” (" + minutes(slowSeconds) + ")."
                    : "Nothing in the run shows it stuck or failing.";
        }
        d.put("verdict", verdict);
        d.put("steps", nodes);
        List<Map<String, Object>> log = new ArrayList<>();
        for (Map<String, Object> l : tail(Util.maps(run.get(Keys.LOG)), 12))
            log.add(Util.obj(Keys.AT, Util.str(l, Keys.AT), AutopilotKeys.NODE, names.getOrDefault(Util.str(l, AutopilotKeys.NODE), Util.str(l, AutopilotKeys.NODE)), Keys.TEXT, Util.cut(Util.str(l, Keys.TEXT), CUT)));
        d.put("last_lines", log);
        return d;
    }

    private static String stepWhy(List<Map<String, Object>> nodes, String name) {
        for (Map<String, Object> n : nodes) if (Util.str(n, Keys.NAME).equals(name)) {
            String v = Util.str(Util.map(n.get("chat_digest")), "verdict");
            return v.isEmpty() ? "" : ": " + v.replaceAll("\\.$", "");
        }
        return "";
    }

    // ------------------------------------------------------------ helpers
    /** The longest quiet stretches between two lines of a log (at least GAP_SECONDS), longest first, at most 3. */
    static List<Map<String, Object>> gaps(List<Map<String, Object>> log) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 1; i < log.size(); i++) {
            long s = seconds(Util.str(log.get(i - 1), Keys.AT), Util.str(log.get(i), Keys.AT));
            if (s < GAP_SECONDS) continue;
            out.add(Util.obj("seconds", s, "from", Util.str(log.get(i - 1), Keys.AT), "before", Util.cut(Util.str(log.get(i - 1), Keys.TEXT), 120), "after", Util.cut(Util.str(log.get(i), Keys.TEXT), 120)));
        }
        out.sort((a, b) -> Double.compare(Util.num(b, "seconds"), Util.num(a, "seconds")));
        return out.size() > 3 ? new ArrayList<>(out.subList(0, 3)) : out;
    }

    static long seconds(String from, String to) {
        if (from.isEmpty() || to.isEmpty()) return -1;
        try { return Math.max(0, Duration.between(OffsetDateTime.parse(from), OffsetDateTime.parse(to)).toSeconds()); }
        catch (RuntimeException e) { return -1; }
    }

    private static Map<String, Object> line(Map<String, Object> l) {
        Map<String, Object> o = Util.obj(Keys.AT, Util.str(l, Keys.AT), Keys.KIND, Util.str(l, Keys.KIND), Keys.TEXT, Util.cut(Util.str(l, Keys.TEXT), CUT));
        if (!Util.str(l, AutopilotKeys.TOOL).isEmpty()) o.put(AutopilotKeys.TOOL, Util.str(l, AutopilotKeys.TOOL));
        if (l.containsKey("ok")) o.put("ok", Util.truthy(l, "ok"));
        if (!Util.str(l, Keys.DETAIL).isEmpty()) o.put(Keys.DETAIL, Util.cut(Util.str(l, Keys.DETAIL), CUT));
        return o;
    }

    private static String lastText(List<Map<String, Object>> failures) {
        if (failures.isEmpty()) return "none logged";
        Map<String, Object> f = failures.get(failures.size() - 1);
        String d = Util.str(f, Keys.DETAIL);
        return Util.cut((Util.str(f, AutopilotKeys.TOOL).isEmpty() ? "" : Util.str(f, AutopilotKeys.TOOL) + ": ") + (d.isEmpty() ? Util.str(f, Keys.TEXT) : d), 200);
    }

    private static String minutes(double s) { long m = Math.round(s / 60); return m < 1 ? (long) s + " s" : m + " min"; }

    private static <T> List<T> tail(List<T> in, int n) { return new ArrayList<>(in.subList(Math.max(0, in.size() - n), in.size())); }
}
