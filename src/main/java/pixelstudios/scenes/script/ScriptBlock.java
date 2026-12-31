package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One scene's lines in a script, its heading first. Only the lines of what changed are written again. */
final class ScriptBlock {
    private static final Pattern TITLE = Pattern.compile("(?u)^(\\s*(?:\\([^)]*\\))?\\s*)(?:[:.–—-]\\s*(.*?))?([\\s*]*)$");
    private static final Pattern VISUAL = Pattern.compile("(?iu)^(\\s*visuals?\\s*:\\s*)(.*)$");
    private static final Pattern SCREEN = Pattern.compile("(?iu)^(\\s*on-?\\s?screen(?:\\s+text)?\\s*:\\s*)(.*)$");
    private static final Pattern VOICE = Pattern.compile("(?iu)^(\\s*(?:vo|voice\\s?over|narration|narrator)(?:\\s*\\([^)]*\\))?\\s*:\\s*)(\\([a-z][^)]*\\)\\s*)?(.*)$");

    final List<String> lines = new ArrayList<>();

    ScriptBlock(String heading) { lines.add(heading); }

    /** A new scene's block. n: its number, for a script with numbered headings. */
    static ScriptBlock of(SceneSaid s, int n, boolean brackets) {
        ScriptBlock b = new ScriptBlock(brackets ? "[" + (s.title().isEmpty() ? "Scene " + n : s.title().replaceAll("[\\[\\]]", "")) + "]" : "Scene " + n + (s.title().isEmpty() ? "" : ": " + s.title()));
        b.label(VISUAL, "Visual: ", s.visual(), 1);
        b.label(SCREEN, "On-screen: ", s.text(), Math.max(1, b.last(VISUAL) + 1));
        b.exactly(s);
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
        if (all && now.cut() && now.say().isEmpty() && now.text().isEmpty()) return;   // a scene that is a whole piece of the script
        if (all && !now.title().isEmpty()) title(now.title());
        if (!now.cut() && (all ? !now.visual().isEmpty() : !was.visual().equals(now.visual()))) label(VISUAL, "Visual: ", now.visual(), 1);
        if (all || !was.text().equals(now.text())) label(SCREEN, "On-screen: ", now.text(), Math.max(1, last(VISUAL) + 1));
        if (all) { exactly(now); return; }
        if (!was.say().equals(now.say()) || !was.lines().equals(now.lines())) voice(was, now);
    }

    private void rename(String was, String now) {
        String h = lines.get(0), end = h.stripTrailing();
        if (end.strip().equals("[" + was + "]")) lines.set(0, h.replace(was, now));
        else if (end.endsWith(": " + was)) lines.set(0, end.substring(0, end.length() - was.length()) + now);
    }

    /** The heading's title, "" for none: "Scene 2 (Setup): One coin" is "One coin". */
    String title() {
        Matcher h = ScriptText.SCENE.matcher(lines.get(0));
        if (!h.matches()) return SceneSaid.flat(lines.get(0).strip().replaceAll("^\\[|\\]$", ""));
        Matcher m = TITLE.matcher(h.group(3));
        return m.matches() && m.group(2) != null ? SceneSaid.flat(m.group(2)) : "";
    }

    private void title(String name) {
        if (title().equals(name)) return;
        Matcher h = ScriptText.SCENE.matcher(lines.get(0));
        if (!h.matches()) { lines.set(0, "[" + name.replaceAll("[\\[\\]]", "") + "]"); return; }
        Matcher m = TITLE.matcher(h.group(3));
        lines.set(0, h.group(1) + h.group(2) + (m.matches() ? m.group(1).stripTrailing() + ": " + name + m.group(3) : ": " + name));
    }

    /** Its lines under the heading, as one text. */
    String body() { return SceneSaid.flat(String.join(" ", lines.subList(1, lines.size()))); }

    /** Whether a line says what it is (Visual, On-screen or VO). */
    boolean labelled() { return last(VISUAL) > 0 || last(SCREEN) > 0 || !voice().isEmpty(); }

