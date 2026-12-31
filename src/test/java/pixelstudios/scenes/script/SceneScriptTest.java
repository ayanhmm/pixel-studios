package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a script follows its scenes (2026-12-27). */
public final class SceneScriptTest {
    private SceneScriptTest() {}

    private static final String SCRIPT = """
            A story about a smell.

            Scene 1 (Hook · 3D scene): The bill
            Visual: A man walks to the bakery.
            On-screen: A BILL
            VO: (curious 0.6) A baker sent a man a bill for a smell.

            Scene 2 (Setup): One coin
            Visual: He stops at the window.
            VO: (neutral 0.5) The man had one coin. [pause 0.3]
            VO: (calm 0.4) So he just stood there, breathing.
            (keep this shot long)

            # Notes
            Source: an old folk tale.""";

    private static final SceneSaid ONE = scene("a", "The bill", "A man walks to the bakery.", "A BILL", "A baker sent a man a bill for a smell.");
    private static final SceneSaid TWO = scene("b", "One coin", "He stops at the window.", "", "The man had one coin. So he just stood there, breathing.");

    public static void run() {
        lines();
        spoken();
        structure();
        fromTheScript();
        plain();
        wholeScript();
        twoWays();
        emptyScenes();
    }

    private static final String TWO_WAYS = "Scene 1 (Hook): A\nVisual: a\nVO: (sad 0.5) One. [pause 0.2]\nVO: Two.\n(my note)\n\nScene 2: B\nVisual: b\nVO: Three.\n\n# Notes\nn";
    private static java.util.Map<String, Object> video(String script) {
        return new java.util.LinkedHashMap<>(pixelstudios.util.Util.obj("id", "r-t", "script", script, "clips", List.of(
                pixelstudios.util.Util.obj("id", "a", "name", "A", "prompt", "a", "narration", "One. Two.", "lines", List.of(pixelstudios.util.Util.obj("text", "One.", "emotion", "sad", "intensity", 0.5, "pause_after", 0.2), pixelstudios.util.Util.obj("text", "Two."))),
                pixelstudios.util.Util.obj("id", "b", "name", "B", "prompt", "b", "narration", "Three."))));
    }
    /** (2026-12-31) The script is always what the scenes say, and reading it back changes nothing. */
    static void twoWays() {
        for (String s : List.of(TWO_WAYS, "", "Old prose nobody says.", TWO_WAYS.replace("Two.", "Other words."), TWO_WAYS + "\nSources: x")) {
            var v = video(s);
            String now = SceneScript.now(v);
            v.put("script", now);
            eq(SceneScript.now(v), now);
            var p = ScriptEdits.plan(v, now, false);
            check(p.gone().isEmpty() && p.scenes().stream().allMatch(w -> w.change().isEmpty()), p);
            check(now.contains("VO: (sad 0.5) One. [pause 0.2]\nVO: Two."), now);
        }
        eq(SceneScript.now(video(TWO_WAYS)), TWO_WAYS);
        check(SceneScript.now(video("Old prose nobody says.")).endsWith("# Notes\nOld prose nobody says."), "prose kept");
        var moved = ScriptEdits.plan(video(TWO_WAYS), "Scene 1: B\nVisual: b\nVO: Three.\n\nScene 2: A\nVisual: a\nVO: (sad 0.5) One. [pause 0.2]\nVO: Two.", false);
        check(moved.scenes().get(0).id().equals("b") && moved.scenes().get(1).id().equals("a") && moved.scenes().stream().allMatch(w -> w.change().isEmpty()), moved);
        var swapped = ScriptEdits.plan(video(TWO_WAYS), TWO_WAYS.replace("Scene 1 (Hook): A\nVisual: a\nVO: (sad 0.5) One. [pause 0.2]\nVO: Two.\n(my note)\n\n", "") + "", false);
        check(swapped.gone().equals(List.of("a")) && swapped.scenes().size() == 1, swapped);
    }

