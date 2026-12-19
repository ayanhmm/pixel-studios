package addontests.autopilot.unit;

import pixelstudios.util.Util;
import java.lang.reflect.Method;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests of the video a chat works on (2026-12-19, the owner's "improving auto-pilot accuracy"): the working video is kept
 * from what a tool made or changed, its line survives a new summary (and an old copy of the line isn't kept twice), a changed
 * video must be read again before the closing message, and a refused review makes the closing message say "I couldn't review
 * it" when the model left it out.
 */
final class AutopilotWorkingVideoUnitTest {
    private AutopilotWorkingVideoUnitTest() {}

    private static final String CLS = "pixelstudios.addons.autopilot.chat.AutopilotWorkingVideo";

    private static Object call(String name, Class<?>[] types, Object... args) {
        try {
            Method m = Class.forName(CLS).getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) { throw new AssertionError(name + ": " + e, e); }
    }

    private static void after(Map<String, Object> c, String tool, Map<String, Object> args, boolean ok, boolean denied, String error, Map<String, Object> made) {
        call("after", new Class<?>[]{Map.class, String.class, Map.class, boolean.class, boolean.class, String.class, Map.class}, c, tool, args, ok, denied, error, made);
    }

    private static String str(String name, Map<String, Object> c) { return (String) call(name, new Class<?>[]{Map.class}, c); }

    static void run() {
        Map<String, Object> c = Util.obj("turn", 1L);
        eq(str("line", c), "");
        // a new video: it is the one we work on, and it hasn't been read since it changed
        after(c, "create_video", Util.obj(), true, false, "", Util.obj("kind", "video", "id", "r-abc", "name", "Kite day"));
        eq(str("line", c), "The video we are working on: “Kite day” (r-abc).");
        String nudge = str("nudge", c);
        check(nudge != null && nudge.contains("open_video") && nudge.contains("r-abc"), "a changed video is read again before the closing message", nudge);
        check(str("nudge", c) == null, "once per owner message");
        // reading it again marks it read; a tool with no video id marks nothing
        c.remove("close_nudged");
        after(c, "build_status", Util.obj(), true, false, "", null);
        check(str("nudge", c) != null, "a read with no video id isn't a read of this video");
        c.remove("close_nudged");
        after(c, "open_video", Util.obj("video_id", "r-abc"), true, false, "", null);
        check(str("nudge", c) == null, "read: no reminder");
        // the summary keeps the line first, once, whatever the model copied
        String kept = (String) call("keepIn", new Class<?>[]{Map.class, String.class}, c, "- The video we are working on: r-old.\n- The owner wants kites.");
        eq(kept, "- The video we are working on: “Kite day” (r-abc).\n- The owner wants kites.");
        // a refused review: the closing message says so (added when the model left it out, not twice when it said it)
        after(c, "review_video", Util.obj("video_id", "r-abc"), false, true, "", null);
        String closing = (String) call("closing", new Class<?>[]{Map.class, String.class}, c, "All done: the video is ready.");
        check(closing.endsWith("I couldn't review it: the owner said no to the review."), closing);
        String said = "I couldn’t review it, because you said no.";
        eq(call("closing", new Class<?>[]{Map.class, String.class}, c, said), said);
        // a review that ran: nothing is added; and a new owner message (turn) doesn't carry the old review's state over
        after(c, "review_video", Util.obj("video_id", "r-abc"), true, false, "", null);
        eq(call("closing", new Class<?>[]{Map.class, String.class}, c, "Done."), "Done.");
        after(c, "review_video", Util.obj("video_id", "r-abc"), false, false, "the tool failed", null);
        c.put("turn", 2L);
        eq(call("closing", new Class<?>[]{Map.class, String.class}, c, "Done."), "Done.");
        // the video is deleted: no video to work on
        after(c, "delete_video", Util.obj("video_id", "r-abc"), true, false, "", Util.obj("kind", "video", "id", "r-abc", "action", "deleted"));
        eq(str("line", c), "");
    }
}
