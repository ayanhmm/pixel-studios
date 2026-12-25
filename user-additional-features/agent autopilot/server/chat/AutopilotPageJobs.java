package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Auto-pilot: jobs the open page does (builds, 3D saves), reverting a chat's changes and deleting it. */
public final class AutopilotPageJobs {
    private AutopilotPageJobs() {}

    // ------------------------------------------------------------ page jobs (builds) and revert
    /** Every build waiting for a page, or taken by one that went quiet for 20 minutes. */
    public static List<Object> waitingJobs() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> l : list("", true)) {   // (2026-12-19) a workflow step's builds too
            Map<String, Object> c = chat(Util.str(l, Keys.ID));
            if (c == null) continue;
            for (Map<String, Object> j : Util.maps(c.get(AutopilotKeys.PAGE_JOBS))) {
                boolean stale = Util.str(j, Keys.STATE).equals("taken") && Util.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
                if (Util.str(j, Keys.STATE).equals("waiting") || stale) out.add(Util.clean(Util.obj(AutopilotKeys.CHAT, Util.str(c, Keys.ID), Keys.ID, Util.str(j, Keys.ID), Keys.KIND, Util.str(j, Keys.KIND), Keys.VIDEO, Util.str(j, Keys.VIDEO), Keys.TITLE, Util.str(j, Keys.TITLE),
                        Keys.SPEC, j.get(Keys.SPEC), Keys.IMAGE, Util.str(j, Keys.IMAGE), Keys.DESCRIPTION, Util.str(j, Keys.DESCRIPTION), Keys.TAGS, j.get(Keys.TAGS), Keys.ALIASES, j.get(Keys.ALIASES))));   // (2026-12-09) what to make and save
            }
        }
        return out;
    }

    static String jobWhat(String kind) {
        return switch (kind) { case "character3d" -> "Saving the 3D character"; case "prop3d" -> "Making the 3D prop"; case "movement3d" -> "Making the movement"; case "blockyprop" -> "Making the blocky prop"; case "blockyworld" -> "Making the blocky world"; case "blockychar" -> "Making the blocky character"; default -> "Build of"; };
    }

    public static Map<String, Object> pageJob(Map<String, Object> c, String jobId, Map<String, Object> body) {
        Map<String, Object> j = null;
        for (Map<String, Object> x : Util.maps(c.get(AutopilotKeys.PAGE_JOBS))) if (Util.str(x, Keys.ID).equals(jobId)) j = x;
        if (j == null) throw new IllegalArgumentException("No such job");
        String state = Util.str(body, Keys.STATE);
        if (state.equals("taken")) {
            boolean stale = Util.str(j, Keys.STATE).equals("taken") && Util.num(j, AutopilotKeys.TAKEN_MS) < System.currentTimeMillis() - 20 * 60_000L;
            if (!Util.str(j, Keys.STATE).equals("waiting") && !stale) throw new IllegalStateException("Another page took it.");
            j.put(Keys.STATE, "taken"); j.put(AutopilotKeys.TAKEN_MS, System.currentTimeMillis());
            log(c, "page_job", "An Auto-pilot page is making “" + Util.str(j, Keys.TITLE) + "”", "job", jobId);
        } else if (state.equals("done") || state.equals("failed")) {
            // (review 2026-12-11) a page that reports again (a retry after a lost answer) changes nothing the second time
            String now = Util.str(j, Keys.STATE);
            if (now.equals("done") || now.equals("failed")) return j;
            Map<String, Object> rep = Util.map(body.get(AutopilotKeys.REPORT));
            j.put(Keys.STATE, state); j.put(AutopilotKeys.REPORT, rep); j.put(Keys.FINISHED, Util.stamp());
            String failed = Util.list(rep.get(Keys.FAILED)).isEmpty() ? "" : ", failed: " + Util.cut(String.join("; ", Util.list(rep.get(Keys.FAILED)).stream().map(String::valueOf).toList()), 400);
            String kind = Util.str(j, Keys.KIND), title = "“" + Util.str(j, Keys.TITLE) + "”";
            boolean picture = kind.equals("character3d") || kind.equals("prop3d") || kind.equals("blockyprop") || kind.equals("blockyworld") || kind.equals("blockychar");
            String text = picture || kind.equals("movement3d")
                    ? (!state.equals("done") ? jobWhat(kind) + " " + title + " failed" + failed + "."
                        : picture ? (kind.equals("prop3d") ? "The 3D prop " : kind.equals("blockyprop") ? "The blocky prop " : kind.equals("blockyworld") ? "The blocky world " : kind.equals("blockychar") ? "The blocky character " : "The 3D character ") + title + " is saved to Catalog → Images as picture " + Util.str(rep, Keys.IMAGE) + "." + (Util.str(rep, "video").isBlank() ? "" : " Its camera flight is saved to Catalog → Videos as video " + Util.str(rep, "video") + ".")
                        : "The movement " + title + " is saved as movement " + Util.str(rep, Keys.MOVEMENT) + ".")
                    : (state.equals("done") ? "Build of " : "Build failed for ") + title + ": made " + Util.list(rep.get(Keys.MADE)).size() + " scene(s)" + failed
                    + (Util.truthy(rep, Keys.BUILT) ? ", compiled." : ", not compiled.")
                    + (kind.isBlank() || kind.equals("build") ? review(rep) : "");
            if ((kind.isBlank() || kind.equals("build")) && Util.truthy(rep, Keys.BUILT)) AutopilotWorkingVideo.compiled(c, Util.str(j, Keys.VIDEO));   // (2026-12-19) its review is due
            if (picture && state.equals("done") && !Util.str(rep, Keys.IMAGE).isBlank())
                Util.list(c.get(Keys.MADE)).add(Util.obj(Keys.KIND, "image", Keys.ID, Util.str(rep, Keys.IMAGE), Keys.NAME, Util.str(j, Keys.TITLE), Keys.ACTION, Util.str(j, Keys.IMAGE).isBlank() ? "created" : "changed", AutopilotKeys.TURN, j.get(AutopilotKeys.TURN)));
            log(c, "page_job", text, "job", jobId, "ok", state.equals("done"));
            Util.list(c.get(Keys.NOTES)).add(text);
        } else throw new IllegalArgumentException("state must be taken, done or failed");
        save(c);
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
