package pixelstudios.instructions;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * User's instructions → Creation style (2026-11-30): a library of ways to make things, kept like skills. Each card is
 * one style under a header (Visual style, Character design, Colour & light…): a title and how to do it. A project picks
 * at most one card per header (its page → User instructions → Creation style), and agents follow those when they write
 * its scripts and make its videos. Cards have no on/off: a card only counts where a project picked it. The cards,
 * headers, samples and routes are a {@link CardLibrary}; this class adds the projects' picks and
 * user-data/work/creation-styles.md (the whole library).
 *
 * <p>GET /styles → {styles, headers, file}; POST /styles {id?, header, title, text, by?}; POST /styles/&lt;id&gt;; DELETE
 * /styles/&lt;id&gt;; POST /styles/headers {name} | /headers/rename {from, to} | /headers/remove {name}. A project's
 * picks: POST /api/projects {id, styles: {header: card id}}.
 */
public final class Styles {
    private Styles() {}

    static final List<String> HEADERS = List.of("Visual style", "Character design", "Colour & light", "Places & backgrounds", "Camera & framing",
            "Animation & motion", "Narration & tone", "Story & script", "Music & sound", "Pacing & editing", "Text & captions", "Thumbnails & covers");
    static final CardLibrary LIB = new CardLibrary("styles", "cs", "header", "headers", "header", HEADERS, List.of("header", "title", "text", "by"),
            0, "how it's done", false, "style", "sample-creation-styles.md", U.obj("by", "you"));
    static {
        LIB.changed = Styles::writeText;
        LIB.extra = (body, x) -> U.str(x, "header").isEmpty() ? "A header's name is 1 to 40 characters." : null;
        LIB.moveCheck = (was) -> usedBy(U.str(was, "id")).isEmpty() ? null   // a style a project picked stays under its header
                : "Projects picked it under " + U.str(was, "header") + " (" + String.join(", ", usedBy(U.str(was, "id")).stream().map(String::valueOf).toList()) + "): pick another there first, or duplicate it.";
        LIB.folderRenamed = (from, to) -> {   // the projects' picks follow a header renamed
            for (Map<String, Object> pr : Store.PROJECTS.values()) {
                Map<String, Object> st = U.map(pr.get("styles"));
                if (st.containsKey(from)) { Map<String, Object> n = new LinkedHashMap<>(); st.forEach((k, v) -> n.put(k.equals(from) ? to : k, v)); pr.put("styles", n); StoreSaves.saveProject(pr); }
            }
        };
        LIB.cardGone = (id, unused) -> {   // projects that picked it: that header goes back to none
            for (Map<String, Object> pr : Store.PROJECTS.values()) {
                Map<String, Object> st = U.map(pr.get("styles"));
                if (st.containsValue(id)) { Map<String, Object> n = new LinkedHashMap<>(st); n.values().removeIf(id::equals); if (n.isEmpty()) pr.remove("styles"); else pr.put("styles", n); StoreSaves.saveProject(pr); }
            }
        };
    }
    public static final Map<String, Map<String, Object>> ALL = LIB.all;

    static Path textPath() { return LIB.dir().getParent().resolve("creation-styles.md"); }
    public static void load() { LIB.load(); }
    public static List<String> headers() { return LIB.folders(); }
    public static List<Object> list() { return LIB.list(); }
    public static String headerError(String h) { return LIB.folderError(h); }
    public static String error(Map<String, Object> x) { return LIB.error(x); }

    /** A project's picks as Markdown (part of project-instructions/<id>.md), or "" when it picked none. */
    static String projectText(Map<String, Object> p) {
        StringBuilder sb = new StringBuilder();
        for (String h : headers()) {
            Map<String, Object> x = ALL.get(U.str(U.map(p.get("styles")), h));
            if (x == null) continue;
            sb.append("\n### ").append(h).append(": ").append(U.str(x, "title")).append("\n\n").append(U.str(x, "text").strip()).append("\n");
        }
        return sb.isEmpty() ? "" : "\n## Creation style\n\nThe styles the owner picked for this project (its page → User instructions → Creation style), one per header."
                + " Keep to them in everything you write and make for it: scripts, image prompts, characters, places, scenes, music and thumbnails.\n" + sb;
    }

    static void writeText() {
        StringBuilder sb = new StringBuilder("# Creation styles\n\nThe owner's library of styles (Concepts → User's instructions → Creation style), like skills: ways to draw, colour, shoot, move, narrate and edit."
                + " A style only applies to a project that picked it: those picks are in project-instructions/<project id>.md. Read a style here when the owner names it. The studio keeps this file up to date.\n");
        String h = null;
        for (Object o : list()) {
            Map<String, Object> x = U.map(o);
            if (!U.str(x, "header").equals(h)) { h = U.str(x, "header"); sb.append("\n## ").append(h).append("\n"); }
            sb.append("\n### ").append(U.str(x, "title")).append(" (").append(U.str(x, "id")).append(")\n\n").append(U.str(x, "text").strip()).append("\n");
        }
        if (ALL.isEmpty()) sb.append("\n(None yet.)\n");
        CardLibrary.writeMarkdown(textPath(), sb.toString());
        Instructions.writeText();   // the projects' picks are in their instruction files
    }

    /** A project's picks: {header: card id}, at most one per header, each a card under that header; null when fine. */
    public static String picksError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "styles is {header: style id}";
        for (var e : U.map(v).entrySet()) {
            if (e.getValue() == null || "".equals(e.getValue())) continue;
            Map<String, Object> x = ALL.get(String.valueOf(e.getValue()));
            if (x == null) return "no creation style '" + e.getValue() + "'";
            if (!U.str(x, "header").equals(e.getKey())) return "the style “" + U.str(x, "title") + "” is under " + U.str(x, "header") + ", not " + e.getKey();
        }
        return null;
    }
    public static Map<String, Object> cleanPicks(Object v) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : U.map(v).entrySet()) if (e.getValue() != null && !"".equals(e.getValue())) out.put(e.getKey(), String.valueOf(e.getValue()));
        return out;
    }

    /** Projects that picked this card: their names. */
    static List<Object> usedBy(String id) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (U.map(p.get("styles")).containsValue(id)) out.add(U.str(p, "name"));
        return out;
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("styles")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return Resp.ok(U.obj("styles", list(), "headers", headers(), "file", Store.udRel(textPath())));
        return LIB.route(q);
    }
}