    /** What these lines say about a scene. fresh: a block no scene has yet, where words with no label are spoken ones. */
    SceneSaid read(String id, boolean fresh) {
        String visual = "", text = "";
        List<SceneSaid.Line> said = new ArrayList<>(), plain = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            String l = lines.get(i);
            Matcher v = VISUAL.matcher(l), s = SCREEN.matcher(l), o = VOICE.matcher(l);
            if (v.matches()) { if (visual.isEmpty()) visual = SceneSaid.flat(v.group(2)); }
            else if (s.matches()) { if (text.isEmpty()) text = SceneSaid.flat(s.group(2)); }
            else if (o.matches()) { SceneSaid.Line x = spokenLine(o); if (!x.text().isEmpty()) said.add(x); }
            else if (fresh && !l.isBlank() && !l.strip().equals("---") && !l.matches("(?u)^\\s*[\\p{L} ]{1,20}:.*")) plain.add(new SceneSaid.Line(SceneSaid.flat(l), ""));
        }
        if (said.isEmpty()) said = plain;
        return new SceneSaid(id, title().matches("(?i)(clip|scene)\\s*\\d+") ? "" : title(), visual, text, SceneSaid.flat(String.join(" ", said.stream().map(SceneSaid.Line::text).toList())), said);
    }

    private static final Pattern FEELING = Pattern.compile("(?iu)^\\(\\s*([a-z][a-z0-9 _-]*?)(?:\\s+([0-9]*\\.?[0-9]+))?\\s*(?:;\\s*([^)]*?))?\\s*\\)\\s*$"), END_PAUSE = Pattern.compile("(?i)^(.*?)\\s*\\[\\s*pause\\s+([0-9]*\\.?[0-9]+)\\s*s?\\s*\\]$");

    /** The delivery of a spoken line, {name, strength or null, how to say it or ""}, or null. */
    static String[] feeling(String written) { Matcher m = FEELING.matcher(written); return m.matches() ? new String[]{m.group(1).toLowerCase(java.util.Locale.ROOT), m.group(2), m.group(3) == null ? "" : m.group(3).strip()} : null; }

    /** "[pause 0.6]" as seconds (at most 5). */
    static java.util.Optional<Double> pause(String written) { Matcher m = END_PAUSE.matcher(written); return m.matches() ? java.util.Optional.of(Math.min(5, Double.parseDouble(m.group(2)))) : java.util.Optional.empty(); }

    private static SceneSaid.Line spokenLine(Matcher o) {
        String[] f = o.group(2) == null ? null : feeling(o.group(2).strip());
        String how = f == null ? "" : "(" + f[0] + (f[1] == null ? "" : " " + SceneSaid.short1(Math.min(1, Double.parseDouble(f[1])))) + (f[2].isEmpty() ? "" : "; " + f[2]) + ")";
        String words = SceneSaid.flat((o.group(2) != null && f == null ? o.group(2) : "") + o.group(3));
        Matcher p = END_PAUSE.matcher(words);
        return p.matches() ? new SceneSaid.Line(p.group(1), how, "[pause " + SceneSaid.short1(Double.parseDouble(p.group(2))) + "]") : new SceneSaid.Line(words, how);
    }

    /** The spoken lines exactly as the scene has them: words, delivery and pauses. Lines that say it already stay as written. */
    private void exactly(SceneSaid now) {
        List<Integer> at = voice();
        if (now.say().isEmpty()) return;   // words the script has and the scene never had stay, as its Visual line does: a scene that lost its words lost them here too (follow)
        if (at.isEmpty()) {   // spoken words with no label get one
            List<String> said = new ArrayList<>(now.lines().stream().map(l -> ScriptText.bare(l.text())).toList());
            said.add(ScriptText.bare(now.say()));
            for (int i = 1; i < lines.size(); i++) { String w = ScriptText.bare(lines.get(i)); if (!w.isEmpty() && (said.contains(w) || w.length() > 8 && now.say().contains(w))) lines.set(i, "VO: " + lines.get(i).strip()); }
            at = voice();
        }
        List<String> have = new ArrayList<>(), put = new ArrayList<>();
        for (int i : at) have.add(lines.get(i));
        List<SceneSaid.Line> want = now.lines().isEmpty() && !now.say().isEmpty() ? List.of(new SceneSaid.Line(now.say(), "")) : now.lines(), is = read("", false).lines();
        if (want.size() == 1 && is.stream().allMatch(l -> l.feeling().equals(want.get(0).feeling())) && all(is).equals(all(want))) return;   // one narration, written over some lines
        List<String> left = new ArrayList<>(have);
        for (int k = 0; k < want.size(); k++) {
            SceneSaid.Line l = want.get(k);
            String old = left.stream().filter(h -> words(h).equals(ScriptText.bare(l.text()))).findFirst().orElse(want.size() == have.size() && left.contains(have.get(k)) ? have.get(k) : null);
            Matcher m = VOICE.matcher(old == null ? "VO: " : old);
            m.matches();
            if (old != null) left.remove(old);
            put.add(old != null && all(List.of(spokenLine(m))).equals(all(List.of(l))) && spokenLine(m).feeling().equals(l.feeling()) ? old : m.group(1) + l.written());
        }
        if (put.equals(have)) return;
        int first = at.isEmpty() ? end() : at.get(0);
        for (int k = at.size() - 1; k >= 0; k--) lines.remove((int) at.get(k));
        lines.addAll(first, put);
    }
    static String all(List<SceneSaid.Line> l) { return SceneSaid.flat(String.join(" ", l.stream().map(x -> x.text() + " " + x.pause()).toList())); }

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
