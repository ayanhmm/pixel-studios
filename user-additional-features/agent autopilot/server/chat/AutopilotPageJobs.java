package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Auto-pilot: jobs the open page does (builds, 3D saves), reverting a chat's changes and deleting it. */
public final class AutopilotPageJobs {
    private AutopilotPageJobs() {}

    /** (2026-12-26, owner: "yes, add them", the 3D tools over MCP) Who asks a page for work without being a chat: an MCP session's own space, by its id. Kept in memory only. */
    private static final Map<String, Map<String, Object>> OUTSIDE = new ConcurrentHashMap<>();
    private static final String ENDED = "ended", SAID = "said";

    /** Work for a page, asked by a chat or by an outside space: added to its jobs; the caller wakes the hidden page. Answers the job. */
    static Map<String, Object> add(Map<String, Object> c, Map<String, Object> pageJob, Object turn) {
        Map<String, Object> j = new LinkedHashMap<>(pageJob);
        j.put(Keys.ID, "pj-" + Util.hex(3)); j.put(Keys.STATE, "waiting"); j.put(Keys.AT, Util.stamp()); j.put(AutopilotKeys.TURN, turn);
        Util.list(c.get(AutopilotKeys.PAGE_JOBS)).add(j);
        return j;
    }

    /** An outside space asks a page for work. Answers the job's id. */
    public static String askOutside(Map<String, Object> space, Map<String, Object> pageJob) {
        String id;
        synchronized (AutopilotData.LOCK) { OUTSIDE.put(Util.str(space, Keys.ID), space); id = Util.str(add(space, pageJob, null), Keys.ID); }
        AutopilotPageRunner.wake();
        return id;
    }

    /** How an outside space's job stands: {state, said (once it has finished), model: it is a 3D model}; null when there is none. */
    public static Map<String, Object> outsideJob(Map<String, Object> space, String jobId) {
        synchronized (AutopilotData.LOCK) {
            for (Map<String, Object> j : Util.maps(space.get(AutopilotKeys.PAGE_JOBS))) if (Util.str(j, Keys.ID).equals(jobId))
                return Util.obj(Keys.STATE, Util.str(j, Keys.STATE), SAID, Util.str(j, SAID), Keys.MODEL, List.of("character3d", "prop3d", "pictures3d", "blockyprop", "blockychar").contains(Util.str(j, Keys.KIND)));
        }
        return null;
    }

    /** An outside space ends: it is forgotten once a page has finished what it asked for. */
    public static void endOutside(Map<String, Object> space) { synchronized (AutopilotData.LOCK) { space.put(ENDED, true); tidyOutside(space); } }
    private static void tidyOutside(Map<String, Object> space) {
        if (Util.truthy(space, ENDED) && Util.maps(space.get(AutopilotKeys.PAGE_JOBS)).stream().allMatch(j -> List.of("done", "failed").contains(Util.str(j, Keys.STATE)))) OUTSIDE.remove(Util.str(space, Keys.ID));
    }

    public static boolean isOutside(String id) { return OUTSIDE.containsKey(id); }

    /** The chat, or the outside space, with this id. */
    public static Map<String, Object> asker(String id) { Map<String, Object> o = OUTSIDE.get(id); return o != null ? o : chat(id); }