    /** (2026-12-31) Scenes that say nothing yet: a heading each to write under, and no words for a post. */
    static void emptyScenes() {
        java.util.function.Function<String, java.util.Map<String, Object>> v = script -> new java.util.LinkedHashMap<>(pixelstudios.util.Util.obj("id", "r-e", "script", script, "clips",
                List.of(pixelstudios.util.Util.obj("id", "a", "name", "Clip 1", "prompt", ""), pixelstudios.util.Util.obj("id", "b", "name", "Clip 2", "prompt", ""))));
        eq(SceneScript.shown(v.apply("")), "Scene 1\n\nScene 2");
        eq(SceneScript.now(v.apply("")), "");
        eq(SceneScript.now(v.apply("Scene 1\n\nScene 2")), "");
        eq(SceneScript.headings(v.apply(""), SceneScript.shown(v.apply(""))), List.of("a", "b"));
        var same = ScriptEdits.plan(v.apply(""), "Scene 1\n\nScene 2", false);
        check(same.gone().isEmpty() && same.scenes().stream().allMatch(w -> w.id() != null && w.change().isEmpty()), same);
        var more = ScriptEdits.plan(v.apply(""), "Scene 1\nVisual: Rain.\n\nScene 2\n\nScene 3\nVO: Hello.", false);   // written under one, and one more
        check(more.gone().isEmpty() && more.scenes().stream().map(ScriptEdits.Want::id).toList().equals(java.util.Arrays.asList("a", "b", null)) && "Rain.".equals(more.scenes().get(0).change().get("prompt")), more);
        var less = ScriptEdits.plan(v.apply(""), "Scene 1", false);
        check(less.gone().equals(List.of("b")), less);
    }

    private static SceneSaid scene(String id, String name, String visual, String text, String say) { return new SceneSaid(id, name, visual, text, say, List.of()); }
    private static String after(SceneSaid... now) { return ScriptWriter.write(SCRIPT, List.of(ONE, TWO), List.of(now), false); }

    static void lines() {
        eq(after(ONE, TWO), SCRIPT);
        eq(after(scene("a", "The bill", "A man runs.", "PAY UP", ONE.say()), TWO), SCRIPT.replace("A man walks to the bakery.", "A man runs.").replace("A BILL\n", "PAY UP\n"));
        eq(after(scene("a", "The invoice", ONE.visual(), "", ONE.say()), TWO), SCRIPT.replace("The bill\n", "The invoice\n").replace("On-screen: A BILL\n", ""));
        eq(after(ONE, scene("b", TWO.name(), TWO.visual(), "ONE COIN", TWO.say())), SCRIPT.replace("the window.\n", "the window.\nOn-screen: ONE COIN\n"));
    }

    static void spoken() {
        // the line that didn't change keeps its feeling and its pause; the changed one keeps its feeling
        eq(after(ONE, scene("b", TWO.name(), TWO.visual(), "", "The man had one coin. He only smelled the bread.")), SCRIPT.replace("So he just stood there, breathing.", "He only smelled the bread."));
        SceneSaid felt = new SceneSaid("b", TWO.name(), TWO.visual(), "", "The man had one coin. He cried.", List.of(new SceneSaid.Line("The man had one coin.", "(neutral 0.5)"), new SceneSaid.Line("He cried.", "(sad 0.8)")));
        eq(after(ONE, felt), SCRIPT.replace("VO: (calm 0.4) So he just stood there, breathing.", "VO: (sad 0.8) He cried."));
        eq(after(ONE, scene("b", TWO.name(), TWO.visual(), "", "")), SCRIPT.replace("VO: (neutral 0.5) The man had one coin. [pause 0.3]\nVO: (calm 0.4) So he just stood there, breathing.\n", ""));
    }

    static void structure() {
        String moved = after(TWO, ONE);
        check(moved.indexOf("Scene 1 (Setup): One coin") > 0 && moved.indexOf("Scene 2 (Hook · 3D scene): The bill") > moved.indexOf("One coin") && moved.endsWith("# Notes\nSource: an old folk tale.") && moved.startsWith("A story about a smell."), moved);
        String gone = after(TWO);
        check(!gone.contains("The bill") && gone.contains("Scene 1 (Setup): One coin") && gone.contains("(keep this shot long)") && gone.contains("# Notes"), gone);
        String more = after(ONE, scene("c", "The judge", "A judge sits.", "", "Then came a judge."), TWO);
        check(more.contains("Scene 2: The judge\nVisual: A judge sits.\nVO: Then came a judge.\n\nScene 3 (Setup): One coin"), more);
        String brackets = "[Dawn]\nVO: The sun rose.\n\n[Dusk]\nVO: The sun set.";
        List<SceneSaid> was = List.of(scene("a", "Dawn", "x", "", "The sun rose."), scene("b", "Dusk", "y", "", "The sun set."));
        eq(ScriptWriter.write(brackets, was, List.of(was.get(1), was.get(0)), false), "[Dusk]\nVO: The sun set.\n\n[Dawn]\nVO: The sun rose.");
    }

