package pixelstudios.scenes.script;

import java.util.ArrayList;
import java.util.List;

/** A script with no scene headings: only spoken words, so only they follow the scenes. */
final class PlainScript {
    static String write(String script, List<SceneSaid> was, List<SceneSaid> now) {
        List<String> ids = now.stream().map(SceneSaid::id).toList();
        String s = script;
        for (SceneSaid o : was) if (!ids.contains(o.id())) s = cut(s, o.say());
        String gap = script.contains("\n\n") ? "\n\n" : script.contains("\n") ? "\n" : " ";
        for (int i = 0; i < now.size(); i++) {
            SceneSaid n = now.get(i), o = was.stream().filter(x -> x.id().equals(n.id())).findFirst().orElse(null);
            String before = o == null ? "" : o.say();
            if (before.equals(n.say())) continue;
            if (!before.isEmpty()) { int at = s.indexOf(before); if (at >= 0) s = n.say().isEmpty() ? cut(s, before) : s.substring(0, at) + n.say() + s.substring(at + before.length()); }
            else if (!s.contains(n.say())) s = add(s, now.subList(0, i), n.say(), gap);
        }
        List<String> a = was.stream().map(SceneSaid::id).filter(ids::contains).toList(), b = ids.stream().filter(a::contains).toList();
        return a.equals(b) ? s : reorder(s, a, now);
    }

    private static String cut(String s, String words) {
        int at = words.isEmpty() ? -1 : s.indexOf(words);
        if (at < 0) return s;
        String head = s.substring(0, at), tail = s.substring(at + words.length());
        return head.isBlank() ? tail.stripLeading() : tail.isBlank() ? head.stripTrailing() : head + tail.stripLeading();
    }

    /** After the words of the nearest scene before it, else at the end. */
    private static String add(String s, List<SceneSaid> before, String words, String gap) {
        for (int i = before.size() - 1; i >= 0; i--) {
            String w = before.get(i).say();
            int at = w.isEmpty() ? -1 : s.indexOf(w);
            if (at >= 0) return s.substring(0, at + w.length()) + gap + words + s.substring(at + w.length());
        }
        return s.stripTrailing() + gap + words;
    }

    /** The scenes' words change places; what is written between them stays. Left alone unless each is found once, in order. */
    private static String reorder(String s, List<String> was, List<SceneSaid> now) {
        List<SceneSaid> spoken = now.stream().filter(n -> was.contains(n.id()) && !n.say().isEmpty()).toList();
        List<String> old = was.stream().map(id -> spoken.stream().filter(n -> n.id().equals(id)).map(SceneSaid::say).findFirst().orElse("")).filter(x -> !x.isEmpty()).toList();
        List<Integer> at = new ArrayList<>();
        int from = 0;
        for (String w : old) { int i = s.indexOf(w, from); if (i < 0) return s; at.add(i); from = i + w.length(); }
        StringBuilder out = new StringBuilder();
        int end = 0;
        for (int i = 0; i < old.size(); i++) { out.append(s, end, at.get(i)).append(spoken.get(i).say()); end = at.get(i) + old.get(i).length(); }
        return out.append(s.substring(end)).toString();
    }
}