    // ------------------------------------------------------------ page jobs (builds) and revert
    /** Every build waiting for a page, or taken by one that went quiet for 20 minutes. */
    public static List<Object> waitingJobs() {
        List<Object> out = new ArrayList<>();
        List<Map<String, Object>> askers = new ArrayList<>();
        for (Map<String, Object> l : list("", true)) askers.add(chat(Util.str(l, Keys.ID)));   // (2026-12-19) a workflow step's builds too
        askers.addAll(OUTSIDE.values());
        for (Map<String, Object> c : askers) {
            if (c == null) continue;
            for (Map<String, Object> j : Util.maps(c.get(AutopilotKeys.PAGE_JOBS))) {
                boolean stale = Util.str(j, Keys.STATE).equals("taken") && Util.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
                if (Util.str(j, Keys.STATE).equals("waiting") || stale) out.add(Util.clean(Util.obj(AutopilotKeys.CHAT, Util.str(c, Keys.ID), Keys.ID, Util.str(j, Keys.ID), Keys.KIND, Util.str(j, Keys.KIND), Keys.VIDEO, Util.str(j, Keys.VIDEO), Keys.TITLE, Util.str(j, Keys.TITLE),
                        Keys.SPEC, j.get(Keys.SPEC), Keys.IMAGE, Util.str(j, Keys.IMAGE), Keys.DESCRIPTION, Util.str(j, Keys.DESCRIPTION), Keys.TAGS, j.get(Keys.TAGS), Keys.ALIASES, j.get(Keys.ALIASES))));   // (2026-12-09) what to make and save
            }
        }
        return out;
    }

    static String jobWhat(String kind) { PageJobKind k = PageJobKind.of(kind); return k == null ? "Build of" : k.doing(); }

    public static Map<String, Object> pageJob(Map<String, Object> c, String jobId, Map<String, Object> body) {
        boolean outside = OUTSIDE.containsKey(Util.str(c, Keys.ID));   // no log to write in, and no file
        Map<String, Object> j = null;
        for (Map<String, Object> x : Util.maps(c.get(AutopilotKeys.PAGE_JOBS))) if (Util.str(x, Keys.ID).equals(jobId)) j = x;
        if (j == null) throw new IllegalArgumentException("No such job");
        String state = Util.str(body, Keys.STATE);
        if (state.equals("taken")) {
            boolean stale = Util.str(j, Keys.STATE).equals("taken") && Util.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
            if (!Util.str(j, Keys.STATE).equals("waiting") && !stale) throw new IllegalStateException("Another page took it.");
            j.put(Keys.STATE, "taken"); j.put(AutopilotKeys.TAKEN_MS, System.currentTimeMillis());
            if (!outside) log(c, "page_job", "An Auto-pilot page is making “" + Util.str(j, Keys.TITLE) + "”", "job", jobId);
        } else if (state.equals("done") || state.equals("failed")) {
            // (review 2026-12-11) a page that reports again (a retry after a lost answer) changes nothing the second time
            String now = Util.str(j, Keys.STATE);
            if (now.equals("done") || now.equals("failed")) return j;
            Map<String, Object> rep = Util.map(body.get(AutopilotKeys.REPORT));
            j.put(Keys.STATE, state); j.put(AutopilotKeys.REPORT, rep); j.put(Keys.FINISHED, Util.stamp());
            String failed = Util.list(rep.get(Keys.FAILED)).isEmpty() ? "" : ", failed: " + Util.cut(String.join("; ", Util.list(rep.get(Keys.FAILED)).stream().map(String::valueOf).toList()), 400);
            String kind = Util.str(j, Keys.KIND), title = "“" + Util.str(j, Keys.TITLE) + "”";
            PageJobKind made = PageJobKind.of(kind);
            boolean picture = made != null && made.picture();
            String text = made != null ? made.said(Util.str(j, Keys.TITLE), state.equals("done"), rep, failed)
                    : (state.equals("done") ? "Build of " : "Build failed for ") + title + ": made " + Util.list(rep.get(Keys.MADE)).size() + " scene(s)" + failed
                    + (Util.truthy(rep, Keys.BUILT) ? ", compiled." : ", not compiled.")
                    + (kind.isBlank() || kind.equals("build") ? review(rep) : "");
            if ((kind.isBlank() || kind.equals("build")) && Util.truthy(rep, Keys.BUILT)) AutopilotWorkingVideo.compiled(c, Util.str(j, Keys.VIDEO));   // (2026-12-19) its review is due
            if (picture && state.equals("done") && !Util.str(rep, Keys.IMAGE).isBlank())
                Util.list(c.get(Keys.MADE)).add(Util.obj(Keys.KIND, "image", Keys.ID, Util.str(rep, Keys.IMAGE), Keys.NAME, Util.str(j, Keys.TITLE), Keys.ACTION, Util.str(j, Keys.IMAGE).isBlank() ? "created" : "changed", AutopilotKeys.TURN, j.get(AutopilotKeys.TURN)));
            if (outside) { j.put(SAID, text); tidyOutside(c); return j; }
            log(c, "page_job", text, "job", jobId, "ok", state.equals("done"));
            Util.list(c.get(Keys.NOTES)).add(text);
        } else throw new IllegalArgumentException("state must be taken, done or failed");
        if (!outside) save(c);
        return j;
    }

