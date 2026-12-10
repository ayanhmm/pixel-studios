package pixelstudios.instructions;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * User's instructions → Guides (2026-12-01): how-to knowledge every project's agents can use, read when a task needs it
 * (how to draw and rig a jointed character, an animal's moving parts…). Not a rule that is always on (Global
 * Instructions), and not a taste a project picks one of (Creation style): each guide has a title, a topic, a short
 * "read it when…" and its full text. The owner chose this third place because long how-to cards were sitting under a
 * Creation style header, where a project could pick only one of them, so most projects never got them.
 *
 * <p>Agents see the list (title, when) in user-instructions.md and read the full text in user-data/work/guides.md when
 * a task matches. GET /guides → {guides, topics, file}; POST /guides {id?, title, text, when?, group?, by?}; POST
 * /guides/&lt;id&gt;; DELETE /guides/&lt;id&gt;; POST /guides/topics {name} | /topics/rename {from, to} | /topics/remove {name}.
 */
public final class Guides {
    private Guides() {}

    static final List<String> GROUPS = List.of("Characters & rigs", "Animals & things", "Places & scenes", "Movement & timing", "Other");
    static final CardLibrary LIB = new CardLibrary("guides", "gd", "group", "topics", "topic", GROUPS, List.of("title", "text", "group", "when", "by"),
            0, "the guide", true, "guide", "sample-guides.md", U.obj("group", "Other", "by", "you"));
    static {
        LIB.changed = Guides::writeText;
        LIB.extra = (body, x) -> U.str(x, "when").length() > 300 ? "“Read it when” is at most 300 characters." : null;
    }
    static final Map<String, Map<String, Object>> ALL = LIB.all;

    static Path textPath() { return LIB.dir().getParent().resolve("guides.md"); }
    public static void load() { LIB.load(); }
    public static List<String> topics() { return LIB.folders(); }
    public static List<Object> list() { return LIB.list(); }

    /** The list agents see in user-instructions.md: each guide's title, id and when to read it (the text is in guides.md). */
    static String indexText() {
        if (ALL.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n## Guides (read the one a task needs)\n\nThe owner's how-to guides for every project (Concepts → User's instructions → Guides). They aren't rules to apply every time:"
                + " when a task matches one, read its full text in guides.md beside this file (under its title) and follow it. Keep the guides good: when you find one is wrong, out of date or missing something that would have made your task go better (a step that didn't work, a number that was off, a check you had to work out yourself), update it yourself so it serves the next task better: POST /api/guides/<id> {text, when?} (fix or add to the text; keep its title and topic; don't remove what still holds), or POST /api/guides for a new one. Say in your reply which guide you changed and why.\n\n");
        for (Object o : list()) {
            Map<String, Object> x = U.map(o);
            sb.append("- **").append(U.str(x, "title")).append("** (").append(U.str(x, "id")).append(")");
            if (!U.str(x, "when").isBlank()) sb.append(": read it when ").append(U.str(x, "when").strip().replaceFirst("^(?i)read it when\\s*", ""));
            sb.append("\n");
        }
        return sb.toString();
    }

    static void writeText() {
        StringBuilder sb = new StringBuilder("# Guides\n\nThe owner's how-to guides (Concepts → User's instructions → Guides), for every project. user-instructions.md lists them with when to read each;"
                + " read the one a task needs here and follow it. Keep the guides good: when you find one is wrong, out of date or missing something that would have made your task go better (a step that didn't work, a number that was off, a check you had to work out yourself), update it yourself so it serves the next task better: POST /api/guides/<id> {text, when?} (fix or add to the text; keep its title and topic; don't remove what still holds), or POST /api/guides for a new one. Say in your reply which guide you changed and why. The studio keeps this file up to date.\n");
        String g = null;
        for (Object o : list()) {
            Map<String, Object> x = U.map(o);
            if (!U.str(x, "group").equals(g)) { g = U.str(x, "group"); sb.append("\n## ").append(g).append("\n"); }
            sb.append("\n### ").append(U.str(x, "title")).append(" (").append(U.str(x, "id")).append(")\n\n");
            if (!U.str(x, "when").isBlank()) sb.append("_Read it when ").append(U.str(x, "when").strip().replaceFirst("^(?i)read it when\\s*", "")).append("_\n\n");
            sb.append(U.str(x, "text").strip()).append("\n");
        }
        if (ALL.isEmpty()) sb.append("\n(None yet.)\n");
        CardLibrary.writeMarkdown(textPath(), sb.toString());
        Instructions.writeText();   // its list is in user-instructions.md
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("guides")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return Resp.ok(U.obj("guides", list(), "topics", topics(), "file", Store.udRel(textPath())));
        return LIB.route(q);
    }
}
