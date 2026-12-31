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
 *
 * <p>(2026-12-31, owner: "always in sync with each other and follow the same source of truth") The scenes are the one source of
 * truth: {@link #now} works the script out from them each time it is read, so it can't be behind, whoever changed a scene. A
 * change to the script is a change to its scenes ({@link ScriptEdits}).
 */
public final class SceneScript {
    private static final int MAX_SCRIPT = 100_000, STEPS = 30;

    /** A change made: taking it back (Undo sends the old words again) gives the script back exactly as it was. */
    private record Step(List<SceneSaid> was, String script, List<SceneSaid> now, String written) {}
    private static final java.util.Set<String> HELD = ConcurrentHashMap.newKeySet();
    private static final Map<String, Deque<Step>> DONE = new ConcurrentHashMap<>();

    /** The script as its scenes are now, with the notes, headings and other lines written in it. Nothing is saved. */
    public static String now(Map<String, Object> reel) {
        String script = Util.str(reel, Keys.SCRIPT);
        List<SceneSaid> scenes = SceneSaid.of(reel);
        if (scenes.isEmpty()) return script;
        if (scenes.stream().allMatch(SceneSaid::empty) && BARE.matcher(script).matches()) return "";   // nothing said yet: no words for search, or a post's {script}
        String next = ScriptWriter.write(script, scenes, scenes, true);
        return next.length() > MAX_SCRIPT ? script : next;
    }

    /** (2026-12-31, owner: "even though we have 2 clips added, the script shows no scene, why?") The script to read and edit: a
     *  video whose scenes say nothing yet has a heading for each, to write under. */
    public static String shown(Map<String, Object> reel) {
        String script = now(reel);
        return script.isBlank() ? ScriptWriter.fresh(SceneSaid.of(reel), false, List.of()) : script;
    }
    private static final java.util.regex.Pattern BARE = java.util.regex.Pattern.compile("(?i)\\s*((scene|clip|shot)\\s*\\d+\\s*)*");

    /** The scenes as they are, for follow. */
    public static final class Before {
        private final List<SceneSaid> scenes;
        private Before(List<SceneSaid> scenes) { this.scenes = scenes; }
    }

    public static Before before(Map<String, Object> reel) { return new Before(SceneSaid.of(reel)); }

    /** The script written again where the scenes changed, and saved. */
    public static void follow(Map<String, Object> reel, Before before) {
        List<SceneSaid> now = SceneSaid.of(reel);
        if (HELD.contains(Util.str(reel, Keys.ID)) || now.equals(before.scenes)) return;
        String script = Util.str(reel, Keys.SCRIPT), back = taken(reel, before.scenes, now, script);
        String next = back != null ? back : ScriptWriter.write(ScriptWriter.write(script, before.scenes, now, false), now, now, true);
        if (back == null) {
            Deque<Step> steps = DONE.computeIfAbsent(Util.str(reel, Keys.ID), k -> new ArrayDeque<>());
            steps.push(new Step(before.scenes, script, now, next));
            while (steps.size() > STEPS) steps.removeLast();
        }
        save(reel, script, next);
    }

    /** The script edited by hand: the scenes are changed to what it says (changes), then it is saved as they are. */
    public static void write(Map<String, Object> reel, String text, Runnable changes) {
        String id = Util.str(reel, Keys.ID), was = Util.str(reel, Keys.SCRIPT);
        HELD.add(id);   // the scenes changed here come from the script: it isn't written again for each
        try { changes.run(); } finally { HELD.remove(id); }
        reel.put(Keys.SCRIPT, text);
        String next = now(reel);
        reel.put(Keys.SCRIPT, was);
        save(reel, was, next);
    }

    /** Which scene each heading of the script is: ids in order, "" for a heading with no scene yet. */
    public static List<Object> headings(Map<String, Object> reel, String script) {
        ScriptText t = new ScriptText(script);
        Map<ScriptBlock, String> whose = new java.util.IdentityHashMap<>();
        ScriptWriter.match(t, SceneSaid.of(reel)).forEach((id, b) -> whose.put(b, id));
        return new ArrayList<>(t.blocks.stream().map(b -> (Object) whose.getOrDefault(b, "")).toList());
    }

    /** Every scene written into the script as it is now (the Script tab's "Update from the scenes"). */
    public static void all(Map<String, Object> reel) {
        save(reel, Util.str(reel, Keys.SCRIPT), now(reel));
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
