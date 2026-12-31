package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A script cut at its scene headings: what stands before the first one, a block for each, and the notes at the end.
 * Headings are "Scene 1 (Hook): The bill", or a name alone in brackets ("[Prayer by the river]") where there are none of
 * the first kind. A script with no headings has no blocks.
 */
final class ScriptText {
    static final Pattern SCENE = Pattern.compile("(?iu)^(\\s*(?:#+\\s*|\\*{1,2}\\s*)?(?:scene|clip|shot)\\s*)(\\d+)\\b(.*)$");
    private static final Pattern BRACKET = Pattern.compile("(?iu)^\\s*\\[(?!\\s*pause\\b)[^\\]]+\\]\\s*$");
    private static final Pattern NOTES = Pattern.compile("(?iu)^\\s*(#+\\s+.*|(notes?|sources?|credits?)\\s*(:.*)?)$");

    final boolean brackets;
    final List<String> head = new ArrayList<>(), tail = new ArrayList<>();
    final List<ScriptBlock> blocks = new ArrayList<>();

    ScriptText(String script) {
        List<String> lines = List.of(script.split("\n", -1));
        boolean numbered = lines.stream().anyMatch(l -> SCENE.matcher(l).matches());
        brackets = !numbered && lines.stream().anyMatch(l -> BRACKET.matcher(l).matches());
        Pattern heading = numbered ? SCENE : BRACKET;
        for (String l : lines) {
            boolean starts = (numbered || brackets) && heading.matcher(l).matches();
            if (starts) { if (!tail.isEmpty()) { blocks.get(blocks.size() - 1).lines.addAll(tail); tail.clear(); } blocks.add(new ScriptBlock(l)); }
            else if (blocks.isEmpty()) head.add(l);
            else if (!tail.isEmpty() || NOTES.matcher(l).matches()) tail.add(l);
            else blocks.get(blocks.size() - 1).lines.add(l);
        }
    }

    /** Where the notes at the end of lines with no headings begin (their count when there are none). */
    static int notes(List<String> lines) { for (int i = 1; i < lines.size(); i++) if (NOTES.matcher(lines.get(i)).matches()) return i; return lines.size(); }

    /** The text again, exactly as it was where nothing changed. */
    String text() {
        List<String> out = new ArrayList<>(head);
        for (ScriptBlock b : blocks) out.addAll(b.lines);
        out.addAll(tail);
        return String.join("\n", out);
    }

    /** After scenes came, went or moved: a blank line between them, and the numbers in order. */
    void tidy() {
        number();
        for (ScriptBlock b : blocks) {
            while (b.lines.size() > 1 && b.lines.get(b.lines.size() - 1).isBlank()) b.lines.remove(b.lines.size() - 1);
            b.lines.add("");
        }
        if (tail.isEmpty() && !blocks.isEmpty()) blocks.get(blocks.size() - 1).lines.remove(blocks.get(blocks.size() - 1).lines.size() - 1);
    }

    /** The headings' numbers, in order. */
    void number() {
        int n = 0;
        for (ScriptBlock b : blocks) { var m = SCENE.matcher(b.lines.get(0)); if (m.matches()) b.lines.set(0, m.group(1) + ++n + m.group(3)); }
    }

    /** The words alone: no feeling at the start, no pause marks, single spaces. */
    static String bare(String s) { return SceneSaid.flat(s.replaceFirst("^\\s*\\([A-Za-z][^)]*\\)", " ").replaceAll("(?i)\\[pause[^\\]]*\\]", " ")); }
}