    /** (2026-12-14) After a compile, when Auto-pilot reviews what it made: what to do before telling the owner it's done. */
    static String review(Map<String, Object> rep) {
        if (!Util.truthy(rep, Keys.BUILT) || AutopilotChoices.load().reviewRounds() < 1 || AutopilotToolOffering.tool("review_video") == null) return "";   // its tool folder may not be installed
        int w = Util.list(rep.get(AutopilotKeys.WARNINGS)).size();
        return " The page lists " + w + " warning(s) about it. Review the compiled video with review_video before you tell the owner it's done.";
    }

    /** Puts back what this chat did, newest first: made videos and projects go to Recently deleted, changed videos get their earlier document back. */
    public static List<Object> revert(Map<String, Object> c) throws IOException {
        List<Object> report = new ArrayList<>();
        List<Map<String, Object>> made = Util.maps(c.get(Keys.MADE));
        for (int i = made.size() - 1; i >= 0; i--) {
            Map<String, Object> m = made.get(i);
            if (Util.truthy(m, AutopilotKeys.REVERTED)) continue;
            String what = Util.str(m, Keys.KIND) + " “" + Util.str(m, Keys.NAME) + "”";
            Response r = null;
            if (Util.str(m, Keys.ACTION).equals("created") && Util.str(m, Keys.KIND).equals("video")) r = AutopilotTools.api("DELETE", null, "reels", Util.str(m, Keys.ID));
            else if (Util.str(m, Keys.ACTION).equals("created") && Util.str(m, Keys.KIND).equals("project")) r = AutopilotTools.api("DELETE", null, "projects", Util.str(m, Keys.ID));
            else if (Util.str(m, Keys.ACTION).equals("changed")) {
                Map<String, Object> snap = Util.map(Util.map(c.get(AutopilotKeys.SNAPSHOTS)).get(Util.str(m, AutopilotKeys.SNAPSHOT)));
                if (!snap.isEmpty()) r = AutopilotTools.api("POST", Util.obj(Keys.DOC, snap.get(Keys.DOC), Keys.APPLY, true, Keys.MODE, "update", Keys.REMOVE_EXTRA, true), "reels", Util.str(m, Keys.ID), "import");
            } else if (Util.str(m, Keys.ACTION).equals("deleted")) { report.add(what + ": restore it from Recently deleted"); continue; }
            boolean ok = r != null && (r.status() == 200 || r.status() == 404);
            if (ok) m.put(AutopilotKeys.REVERTED, Util.stamp());
            report.add(what + ": " + (r == null ? "nothing to put back" : ok ? (Util.str(m, Keys.ACTION).equals("changed") ? "put back as it was" : "moved to Recently deleted") : AutopilotTools.bad(r)));
        }
        log(c, "note", "Reverted this chat's changes: " + String.join("; ", report.stream().map(String::valueOf).toList()));
        Util.list(c.get(Keys.NOTES)).add("The owner reverted this chat's changes: " + report);
        save(c);
        return report;
    }

    public static void delete(Map<String, Object> c) throws IOException {
        if (Util.truthy(c, Keys.PINNED)) throw new IllegalStateException("Unpin it first: pinned chats can't be deleted.");
        ChatDao.moveToDeleted(Util.str(c, Keys.ID));
        CHATS.remove(Util.str(c, Keys.ID));
    }

    static Set<String> ids() { Set<String> s = new LinkedHashSet<>(); for (Map<String, Object> l : list("", true)) s.add(Util.str(l, Keys.ID)); return s; }
}
