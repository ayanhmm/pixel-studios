package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot: a check before it says it's done (2026-12-12). While it
 * works on one message of the owner's, the chat keeps what it drew and the videos it changed (check_todo). When the model
 * ends its turn, the studio looks at what is still unchecked: a drawing it made or changed and never looked at, a video that
 * still has a MUST FIX warning (the studio's own, as video_warnings reads them). If there is any, the model is told once for
 * that message (the same way the variants reminder works) and goes on; it fixes them or tells the owner why one stays.
 * (The tools that save or edit a video already add that video's warnings to their answers: AutopilotWarnings.)
 * lookAll reads the studio and runs before the chat's lock; after and nudge only write the chat.
 */
public final class AutopilotFinalCheck {
    private AutopilotFinalCheck() {}

    /** The tools that make or change a picture's drawing (look_at_picture checks them). */
    static final Set<String> DRAWS = Set.of("draw_picture", "compose_from_shapes", "change_drawing", "add_variant", "change_variant", "crop_picture");

    /** The video a tool's answer changed, or "" (a scene tool's answer is the scene: the video is the one it was given). */
    public static String videoOf(Map<String, Object> args, boolean ok, Map<String, Object> made) {
        if (!ok || made == null || !Util.str(made, Keys.KIND).equals("video") || Util.str(made, Keys.ACTION).equals("deleted")) return "";
        return Util.str(args, Keys.VIDEO_ID).isBlank() ? Util.str(made, Keys.ID) : Util.str(args, Keys.VIDEO_ID);
    }

    /** After a tool ran: keeps the to-check list. Under the chat's lock; reads nothing else. */
    public static void after(Map<String, Object> c, String tool, Map<String, Object> args, boolean ok, Map<String, Object> made) {
        Map<String, Object> todo = new LinkedHashMap<>(Util.map(c.get(AutopilotKeys.CHECK_TODO)));
        Map<String, Object> pics = new LinkedHashMap<>(Util.map(todo.get(Keys.IMAGES))), vids = new LinkedHashMap<>(Util.map(todo.get(Keys.REELS)));
        if (tool.equals("look_at_picture") && ok) pics.remove(Util.str(args, Keys.IMAGE_ID));
        if (tool.equals("delete_picture")) pics.remove(Util.str(args, Keys.IMAGE_ID));
        if (ok && DRAWS.contains(tool)) {
            String id = Util.str(args, Keys.IMAGE_ID).isBlank() && made != null ? Util.str(made, Keys.ID) : Util.str(args, Keys.IMAGE_ID);
            String name = made != null && !Util.str(made, Keys.NAME).isBlank() ? Util.str(made, Keys.NAME) : Util.str(args, Keys.NAME);
            if (!id.isBlank()) pics.put(id, name.isBlank() ? id : name);
        }
        String rid = videoOf(args, ok, made);
        if (!rid.isBlank()) vids.putIfAbsent(rid, !Util.str(args, Keys.VIDEO_ID).isBlank() || Util.str(made, Keys.NAME).isBlank() ? rid : Util.str(made, Keys.NAME));
        if (tool.equals("delete_video")) vids.remove(Util.str(args, Keys.VIDEO_ID));
        todo.put(Keys.IMAGES, pics);
        todo.put(Keys.REELS, vids);
        c.put(AutopilotKeys.CHECK_TODO, todo);
    }

    /**
     * Before the chat's lock, when the model ends its turn: each listed video's warnings as text (only when one is MUST FIX:
     * it leaves something out), by video id. todo is a copy of the chat's check_todo taken under the lock.
     */
    public static Map<String, String> lookAll(Map<String, Object> todo) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String rid : Util.map(todo.get(Keys.REELS)).keySet()) {
            List<Map<String, Object>> ws = AutopilotWarnings.fetch(rid);
            if (AutopilotWarnings.holdsBuild(ws) > 0) out.put(rid, Util.cut(AutopilotWarnings.all(ws), 2500).strip());
        }
        return out;
    }

    /**
     * When the model ends its turn: one reminder of what it made and didn't check, or null. Once per owner's message
     * (check_nudged is cleared when the owner writes or presses Continue); the list is cleared either way. Under the
     * chat's lock: warnings is what lookAll found before it.
     */
    public static String nudge(Map<String, Object> c, Map<String, String> warnings) {
        Map<String, Object> todo = Util.map(c.get(AutopilotKeys.CHECK_TODO));
        c.remove(AutopilotKeys.CHECK_TODO);
        if (todo.isEmpty() || Util.truthy(c, AutopilotKeys.CHECK_NUDGED)) return null;
        List<String> parts = new ArrayList<>();
        Map<String, Object> pics = Util.map(todo.get(Keys.IMAGES));
        if (!pics.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<String, Object> e : pics.entrySet()) names.add("“" + e.getValue() + "” (" + e.getKey() + ")");
            parts.add("you drew or changed " + String.join(", ", names) + " but didn't look at " + (pics.size() == 1 ? "it" : "them") + " afterwards: look_at_picture each one against what the owner asked (and the story), and fix what's wrong");
        }
        for (Map.Entry<String, Object> e : Util.map(todo.get(Keys.REELS)).entrySet()) {
            String w = warnings == null ? null : warnings.get(e.getKey());
            if (w != null) parts.add((e.getValue().equals(e.getKey()) ? "video " + e.getKey() : "video “" + e.getValue() + "” (" + e.getKey() + ")") + " still has warnings: " + w);
        }
        if (parts.isEmpty()) return null;
        c.put(AutopilotKeys.CHECK_NUDGED, true);
        return "Before you finish, a check of what you made: " + String.join("; ", parts) + ". Then read the owner's last message once more: do any part that isn't done, "
                + "or tell the owner plainly what is left and why (a warning that should stay, something you couldn't fix).";
    }
}