    /** Split into clips makes scenes whose idea is a piece of the script: making or removing them changes nothing. */
    static void fromTheScript() {
        List<SceneSaid> cut = new ArrayList<>();
        cut.add(scene("a", "Clip 1", SceneSaid.flat(SCRIPT.substring(SCRIPT.indexOf("Scene 1"), SCRIPT.indexOf("\n\nScene 2"))), "", ""));
        cut.add(scene("b", "Clip 2", SceneSaid.flat(SCRIPT.substring(SCRIPT.indexOf("Scene 2"), SCRIPT.indexOf("\n\n# Notes"))), "", ""));
        eq(ScriptWriter.write(SCRIPT, List.of(), cut, false), SCRIPT);
        eq(ScriptWriter.write(SCRIPT, cut, List.of(), false), SCRIPT);
    }

    static void plain() {
        String s = "Nobody sleeps. Something hisses. It was cold.";
        List<SceneSaid> was = List.of(scene("a", "", "v", "", "Nobody sleeps."), scene("b", "", "v", "", "Something hisses."), scene("c", "", "v", "", "It was cold."));
        eq(ScriptWriter.write(s, was, List.of(was.get(0), scene("b", "", "v", "", "Something growls."), was.get(2)), false), "Nobody sleeps. Something growls. It was cold.");
        eq(ScriptWriter.write(s, was, List.of(was.get(2), was.get(0), was.get(1)), false), "It was cold. Nobody sleeps. Something hisses.");
        eq(ScriptWriter.write(s, was, List.of(was.get(0), was.get(2)), false), "Nobody sleeps. It was cold.");
        eq(ScriptWriter.write(s, was, List.of(was.get(0), scene("d", "", "v", "", "A door creaked."), was.get(1), was.get(2)), false), "Nobody sleeps. A door creaked. Something hisses. It was cold.");
        String noted = "Nobody sleeps.\nIt was cold.\n\nSources: a book.\nMore of it.";
        List<SceneSaid> two = List.of(was.get(0), was.get(2));
        eq(ScriptWriter.write(noted, two, List.of(was.get(0), was.get(2), scene("e", "", "", "", "The end.")), false), "Nobody sleeps.\nIt was cold.\nThe end.\n\nSources: a book.\nMore of it.");
        eq(ScriptWriter.write(noted, two, List.of(was.get(2)), false), "It was cold.\n\nSources: a book.\nMore of it.");
        check(ScriptWriter.write(noted, two, two, true).startsWith("Scene 1\nVisual: v\nVO: Nobody sleeps.") && ScriptWriter.write(noted, two, two, true).endsWith("\n\nSources: a book.\nMore of it."), ScriptWriter.write(noted, two, two, true));
    }

    static void wholeScript() {
        eq(ScriptWriter.write("", List.of(), List.of(ONE), false), "Scene 1: The bill\nVisual: A man walks to the bakery.\nOn-screen: A BILL\nVO: A baker sent a man a bill for a smell.");
        eq(ScriptWriter.write("", List.of(), List.of(scene("a", "Clip 1", "", "", "")), false), "");
        List<SceneSaid> now = List.of(scene("a", "The bill", "A man runs.", "A BILL", "New words."), TWO);
        eq(ScriptWriter.write(SCRIPT, now, now, true), SCRIPT.replace("A man walks to the bakery.", "A man runs.").replace("(curious 0.6) A baker sent a man a bill for a smell.", "New words.")
                .replace("VO: (neutral 0.5) The man had one coin. [pause 0.3]\nVO: (calm 0.4) So he just", "VO: The man had one coin. So he just"));   // (2026-12-31) a delivery its scene doesn't have isn't said
    }
}
