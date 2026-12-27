package pixelstudios.scenes.script;

import pixelstudios.store.StoreSaves;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The script follows the scenes (2026-12-27, owner: "even when scenes are individually edited in clips editor, they should
 * also reflect in the script tab"). Whoever changes a scene (the Clips editor, the template editor, a voice, an agent) takes
 * {@link #before} first and calls {@link #follow} after. Only the lines of what changed are written: notes, scene headings
 * and other lines stay. Runs under Store.LOCK.
 */
public final class SceneScript {
    private static final int MAX_SCRIPT = 100_000, STEPS = 30;

    /** A change made: taking it back (Undo sends the old words again) gives the script back exactly as it was. */
    private record Step(List<SceneSaid> was, String script, List<SceneSaid> now, String written) {}
    private static final Map<String, Deque<Step>> DONE = new ConcurrentHashMap<>();

    /** The scenes as they are, for follow. */
    public static final class Before {
        private final List<SceneSaid> scenes;
        private Before(List<SceneSaid> scenes) { this.scenes = scenes; }
    }

    public static Before before(Map<String, Object> reel) { return new Before(SceneSaid.of(reel)); }

    /** The script written again where the scenes changed, and saved. */
    public static void follow(Map<String, Object> reel, Before before) {
        List<SceneSaid> now = SceneSaid.of(reel);
        if (now.equals(before.scenes)) return;
        String script = Util.str(reel, Keys.SCRIPT), back = taken(reel, before.scenes, now, script);
        String next = back != null ? back : ScriptWriter.write(script, before.scenes, now, false);
        if (back == null) {
            Deque<Step> steps = DONE.computeIfAbsent(Util.str(reel, Keys.ID), k -> new ArrayDeque<>());
            steps.push(new Step(before.scenes, script, now, next));
            while (steps.size() > STEPS) steps.removeLast();
        }
        save(reel, script, next);
    }

    /** Every scene written into the script as it is now (the Script tab's "Update from the scenes"). */
    public static void all(Map<String, Object> reel) {
        List<SceneSaid> now = SceneSaid.of(reel);
        String script = Util.str(reel, Keys.SCRIPT);
        save(reel, script, now.isEmpty() ? script : ScriptWriter.write(script, now, now, true));
    }

    private static String taken(Map<String, Object> reel, List<SceneSaid> was, List<SceneSaid> now, String script) {
        Deque<Step> steps = DONE.getOrDefault(Util.str(reel, Keys.ID), new ArrayDeque<>());
        for (Step s : new ArrayList<>(steps)) if (s.was.equals(now) && s.now.equals(was) && s.written.equals(script)) { steps.remove(s); return s.script; }
        return null;
    }

    private static void save(Map<String, Object> reel, String script, String next) {
        if (next.equals(script) || next.length() > MAX_SCRIPT) return;
        reel.put(Keys.SCRIPT, next);
        StoreSaves.saveScript(reel);
    }

    private SceneScript() {}
}
