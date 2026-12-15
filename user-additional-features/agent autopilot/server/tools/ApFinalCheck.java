package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot: a check before it says it's done (2026-12-12). While it
 * works on one message of the owner's, the chat keeps what it drew and the videos it changed (check_todo). When the model
 * ends its turn, the studio looks at what is still unchecked: a drawing it made or changed and never looked at, a video that
 * still has warnings that make it show less than it says. If there is any, the model is told once for that message (the
 * same way the variants reminder works) and goes on; it fixes them or tells the owner why one stays. A scene changed by a
 * scene tool also gets the video's warnings with its answer (warningsAfter), as create_video and update_video already did.
 * look and lookAll build the studio's state and run before the chat's lock; after and nudge only write the chat.
 */
public final class ApFinalCheck {
    private ApFinalCheck() {}

    /** The tools that make or change a picture's drawing (look_at_picture checks them). */
    static final Set<String> DRAWS = Set.of("draw_picture", "compose_from_shapes", "change_drawing", "add_variant", "change_variant", "crop_picture");
    /** Tools whose answer already carries the video's warnings (so the scene tools' extra is not added twice). */
    static final Set<String> HAS_WARNINGS = Set.of("create_video", "update_video", "video_warnings", "build_video");

    /** The video a tool's answer changed, or "" (a scene tool's answer is the scene: the video is the one it was given). */
    static String videoOf(Map<String, Object> args, boolean ok, Map<String, Object> made) {
        if (!ok || made == null || !U.str(made, Keys.KIND).equals("video") || U.str(made, Keys.ACTION).equals("deleted")) return "";
        return U.str(args, Keys.VIDEO_ID).isBlank() ? U.str(made, Keys.ID) : U.str(args, Keys.VIDEO_ID);
    }

    /**
     * Before the chat's lock: what a scene tool's answer gets about its video's warnings ("" for nothing). It builds the
     * studio's state, so it must not run under ApData.LOCK (the page's poll, the chat list and Stop wait on that lock).
     */
    public static String look(String tool, Map<String, Object> args, boolean ok, Map<String, Object> made) {
        String rid = videoOf(args, ok, made);
        return rid.isBlank() || HAS_WARNINGS.contains(tool) ? "" : warningsAfter(rid);
    }

    /** After a tool ran: keeps the to-check list; returns what look() found. Under the chat's lock; reads nothing else. */
    public static String after(Map<String, Object> c, String tool, Map<String, Object> args, boolean ok, Map<String, Object> made, String looked) {
        Map<String, Object> todo = new LinkedHashMap<>(U.map(c.get(AutopilotKeys.CHECK_TODO)));
        Map<String, Object> pics = new LinkedHashMap<>(U.map(todo.get(Keys.IMAGES))), vids = new LinkedHashMap<>(U.map(todo.get(Keys.REELS)));
        if (tool.equals("look_at_picture") && ok) pics.remove(U.str(args, Keys.IMAGE_ID));
        if (tool.equals("delete_picture")) pics.remove(U.str(args, Keys.IMAGE_ID));
        if (ok && DRAWS.contains(tool)) {
            String id = U.str(args, Keys.IMAGE_ID).isBlank() && made != null ? U.str(made, Keys.ID) : U.str(args, Keys.IMAGE_ID);
            String name = made != null && !U.str(made, Keys.NAME).isBlank() ? U.str(made, Keys.NAME) : U.str(args, Keys.NAME);
            if (!id.isBlank()) pics.put(id, name.isBlank() ? id : name);
        }
        String rid = videoOf(args, ok, made);
        if (!rid.isBlank()) vids.putIfAbsent(rid, !U.str(args, Keys.VIDEO_ID).isBlank() || U.str(made, Keys.NAME).isBlank() ? rid : U.str(made, Keys.NAME));
        if (tool.equals("delete_video")) vids.remove(U.str(args, Keys.VIDEO_ID));
        todo.put(Keys.IMAGES, pics);
        todo.put(Keys.REELS, vids);
        c.put(AutopilotKeys.CHECK_TODO, todo);
        return looked == null ? "" : looked;
    }

    /** The video's warnings after a scene tool changed it, or "" when it has none worth saying. Reads the state once. */
    static String warningsAfter(String rid) {
        try {
            List<ApVideoWarnings.Warning> ws = ApVideoWarnings.of(rid);
            if (ws == null || ws.stream().noneMatch(ApVideoWarnings::needsFix)) return "";
            return "\n\nThe video now has these warnings (fix them before you build):\n" + ApVideoWarnings.text(rid, ws);
        } catch (IOException | RuntimeException e) { return ""; }
    }

    /**
     * Before the chat's lock, when the model ends its turn: each listed video's warnings as text (only the ones that ask
     * for a fix), by video id. todo is a copy of the chat's check_todo taken under the lock.
     */
    public static Map<String, String> lookAll(Map<String, Object> todo) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String rid : U.map(todo.get(Keys.REELS)).keySet()) {
            try {
                List<ApVideoWarnings.Warning> ws = ApVideoWarnings.of(rid);
                if (ws != null && ws.stream().anyMatch(ApVideoWarnings::needsFix)) out.put(rid, U.cut(ApVideoWarnings.text(rid, ws), 2500).strip());
            } catch (IOException | RuntimeException ignored) { /* no warnings to give */ }
        }
        return out;
    }

    /**
     * When the model ends its turn: one reminder of what it made and didn't check, or null. Once per owner's message
     * (check_nudged is cleared when the owner writes or presses Continue); the list is cleared either way. Under the
     * chat's lock: warnings is what lookAll found before it.
     */
    public static String nudge(Map<String, Object> c, Map<String, String> warnings) {
        Map<String, Object> todo = U.map(c.get(AutopilotKeys.CHECK_TODO));
        c.remove(AutopilotKeys.CHECK_TODO);
        if (todo.isEmpty() || U.truthy(c, AutopilotKeys.CHECK_NUDGED)) return null;
        List<String> parts = new ArrayList<>();
        Map<String, Object> pics = U.map(todo.get(Keys.IMAGES));
        if (!pics.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<String, Object> e : pics.entrySet()) names.add("“" + e.getValue() + "” (" + e.getKey() + ")");
            parts.add("you drew or changed " + String.join(", ", names) + " but didn't look at " + (pics.size() == 1 ? "it" : "them") + " afterwards: look_at_picture each one against what the owner asked (and the story), and fix what's wrong");
        }
        for (Map.Entry<String, Object> e : U.map(todo.get(Keys.REELS)).entrySet()) {
            String w = warnings == null ? null : warnings.get(e.getKey());
            if (w != null) parts.add((e.getValue().equals(e.getKey()) ? "video " + e.getKey() : "video “" + e.getValue() + "” (" + e.getKey() + ")") + " still has warnings: " + w);
        }
        if (parts.isEmpty()) return null;
        c.put(AutopilotKeys.CHECK_NUDGED, true);
        return "Before you finish, a check of what you made: " + String.join("; ", parts) + ". Then read the owner's last message once more: do any part that isn't done, "
                + "or tell the owner plainly what is left and why (a warning that should stay, something you couldn't fix).";
    }
}
