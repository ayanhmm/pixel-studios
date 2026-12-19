package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.tools.AutopilotFinalCheck;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Auto-pilot: the video a chat works on (2026-12-19, the owner: "improving auto-pilot accuracy"). The chat keeps which video it
 * made or last changed ({@code working_video}: its id and title), so:
 * <ul>
 * <li>the standing instructions name it as "the video we are working on", and the summary of a shortened chat keeps that line
 *     (a new summary is written from the old one, so the line survives each shortening);</li>
 * <li>before its closing message, once per owner message, a chat that changed or built the video and hasn't read it since is
 *     told to read the video as it is now ({@code open_video}) and to write the closing message from that, quoting only the
 *     checks it ran on this video ({@code reread});</li>
 * <li>when a compile in this owner message wasn't reviewed (review_video was refused, failed, isn't installed, is turned off or
 *     simply wasn't run after the last compile), the closing message must say "I couldn't review it" and why: the model is
 *     told so, and when its closing message still doesn't say it, the studio adds the line itself ({@code review_state}).</li>
 * </ul>
 * Everything here runs under the chat's lock and reads nothing but the chat (and the owner's settings).
 */
final class AutopilotWorkingVideo {
    private AutopilotWorkingVideo() {}

    /** The tools that read a video as it is now (after them, the closing message may quote it). */
    static final Set<String> READS = Set.of("open_video", "video_warnings", "build_status", "check_built_video", "review_video");
    static final String LINE = "The video we are working on: ";
    static final String NO_REVIEW = "I couldn't review it";
    private static final Pattern SAYS_NO_REVIEW = Pattern.compile("couldn[’']?t review it|could not review it");
    private static final String READ = "read", WHY = "why";

    /** After a tool ran: keeps the working video, whether it was read since it changed, and the review of its last compile. */
    static void after(Map<String, Object> c, String tool, Map<String, Object> args, boolean ok, boolean denied, String error, Map<String, Object> made) {
        String asked = Util.str(args, Keys.VIDEO_ID).strip(), changed = AutopilotFinalCheck.videoOf(args, ok, made);
        Map<String, Object> w = Util.map(c.get(AutopilotKeys.WORKING_VIDEO));
        if (tool.equals("delete_video") && ok && asked.equals(Util.str(w, Keys.ID))) {   // gone: no video to work on until another is made
            c.remove(AutopilotKeys.WORKING_VIDEO); c.remove(AutopilotKeys.REREAD); c.remove(AutopilotKeys.REVIEW_STATE);
            return;
        }
        boolean built = ok && tool.equals("build_video") && !asked.isBlank();
        String rid = !changed.isBlank() ? changed : built ? asked : "";
        long turn = AutopilotTurnUndo.turn(c);
        if (!rid.isBlank()) {
            String name = made != null && Util.str(made, Keys.KIND).equals("video") && !Util.str(made, Keys.NAME).isBlank() ? Util.str(made, Keys.NAME)
                    : rid.equals(Util.str(w, Keys.ID)) ? Util.str(w, Keys.NAME) : "";
            c.put(AutopilotKeys.WORKING_VIDEO, Util.obj(Keys.ID, rid, Keys.NAME, name));
            c.put(AutopilotKeys.REREAD, Util.obj(Keys.VIDEO, rid, AutopilotKeys.TURN, turn, READ, false));   // changed: what was read before is out of date
            return;
        }
        Map<String, Object> rr = Util.map(c.get(AutopilotKeys.REREAD));
        if (ok && READS.contains(tool) && !asked.isBlank() && asked.equals(Util.str(rr, Keys.VIDEO))) rr.put(READ, true);
        if (tool.equals("review_video") && !asked.isBlank()) {
            String why = ok ? "" : denied ? "the owner said no to the review" : "the review couldn't run (" + Util.cut(error.strip(), 200) + ")";
            c.put(AutopilotKeys.REVIEW_STATE, Util.obj(Keys.VIDEO, asked, Keys.STATE, ok ? "done" : "refused", WHY, why, AutopilotKeys.TURN, turn));
        }
    }

