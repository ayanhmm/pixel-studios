package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One scene's lines in a script, its heading first. Only the lines of what changed are written again. */
final class ScriptBlock {
    private static final Pattern VISUAL = Pattern.compile("(?iu)^(\\s*visuals?\\s*:\\s*)(.*)$");
    private static final Pattern SCREEN = Pattern.compile("(?iu)^(\\s*on-?\\s?screen(?:\\s+text)?\\s*:\\s*)(.*)$");
    private static final Pattern VOICE = Pattern.compile("(?iu)^(\\s*(?:vo|voice\\s?over|narration|narrator)(?:\\s*\\([^)]*\\))?\\s*:\\s*)(\\([a-z][^)]*\\)\\s*)?(.*)$");

    final List<String> lines = new ArrayList<>();

    ScriptBlock(String heading) { lines.add(heading); }

    /** A new scene's block. n: its number, for a script with numbered headings. */
    static ScriptBlock of(SceneSaid s, int n, boolean brackets) {
        ScriptBlock b = new ScriptBlock(brackets ? "[" + (s.title().isEmpty() ? "Scene " + n : s.title().replaceAll("[\\[\\]]", "")) + "]" : "Scene " + n + (s.title().isEmpty() ? "" : ": " + s.title()));
        b.follow(new SceneSaid(s.id(), s.name(), "", "", "", List.of()), s, false);
        return b;
    }

    boolean says(SceneSaid s) { return !s.say().isEmpty() && spoken().equals(ScriptText.bare(s.say())) || !s.text().isEmpty() && lines.stream().map(SCREEN::matcher).anyMatch(m -> m.matches() && SceneSaid.flat(m.group(2)).equals(s.text())); }

    private String spoken() {
        List<String> out = new ArrayList<>();
        for (int i : voice()) out.add(words(lines.get(i)));
        return SceneSaid.flat(String.join(" ", out));
    }

    /** Written as the scene is now, where it differs from what it was (all: everything the scene has). */
    void follow(SceneSaid was, SceneSaid now, boolean all) {
        if (!was.name().equals(now.name()) && !was.title().isEmpty() && !now.title().isEmpty()) rename(was.title(), now.title());
        if (all ? !now.visual().isEmpty() : !was.visual().equals(now.visual())) label(VISUAL, "Visual: ", now.visual(), 1);
        if (all || !was.text().equals(now.text())) label(SCREEN, "On-screen: ", now.text(), Math.max(1, last(VISUAL) + 1));
        if (all || !was.say().equals(now.say()) || !was.lines().equals(now.lines())) voice(was, now);
    }

    private void rename(String was, String now) {
        String h = lines.get(0), end = h.stripTrailing();
        if (end.strip().equals("[" + was + "]")) lines.set(0, h.replace(was, now));
        else if (end.endsWith(": " + was)) lines.set(0, end.substring(0, end.length() - was.length()) + now);
    }

    private int last(Pattern p) { for (int i = lines.size() - 1; i > 0; i--) if (p.matcher(lines.get(i)).matches()) return i; return 0; }

    /** A line with a label of its own (Visual, On-screen): written, added at a place, or taken off. */
    private void label(Pattern p, String label, String words, int at) {
        for (int i = 1; i < lines.size(); i++) {
            Matcher m = p.matcher(lines.get(i));
            if (!m.matches()) continue;
            if (words.isEmpty()) lines.remove(i); else if (!SceneSaid.flat(m.group(2)).equals(words)) lines.set(i, m.group(1) + words);
            return;
        }
        if (!words.isEmpty()) lines.add(at, label + words);
    }

    private List<Integer> voice() { List<Integer> at = new ArrayList<>(); for (int i = 1; i < lines.size(); i++) if (VOICE.matcher(lines.get(i)).matches()) at.add(i); return at; }
    private static String words(String line) { Matcher m = VOICE.matcher(line); return m.matches() ? ScriptText.bare(m.group(3)) : ""; }

    /** What is spoken: a line that says the same keeps its feeling and its pauses. */
    private void voice(SceneSaid was, SceneSaid now) {
        List<Integer> at = voice();
        if (at.isEmpty()) {
            for (int i = 1; i < lines.size() && !was.say().isEmpty(); i++)   // spoken words with no label
                if (lines.get(i).contains(was.say())) { lines.set(i, lines.get(i).replace(was.say(), now.say())); return; }
            if (now.say().isEmpty()) return;
        }
        List<String> have = new ArrayList<>();
        for (int i : at) have.add(lines.get(i));
        List<String> put = now.lines().isEmpty() ? merged(have, now.say()) : felt(have, was, now);
        if (put.equals(have)) return;
        int first = at.isEmpty() ? end() : at.get(0);
        for (int k = at.size() - 1; k >= 0; k--) lines.remove((int) at.get(k));
        lines.addAll(first, put);
    }

    private int end() { int i = lines.size(); while (i > 1 && (lines.get(i - 1).isBlank() || lines.get(i - 1).strip().equals("---"))) i--; return i; }

    /** The scene's lines, each with its feeling. */
    private static List<String> felt(List<String> have, SceneSaid was, SceneSaid now) {
        List<String> left = new ArrayList<>(have), out = new ArrayList<>();
        for (SceneSaid.Line l : now.lines()) {
            String old = left.stream().filter(h -> words(h).equals(ScriptText.bare(l.text()))).findFirst().orElse(null);
            if (old != null) left.remove(old);
            boolean same = was.lines().isEmpty() || was.lines().contains(l);
            if (old != null && same) out.add(old);
            else if (old != null) { Matcher m = VOICE.matcher(old); m.matches(); out.add(m.group(1) + (l.feeling().isEmpty() ? "" : l.feeling() + " ") + m.group(3)); }
            else out.add("VO: " + (l.feeling().isEmpty() ? "" : l.feeling() + " ") + l.text());
        }
        return out;
    }

    /** The narration over the lines there: those it starts and ends with stay, the ones between become one. */
    private static List<String> merged(List<String> have, String say) {
        boolean pauses = say.toLowerCase().contains("[pause");
        if (SceneSaid.flat(String.join(" ", have.stream().map(ScriptBlock::words).toList())).equals(ScriptText.bare(say)) && !pauses) return have;
        List<String> top = new ArrayList<>(), bottom = new ArrayList<>(), mid = new ArrayList<>(have);
        String rest = say;
        while (!mid.isEmpty() && starts(rest, said(mid.get(0), pauses))) { rest = rest.substring(said(mid.get(0), pauses).length()).strip(); top.add(mid.remove(0)); }
        while (!mid.isEmpty() && starts(new StringBuilder(rest).reverse().toString(), new StringBuilder(said(mid.get(mid.size() - 1), pauses)).reverse().toString())) {
            String t = said(mid.get(mid.size() - 1), pauses);
            rest = rest.substring(0, rest.length() - t.length()).strip();
            bottom.add(0, mid.remove(mid.size() - 1));
        }
        if (!rest.isEmpty()) {
            Matcher m = VOICE.matcher(mid.isEmpty() ? "VO: " : mid.get(0));
            m.matches();
            top.add(m.group(1) + (m.group(2) == null ? "" : m.group(2)) + rest);
        }
        top.addAll(bottom);
        return top;
    }

    private static String said(String line, boolean pauses) { Matcher m = VOICE.matcher(line); m.matches(); return pauses ? SceneSaid.flat(m.group(3)) : words(line); }
    private static boolean starts(String all, String t) { return !t.isEmpty() && all.startsWith(t) && (all.length() == t.length() || all.charAt(t.length()) == ' '); }
}
