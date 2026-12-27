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
        eq(ScriptWriter.write(SCRIPT, now, now, true), SCRIPT.replace("A man walks to the bakery.", "A man runs.").replace("A baker sent a man a bill for a smell.", "New words."));
    }
}
