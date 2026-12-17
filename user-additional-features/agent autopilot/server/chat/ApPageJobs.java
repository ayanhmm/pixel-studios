package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.ApChoices;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.addons.autopilot.tools.ApTools;
import static pixelstudios.addons.autopilot.chat.ApChat.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Auto-pilot: jobs the open page does (builds, 3D saves), reverting a chat's changes and deleting it. */
public final class ApPageJobs {
    private ApPageJobs() {}

    // ------------------------------------------------------------ page jobs (builds) and revert
    /** Every build waiting for a page, or taken by one that went quiet for 20 minutes. */
    public static List<Object> waitingJobs() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> l : list()) {
            Map<String, Object> c = chat(U.str(l, Keys.ID));
            if (c == null) continue;
            for (Map<String, Object> j : U.maps(c.get(AutopilotKeys.PAGE_JOBS))) {
                boolean stale = U.str(j, Keys.STATE).equals("taken") && U.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
                if (U.str(j, Keys.STATE).equals("waiting") || stale) out.add(U.clean(U.obj(AutopilotKeys.CHAT, U.str(c, Keys.ID), Keys.ID, U.str(j, Keys.ID), Keys.KIND, U.str(j, Keys.KIND), Keys.VIDEO, U.str(j, Keys.VIDEO), Keys.TITLE, U.str(j, Keys.TITLE),
                        Keys.SPEC, j.get(Keys.SPEC), Keys.IMAGE, U.str(j, Keys.IMAGE), Keys.DESCRIPTION, U.str(j, Keys.DESCRIPTION), Keys.TAGS, j.get(Keys.TAGS), Keys.ALIASES, j.get(Keys.ALIASES))));   // (2026-12-09) what to make and save
            }
        }
        return out;
    }

    static String jobWhat(String kind) {
        return switch (kind) { case "character3d" -> "Saving the 3D character"; case "prop3d" -> "Making the 3D prop"; case "movement3d" -> "Making the movement"; default -> "Build of"; };
    }

    public static Map<String, Object> pageJob(Map<String, Object> c, String jobId, Map<String, Object> body) {
        Map<String, Object> j = null;
        for (Map<String, Object> x : U.maps(c.get(AutopilotKeys.PAGE_JOBS))) if (U.str(x, Keys.ID).equals(jobId)) j = x;
        if (j == null) throw new IllegalArgumentException("No such job");
        String state = U.str(body, Keys.STATE);
        if (state.equals("taken")) {
            boolean stale = U.str(j, Keys.STATE).equals("taken") && U.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
            if (!U.str(j, Keys.STATE).equals("waiting") && !stale) throw new IllegalStateException("Another page took it.");
            j.put(Keys.STATE, "taken"); j.put(AutopilotKeys.TAKEN_MS, System.currentTimeMillis());
            log(c, "page_job", "An Auto-pilot page is making “" + U.str(j, Keys.TITLE) + "”", "job", jobId);
        } else if (state.equals("done") || state.equals("failed")) {
            // (review 2026-12-11) a page that reports again (a retry after a lost answer) changes nothing the second time
            String now = U.str(j, Keys.STATE);
            if (now.equals("done") || now.equals("failed")) return j;
            Map<String, Object> rep = U.map(body.get(AutopilotKeys.REPORT));
            j.put(Keys.STATE, state); j.put(AutopilotKeys.REPORT, rep); j.put(Keys.FINISHED, U.stamp());
            String failed = U.list(rep.get(Keys.FAILED)).isEmpty() ? "" : ", failed: " + U.cut(String.join("; ", U.list(rep.get(Keys.FAILED)).stream().map(String::valueOf).toList()), 400);
            String kind = U.str(j, Keys.KIND), title = "“" + U.str(j, Keys.TITLE) + "”";
            boolean picture = kind.equals("character3d") || kind.equals("prop3d");
            String text = picture || kind.equals("movement3d")
                    ? (!state.equals("done") ? jobWhat(kind) + " " + title + " failed" + failed + "."
                        : picture ? (kind.equals("prop3d") ? "The 3D prop " : "The 3D character ") + title + " is saved to Catalog → Images as picture " + U.str(rep, Keys.IMAGE) + "."
                        : "The movement " + title + " is saved as movement " + U.str(rep, Keys.MOVEMENT) + ".")
                    : (state.equals("done") ? "Build of " : "Build failed for ") + title + ": made " + U.list(rep.get(Keys.MADE)).size() + " scene(s)" + failed
                    + (U.truthy(rep, Keys.BUILT) ? ", compiled." : ", not compiled.")
                    + (kind.isBlank() || kind.equals("build") ? review(rep) : "");
            if (picture && state.equals("done") && !U.str(rep, Keys.IMAGE).isBlank())
                U.list(c.get(Keys.MADE)).add(U.obj(Keys.KIND, "image", Keys.ID, U.str(rep, Keys.IMAGE), Keys.NAME, U.str(j, Keys.TITLE), Keys.ACTION, U.str(j, Keys.IMAGE).isBlank() ? "created" : "changed", AutopilotKeys.TURN, j.get(AutopilotKeys.TURN)));
            log(c, "page_job", text, "job", jobId, "ok", state.equals("done"));
            U.list(c.get(Keys.NOTES)).add(text);
        } else throw new IllegalArgumentException("state must be taken, done or failed");
        save(c);
        return j;
    }

    /** (2026-12-14) After a compile, when Auto-pilot reviews what it made: what to do before telling the owner it's done. */
    static String review(Map<String, Object> rep) {
        if (!U.truthy(rep, Keys.BUILT) || ApChoices.load().reviewRounds() < 1 || ApToolOffering.tool("review_video") == null) return "";   // its tool folder may not be installed
        int w = U.list(rep.get(AutopilotKeys.WARNINGS)).size();
        return " The page lists " + w + " warning(s) about it. Review the compiled video with review_video before you tell the owner it's done.";
    }

    /** Puts back what this chat did, newest first: made videos and projects go to Recently deleted, changed videos get their earlier document back. */
    public static List<Object> revert(Map<String, Object> c) throws IOException {
        List<Object> report = new ArrayList<>();
        List<Map<String, Object>> made = U.maps(c.get(Keys.MADE));
        for (int i = made.size() - 1; i >= 0; i--) {
            Map<String, Object> m = made.get(i);
            if (U.truthy(m, AutopilotKeys.REVERTED)) continue;
            String what = U.str(m, Keys.KIND) + " “" + U.str(m, Keys.NAME) + "”";
            Resp r = null;
            if (U.str(m, Keys.ACTION).equals("created") && U.str(m, Keys.KIND).equals("video")) r = ApTools.api("DELETE", null, "reels", U.str(m, Keys.ID));
            else if (U.str(m, Keys.ACTION).equals("created") && U.str(m, Keys.KIND).equals("project")) r = ApTools.api("DELETE", null, "projects", U.str(m, Keys.ID));
            else if (U.str(m, Keys.ACTION).equals("changed")) {
                Map<String, Object> snap = U.map(U.map(c.get(AutopilotKeys.SNAPSHOTS)).get(U.str(m, AutopilotKeys.SNAPSHOT)));
                if (!snap.isEmpty()) r = ApTools.api("POST", U.obj(Keys.DOC, snap.get(Keys.DOC), Keys.APPLY, true, Keys.MODE, "update", Keys.REMOVE_EXTRA, true), "reels", U.str(m, Keys.ID), "import");
            } else if (U.str(m, Keys.ACTION).equals("deleted")) { report.add(what + ": restore it from Recently deleted"); continue; }
            boolean ok = r != null && (r.status() == 200 || r.status() == 404);
            if (ok) m.put(AutopilotKeys.REVERTED, U.stamp());
            report.add(what + ": " + (r == null ? "nothing to put back" : ok ? (U.str(m, Keys.ACTION).equals("changed") ? "put back as it was" : "moved to Recently deleted") : ApTools.bad(r)));
        }
        log(c, "note", "Reverted this chat's changes: " + String.join("; ", report.stream().map(String::valueOf).toList()));
        U.list(c.get(Keys.NOTES)).add("The owner reverted this chat's changes: " + report);
        save(c);
        return report;
    }

    public static void delete(Map<String, Object> c) throws IOException {
        if (U.truthy(c, Keys.PINNED)) throw new IllegalStateException("Unpin it first: pinned chats can't be deleted.");
        ChatDao.moveToDeleted(U.str(c, Keys.ID));
        CHATS.remove(U.str(c, Keys.ID));
    }

    static Set<String> ids() { Set<String> s = new LinkedHashSet<>(); for (Map<String, Object> l : list()) s.add(U.str(l, Keys.ID)); return s; }
}
