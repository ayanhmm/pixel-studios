package pixelstudios.addons.autopilot.chat;

import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.ApData;
import pixelstudios.addons.autopilot.ApTools;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pixelstudios.addons.autopilot.ApTools.*;
import pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.ApTools.*;
import static pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApResources.*;
import static pixelstudios.addons.autopilot.tools.ApDocFixes.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;

/** Auto-pilot: jobs the open page does (builds, 3D saves), reverting a chat's changes and deleting it. */
public final class ApPageJobs {
    private ApPageJobs() {}

    // ------------------------------------------------------------ page jobs (builds) and revert
    /** Every build waiting for a page, or taken by one that went quiet for 20 minutes. */
    public static List<Object> waitingJobs() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> l : list()) {
            Map<String, Object> c = chat(U.str(l, "id"));
            if (c == null) continue;
            for (Map<String, Object> j : U.maps(c.get("page_jobs"))) {
                boolean stale = U.str(j, "state").equals("taken") && U.num(j, "taken_ms") < System.currentTimeMillis() - 20 * 60_000L;
                if (U.str(j, "state").equals("waiting") || stale) out.add(U.clean(U.obj("chat", U.str(c, "id"), "id", U.str(j, "id"), "kind", U.str(j, "kind"), "video", U.str(j, "video"), "title", U.str(j, "title"),
                        "spec", j.get("spec"), "image", U.str(j, "image"), "description", U.str(j, "description"), "tags", j.get("tags"), "aliases", j.get("aliases"))));   // (2026-12-09) what to make and save
            }
        }
        return out;
    }

    static String jobWhat(String kind) {
        return switch (kind) { case "character3d" -> "Saving the 3D character"; case "prop3d" -> "Making the 3D prop"; case "movement3d" -> "Making the movement"; default -> "Build of"; };
    }

    public static Map<String, Object> pageJob(Map<String, Object> c, String jobId, Map<String, Object> body) {
        Map<String, Object> j = null;
        for (Map<String, Object> x : U.maps(c.get("page_jobs"))) if (U.str(x, "id").equals(jobId)) j = x;
        if (j == null) throw new IllegalArgumentException("No such job");
        String state = U.str(body, "state");
        if (state.equals("taken")) {
            boolean stale = U.str(j, "state").equals("taken") && U.num(j, "taken_ms") < System.currentTimeMillis() - 20 * 60_000L;
            if (!U.str(j, "state").equals("waiting") && !stale) throw new IllegalStateException("Another page took it.");
            j.put("state", "taken"); j.put("taken_ms", System.currentTimeMillis());
            log(c, "page_job", "An Auto-pilot page is making “" + U.str(j, "title") + "”", "job", jobId);
        } else if (state.equals("done") || state.equals("failed")) {
            Map<String, Object> rep = U.map(body.get("report"));
            j.put("state", state); j.put("report", rep); j.put("finished", U.stamp());
            String failed = U.list(rep.get("failed")).isEmpty() ? "" : ", failed: " + U.cut(String.join("; ", U.list(rep.get("failed")).stream().map(String::valueOf).toList()), 400);
            String kind = U.str(j, "kind"), title = "“" + U.str(j, "title") + "”";
            boolean picture = kind.equals("character3d") || kind.equals("prop3d");
            String text = picture || kind.equals("movement3d")
                    ? (!state.equals("done") ? jobWhat(kind) + " " + title + " failed" + failed + "."
                        : picture ? (kind.equals("prop3d") ? "The 3D prop " : "The 3D character ") + title + " is saved to Catalog → Images as picture " + U.str(rep, "image") + "."
                        : "The movement " + title + " is saved as movement " + U.str(rep, "movement") + ".")
                    : (state.equals("done") ? "Build of " : "Build failed for ") + title + ": made " + U.list(rep.get("made")).size() + " scene(s)" + failed
                    + (U.truthy(rep, "built") ? ", compiled." : ", not compiled.");
            if (picture && state.equals("done") && !U.str(rep, "image").isBlank())
                U.list(c.get("made")).add(U.obj("kind", "image", "id", U.str(rep, "image"), "name", U.str(j, "title"), "action", U.str(j, "image").isBlank() ? "created" : "changed"));
            log(c, "page_job", text, "job", jobId, "ok", state.equals("done"));
            U.list(c.get("notes")).add(text);
        } else throw new IllegalArgumentException("state must be taken, done or failed");
        save(c);
        return j;
    }

    /** Puts back what this chat did, newest first: made videos and projects go to Recently deleted, changed videos get their earlier document back. */
    public static List<Object> revert(Map<String, Object> c) throws IOException {
        List<Object> report = new ArrayList<>();
        List<Map<String, Object>> made = U.maps(c.get("made"));
        for (int i = made.size() - 1; i >= 0; i--) {
            Map<String, Object> m = made.get(i);
            if (U.truthy(m, "reverted")) continue;
            String what = U.str(m, "kind") + " “" + U.str(m, "name") + "”";
            Resp r = null;
            if (U.str(m, "action").equals("created") && U.str(m, "kind").equals("video")) r = ApTools.api("DELETE", null, "reels", U.str(m, "id"));
            else if (U.str(m, "action").equals("created") && U.str(m, "kind").equals("project")) r = ApTools.api("DELETE", null, "projects", U.str(m, "id"));
            else if (U.str(m, "action").equals("changed")) {
                Map<String, Object> snap = U.map(U.map(c.get("snapshots")).get(U.str(m, "snapshot")));
                if (!snap.isEmpty()) r = ApTools.api("POST", U.obj("doc", snap.get("doc"), "apply", true, "mode", "update", "remove_extra", true), "reels", U.str(m, "id"), "import");
            } else if (U.str(m, "action").equals("deleted")) { report.add(what + ": restore it from Recently deleted"); continue; }
            boolean ok = r != null && (r.status() == 200 || r.status() == 404);
            if (ok) m.put("reverted", U.stamp());
            report.add(what + ": " + (r == null ? "nothing to put back" : ok ? (U.str(m, "action").equals("changed") ? "put back as it was" : "moved to Recently deleted") : ApTools.bad(r)));
        }
        log(c, "note", "Reverted this chat's changes: " + String.join("; ", report.stream().map(String::valueOf).toList()));
        U.list(c.get("notes")).add("The owner reverted this chat's changes: " + report);
        save(c);
        return report;
    }

    public static void delete(Map<String, Object> c) throws IOException {
        if (U.truthy(c, "pinned")) throw new IllegalStateException("Unpin it first: pinned chats can't be deleted.");
        Path f = file(U.str(c, "id")), to = ApData.dir().resolve("chats").resolve("deleted").resolve(U.str(c, "id") + ".json");
        Files.createDirectories(to.getParent());
        if (Files.exists(f)) Files.move(f, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        CHATS.remove(U.str(c, "id"));
    }

    static Set<String> ids() { Set<String> s = new LinkedHashSet<>(); for (Map<String, Object> l : list()) s.add(U.str(l, "id")); return s; }
}
