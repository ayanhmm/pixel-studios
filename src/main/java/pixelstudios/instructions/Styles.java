package pixelstudios.instructions;

import java.util.Collections;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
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
    public static final CardLibrary LIB = new CardLibrary("styles", "cs", "header", "headers", "header", HEADERS, List.of("header", "title", "text", "by"),
            0, "how it's done", false, "style", "sample-creation-styles.md", Util.obj(Keys.BY, "you"));
    static {
        LIB.changed = Styles::writeText;
        LIB.extra = (body, x) -> Util.str(x, Keys.HEADER).isEmpty() ? "A header's name is 1 to 40 characters." : null;
        LIB.moveCheck = (was) -> usedBy(Util.str(was, Keys.ID)).isEmpty() ? null   // a style a project picked stays under its header
                : "Projects picked it under " + Util.str(was, Keys.HEADER) + " (" + String.join(", ", usedBy(Util.str(was, Keys.ID)).stream().map(String::valueOf).toList()) + "): pick another there first, or duplicate it.";
        LIB.folderRenamed = (from, to) -> {   // the projects' picks follow a header renamed
            for (Map<String, Object> pr : Store.PROJECTS.values()) {
                Map<String, Object> st = Util.map(pr.get(Keys.STYLES));
                if (st.containsKey(from)) { Map<String, Object> n = new LinkedHashMap<>(); st.forEach((k, v) -> n.put(k.equals(from) ? to : k, v)); pr.put(Keys.STYLES, n); StoreSaves.saveProject(pr); }
            }
        };
        LIB.cardGone = (id, unused) -> {   // projects that picked it: that header goes back to none
            for (Map<String, Object> pr : Store.PROJECTS.values()) {
                Map<String, Object> st = Util.map(pr.get(Keys.STYLES));
                if (st.containsValue(id)) { Map<String, Object> n = new LinkedHashMap<>(st); n.values().removeIf(id::equals); if (n.isEmpty()) pr.remove(Keys.STYLES); else pr.put(Keys.STYLES, n); StoreSaves.saveProject(pr); }
            }
        };
    }
    public static final Map<String, Map<String, Object>> ALL = Collections.unmodifiableMap(LIB.all);   // (LIB.all itself)

    public static Path textPath() { return LIB.dir().getParent().resolve("creation-styles.md"); }
    public static void load() { LIB.load(); }
    public static List<String> headers() { return LIB.folders(); }
    public static List<Object> list() { return LIB.list(); }
    public static String headerError(String h) { return LIB.folderError(h); }
    public static String error(Map<String, Object> x) { return LIB.error(x); }

    /** A project's picks as Markdown (part of project-instructions/<id>.md), or "" when it picked none. */
    static String projectText(Map<String, Object> p) {
        StringBuilder sb = new StringBuilder();
        for (String h : headers()) {
            Map<String, Object> x = ALL.get(Util.str(Util.map(p.get(Keys.STYLES)), h));
            if (x == null) continue;
            sb.append("\n### ").append(h).append(": ").append(Util.str(x, Keys.TITLE)).append("\n\n").append(Util.str(x, Keys.TEXT).strip()).append("\n");
        }
        return sb.isEmpty() ? "" : "\n## Creation style\n\nThe styles the owner picked for this project (its page → User instructions → Creation style), one per header."
                + " Keep to them in everything you write and make for it: scripts, image prompts, characters, places, scenes, music and thumbnails.\n" + sb;
    }

    static void writeText() {
        StringBuilder sb = new StringBuilder("# Creation styles\n\nThe owner's library of styles (Concepts → User's instructions → Creation style), like skills: ways to draw, colour, shoot, move, narrate and edit."
                + " A style only applies to a project that picked it: those picks are in project-instructions/<project id>.md. Read a style here when the owner names it. The studio keeps this file up to date.\n");
        String h = null;
        for (Object o : list()) {
            Map<String, Object> x = Util.map(o);
            if (!Util.str(x, Keys.HEADER).equals(h)) { h = Util.str(x, Keys.HEADER); sb.append("\n## ").append(h).append("\n"); }
            sb.append("\n### ").append(Util.str(x, Keys.TITLE)).append(" (").append(Util.str(x, Keys.ID)).append(")\n\n").append(Util.str(x, Keys.TEXT).strip()).append("\n");
        }
        if (ALL.isEmpty()) sb.append("\n(None yet.)\n");
        CardLibrary.writeMarkdown(textPath(), sb.toString());
        Instructions.writeText();   // the projects' picks are in their instruction files
    }

    /** A project's picks: {header: card id}, at most one per header, each a card under that header; null when fine. */
    public static String picksError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "styles is {header: style id}";
        for (var e : Util.map(v).entrySet()) {
            if (e.getValue() == null || "".equals(e.getValue())) continue;
            Map<String, Object> x = ALL.get(String.valueOf(e.getValue()));
            if (x == null) return "no creation style '" + e.getValue() + "'";
            if (!Util.str(x, Keys.HEADER).equals(e.getKey())) return "the style “" + Util.str(x, Keys.TITLE) + "” is under " + Util.str(x, Keys.HEADER) + ", not " + e.getKey();
        }
        return null;
    }
    public static Map<String, Object> cleanPicks(Object v) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : Util.map(v).entrySet()) if (e.getValue() != null && !"".equals(e.getValue())) out.put(e.getKey(), String.valueOf(e.getValue()));
        return out;
    }

    /** Projects that picked this card: their names. */
    static List<Object> usedBy(String id) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Util.map(p.get(Keys.STYLES)).containsValue(id)) out.add(Util.str(p, Keys.NAME));
        return out;
    }

}