    /** A compile finished (an Auto-pilot page built it): its review is due, and the video is read again before the closing message. */
    static void compiled(Map<String, Object> c, String rid) {
        if (rid.isBlank()) return;
        long turn = AutopilotTurnUndo.turn(c);
        c.put(AutopilotKeys.REVIEW_STATE, Util.obj(Keys.VIDEO, rid, Keys.STATE, "due", WHY, "", AutopilotKeys.TURN, turn));
        if (rid.equals(Util.str(Util.map(c.get(AutopilotKeys.REREAD)), Keys.VIDEO)) || Util.map(c.get(AutopilotKeys.REREAD)).isEmpty())
            c.put(AutopilotKeys.REREAD, Util.obj(Keys.VIDEO, rid, AutopilotKeys.TURN, turn, READ, false));
    }

    /** "The video we are working on: “title” (r-…)", or "" when the chat has none. */
    static String line(Map<String, Object> c) {
        Map<String, Object> w = Util.map(c.get(AutopilotKeys.WORKING_VIDEO));
        String id = Util.str(w, Keys.ID), name = Util.str(w, Keys.NAME);
        return id.isBlank() ? "" : LINE + (name.isBlank() ? id : "“" + name + "” (" + id + ")") + ".";
    }

    /** A new summary with the working video's line first (an older one of those lines, which a model may have copied, goes). */
    static String keepIn(Map<String, Object> c, String summary) {
        StringBuilder rest = new StringBuilder();
        for (String l : String.valueOf(summary).split("\n", -1)) if (!l.replaceFirst("^[\\s*•-]+", "").toLowerCase(Locale.ROOT).startsWith(LINE.toLowerCase(Locale.ROOT))) rest.append(l).append('\n');
        String l = line(c), body = rest.toString().strip();
        return l.isBlank() ? body : "- " + l + (body.isBlank() ? "" : "\n" + body);
    }

    /** Why the closing message must say "I couldn't review it", or null: a compile in this owner message that wasn't reviewed. */
    static String unreviewed(Map<String, Object> c) {
        Map<String, Object> r = Util.map(c.get(AutopilotKeys.REVIEW_STATE));
        if (r.isEmpty() || (long) Util.num(r, AutopilotKeys.TURN) != AutopilotTurnUndo.turn(c) || Util.str(r, Keys.STATE).equals("done")) return null;
        if (Util.str(r, Keys.STATE).equals("refused")) return Util.str(r, WHY).isBlank() ? "the review was refused" : Util.str(r, WHY);
        if (AutopilotToolOffering.tool("review_video") == null) return "reviewing compiled videos isn't installed (its tool folder is missing)";
        if (AutopilotChoices.load().reviewRounds() < 1) return "reviews after a Compile are turned off (Auto-pilot → ⚙ Settings)";
        return "I didn't review it after the last compile";
    }

    /** When the model ends its turn: one reminder (once per owner message) to read the video again before the closing message, or null. */
    static String nudge(Map<String, Object> c) {
        Map<String, Object> rr = Util.map(c.get(AutopilotKeys.REREAD));
        String why = unreviewed(c);
        boolean stale = !rr.isEmpty() && (long) Util.num(rr, AutopilotKeys.TURN) == AutopilotTurnUndo.turn(c) && !Util.truthy(rr, READ);
        if ((!stale && why == null) || Util.truthy(c, AutopilotKeys.CLOSE_NUDGED)) return null;
        c.put(AutopilotKeys.CLOSE_NUDGED, true);
        String rid = stale ? Util.str(rr, Keys.VIDEO) : Util.str(Util.map(c.get(AutopilotKeys.REVIEW_STATE)), Keys.VIDEO);
        StringBuilder s = new StringBuilder("Before your closing message: ");
        if (stale) s.append("read video ").append(rid).append(" as it is now with open_video (and build_status or video_warnings for what you report about them): the chat's summary and earlier answers may be out of date. "
                + "Write the closing message from those answers, and quote only checks and numbers that this video's own tool answers in this message showed; for a check you didn't run, say you didn't run it. ");
        if (why != null) s.append("Your last compile of video ").append(Util.str(Util.map(c.get(AutopilotKeys.REVIEW_STATE)), Keys.VIDEO)).append(" wasn't reviewed (").append(why)
                .append("), so your closing message must say \"").append(NO_REVIEW).append("\" and why, and must not quote review results.");
        return s.toString().strip();
    }

    /** The closing message as sent: with "I couldn't review it" and why added when it is required and the model left it out. */
    static String closing(Map<String, Object> c, String text) {
        String why = unreviewed(c);
        if (why == null || SAYS_NO_REVIEW.matcher(text.toLowerCase(Locale.ROOT)).find()) return text;
        return (text.isBlank() ? "" : text.strip() + "\n\n") + NO_REVIEW + ": " + why + ".";
    }
}
