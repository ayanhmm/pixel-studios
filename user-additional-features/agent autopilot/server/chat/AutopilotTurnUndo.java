package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-17) Undo one whole Auto-pilot turn: everything one owner message led to.
 * Each owner message starts a turn (a number kept in the chat). Before the first change to a video in a turn, the
 * video's document is kept; what the turn made (videos, projects, pictures) carries the turn's number. Undoing the
 * turn puts each video back as it was before the turn and moves what the turn made to Recently deleted.
 * Chats from before this keep the whole-chat Revert; their old turns have no number and can't be undone one by one.
 */
public final class AutopilotTurnUndo {
    private AutopilotTurnUndo() {}

    /** Tool groups that never change anything, so nothing is kept before them. */
    private static final Set<String> READ_ONLY = Set.of("reading", "guides");

    public static long turn(Map<String, Object> c) { return (long) Util.num(c, AutopilotKeys.TURN); }

    /** A new owner message: the next turn. */
    static long next(Map<String, Object> c) {
        long t = turn(c) + 1;
        c.put(AutopilotKeys.TURN, t);
        return t;
    }

    /** Before a tool runs: the first change to a video in this turn keeps the video as it was. */
    static void before(Map<String, Object> c, String group, Map<String, Object> args) {
        long t = turn(c);
        String rid = Util.str(args, Keys.VIDEO_ID).strip();
        if (t == 0 || rid.isBlank() || READ_ONLY.contains(group) || !rid.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return;
        synchronized (AutopilotData.LOCK) { if (snaps(c, t).containsKey(rid)) return; }
        Response r;
        try { r = AutopilotTools.api("GET", null, "reels", rid, "export"); } catch (IOException | RuntimeException e) { return; }
        if (r.status() != 200) return;   // no such video yet: nothing to put back
        synchronized (AutopilotData.LOCK) {
            Map<String, Object> s = Util.map(c.get(AutopilotKeys.SNAPSHOTS));
            String id = "sn-" + Util.hex(3);
            s.put(id, Util.obj(Keys.VIDEO, rid, Keys.DOC, Util.map(r.body()), Keys.AT, Util.stamp()));
            c.put(AutopilotKeys.SNAPSHOTS, s);
            Map<String, Object> turn = snaps(c, t);
            turn.put(rid, Util.obj(Keys.ID, id, Keys.NAME, Util.str(Util.map(r.body()), Keys.TITLE)));
            save(c);
        }
    }

    private static Map<String, Object> snaps(Map<String, Object> c, long t) {
        Map<String, Object> all = Util.map(c.get(AutopilotKeys.TURN_SNAPS));
        c.put(AutopilotKeys.TURN_SNAPS, all);
        Map<String, Object> turn = Util.map(all.get(String.valueOf(t)));
        all.put(String.valueOf(t), turn);
        return turn;
    }

    /** An import keeps cards the document doesn't name: the cards added since the copy was kept are removed (by name). */
    private static boolean dropNewCards(String rid, Map<String, Object> doc) throws IOException {
        Set<String> had = new java.util.HashSet<>();
        for (Map<String, Object> x : Util.maps(doc.get(Keys.IMAGES))) had.add(Util.str(x, Keys.NAME).strip().toLowerCase(java.util.Locale.ROOT));
        Response now = AutopilotTools.api("GET", null, "reels", rid);
        if (now.status() != 200) return false;
        boolean ok = true;
        for (Map<String, Object> card : Util.maps(Util.map(now.body()).get(Keys.IMAGES))) {
            if (had.contains(Util.str(card, Keys.NAME).strip().toLowerCase(java.util.Locale.ROOT))) continue;
            Response d = AutopilotTools.api("DELETE", null, "reels", rid, "images", Util.str(card, Keys.ID));
            if (d.status() != 200 && d.status() != 404) ok = false;
        }
        return ok;
    }

    /** Turns that changed or made something and aren't undone yet, oldest first. */
    public static List<Long> undoable(Map<String, Object> c) {
        Set<Long> out = new java.util.TreeSet<>();
        for (Map<String, Object> m : Util.maps(c.get(Keys.MADE)))
            if (m.get(AutopilotKeys.TURN) != null && !Util.truthy(m, AutopilotKeys.REVERTED)) out.add((long) Util.num(m, AutopilotKeys.TURN));
        for (Map.Entry<String, Object> e : Util.map(c.get(AutopilotKeys.TURN_SNAPS)).entrySet())
            if (!Util.map(e.getValue()).isEmpty()) try { out.add(Long.parseLong(e.getKey())); } catch (NumberFormatException ignored) { /* not a turn */ }
        return new ArrayList<>(out);
    }

    /** Puts back what one turn did, newest first; 0 means the newest turn that did something. Returns what happened, one line each. */
    public static List<Object> undo(Map<String, Object> c, long turn) throws IOException {
        List<Long> can = undoable(c);
        if (turn <= 0) turn = can.isEmpty() ? 0 : can.get(can.size() - 1);
        if (turn <= 0 || !can.contains(turn)) throw new IllegalArgumentException(turn <= 0 ? "Nothing to undo: no message here changed or made anything that isn't undone already." : "Message " + turn + " has nothing left to undo.");
        List<Object> report = new ArrayList<>();
        Set<String> gone = new LinkedHashSet<>();
        List<Map<String, Object>> made = Util.maps(c.get(Keys.MADE));
        for (int i = made.size() - 1; i >= 0; i--) {
            Map<String, Object> m = made.get(i);
            if (Util.truthy(m, AutopilotKeys.REVERTED) || m.get(AutopilotKeys.TURN) == null || (long) Util.num(m, AutopilotKeys.TURN) != turn) continue;
            String kind = Util.str(m, Keys.KIND), action = Util.str(m, Keys.ACTION), id = Util.str(m, Keys.ID);
            String what = kind + " “" + Util.str(m, Keys.NAME) + "”";
            if (action.equals("changed")) {   // a video comes back from the turn's own copy below; anything else stays
                if (kind.equals("video")) { m.put(AutopilotKeys.REVERTED, Util.stamp()); continue; }
                report.add(what + ": changed, and can't be put back from here");
                continue;
            }
            if (action.equals("deleted")) { report.add(what + ": restore it from Recently deleted"); m.put(AutopilotKeys.REVERTED, Util.stamp()); continue; }
            String path = kind.equals("video") ? "reels" : kind.equals("project") ? "projects" : kind.equals("image") ? "images" : "";
            if (!action.equals("created") || path.isEmpty() || id.isBlank()) { report.add(what + ": nothing to put back"); continue; }
            Response r = AutopilotTools.api("DELETE", null, path, id);
            boolean ok = r.status() == 200 || r.status() == 404;
            if (ok) { m.put(AutopilotKeys.REVERTED, Util.stamp()); if (kind.equals("video")) gone.add(id); }
            report.add(what + ": " + (ok ? "moved to Recently deleted" : AutopilotTools.bad(r)));
        }
        Map<String, Object> keep = Util.map(Util.map(c.get(AutopilotKeys.TURN_SNAPS)).get(String.valueOf(turn)));
        Map<String, Object> shots = Util.map(c.get(AutopilotKeys.SNAPSHOTS));
        boolean allBack = true;
        for (Map.Entry<String, Object> e : new LinkedHashMap<>(keep).entrySet()) {
            String rid = e.getKey();
            Map<String, Object> k = Util.map(e.getValue());
            if (gone.contains(rid)) continue;   // made in this turn: it went to Recently deleted
            Map<String, Object> snap = Util.map(shots.get(Util.str(k, Keys.ID)));
            String what = "video “" + (Util.str(k, Keys.NAME).isBlank() ? rid : Util.str(k, Keys.NAME)) + "”";
            if (snap.isEmpty()) { report.add(what + ": its earlier copy is missing"); allBack = false; continue; }
            Response r = AutopilotTools.api("POST", Util.obj(Keys.DOC, snap.get(Keys.DOC), Keys.APPLY, true, Keys.MODE, "update", Keys.REMOVE_EXTRA, true), "reels", rid, "import");
            boolean ok = r.status() == 200;
            if (ok) ok = dropNewCards(rid, Util.map(snap.get(Keys.DOC)));
            if (!ok) allBack = false;
            report.add(what + ": " + (ok ? "put back as it was before that message" : r.status() == 404 ? "it's deleted now, so there's nothing to put back" : r.status() == 200 ? "put back, but a card it added couldn't be removed" : AutopilotTools.bad(r)));
        }
        if (allBack) Util.map(c.get(AutopilotKeys.TURN_SNAPS)).remove(String.valueOf(turn));   // all back: a later change in this same turn keeps a fresh copy
        if (report.isEmpty()) report.add("Nothing to put back.");
        log(c, "note", "Undid what message " + turn + " did: " + String.join("; ", report.stream().map(String::valueOf).toList()), AutopilotKeys.TURN, turn);
        Util.list(c.get(Keys.NOTES)).add("Everything your answer to message " + turn + " changed or made was undone: " + report + ". Don't redo it unless the owner asks.");
        save(c);
        return report;
    }
}
