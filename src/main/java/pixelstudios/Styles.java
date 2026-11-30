package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creation style (Concepts → User's instructions → Creation style, 2026-11-30): a library of ways to make things, kept
 * like skills. Each card is one style under a header (Visual style, Character design, Colour & light…): a title and how
 * to do it. A project picks at most one card per header (its page → User instructions → Creation style), and agents
 * follow those when they write its scripts and make its videos. Cards have no on/off: a card only counts where a
 * project picked it. One file per card in user-data/work/styles/; user-data/work/creation-styles.md lists them all.
 *
 * <p>GET /styles → {styles, headers, samples?}; POST /styles {id?, header, title, text, by?}; POST /styles/&lt;id&gt;;
 * DELETE /styles/&lt;id&gt;; POST /styles/headers {name} | /headers/rename {from, to} | /headers/remove {name}.
 * A project's picks: POST /api/projects {id, styles: {header: card id}}.
 */
final class Styles {
    private Styles() {}

    static final List<String> HEADERS = List.of("Visual style", "Character design", "Colour & light", "Places & backgrounds", "Camera & framing",
            "Animation & motion", "Narration & tone", "Story & script", "Music & sound", "Pacing & editing", "Text & captions", "Thumbnails & covers");
    static final Map<String, Map<String, Object>> ALL = new LinkedHashMap<>();
    static final List<String> OWN = new ArrayList<>();   // the owner's own headers, after the built-in ones

    static Path dir() { return Layout.dir("styles"); }
    static Path headersPath() { return dir().getParent().resolve("style-headers.json"); }
    static Path textPath() { return dir().getParent().resolve("creation-styles.md"); }

    static List<String> headers() {
        List<String> out = new ArrayList<>(HEADERS);
        for (String h : OWN) if (!out.contains(h)) out.add(h);
        for (Map<String, Object> x : ALL.values()) if (!out.contains(U.str(x, "header"))) out.add(U.str(x, "header"));
        return out;
    }

    static String headerError(String h) {
        return h.isBlank() || h.strip().length() > 40 || h.chars().anyMatch(Character::isISOControl) ? "A header's name is 1 to 40 characters." : null;
    }

    static void load() {
        ALL.clear();
        OWN.clear();
        for (Object o : U.list(U.map(Store.readJson(headersPath())).get("headers"))) if (headerError(String.valueOf(o)) == null) OWN.add(String.valueOf(o).strip());
        try {
            Files.createDirectories(dir());
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.json")) {
                List<Path> fs = new ArrayList<>(); ds.forEach(fs::add); fs.sort(null);
                for (Path f : fs) { Map<String, Object> x = Store.readJson(f); if (x != null && U.truthy(x, "id")) ALL.put(U.str(x, "id"), U.clean(x)); }
            }
        } catch (IOException e) { System.err.println("Couldn't read the creation styles: " + e.getMessage()); }
        writeText();
    }

    /** All cards: by header (in order), then oldest first. */
    static List<Object> list() {
        List<String> order = headers();
        List<Map<String, Object>> xs = new ArrayList<>(ALL.values());
        xs.sort((a, b) -> {
            int ha = order.indexOf(U.str(a, "header")), hb = order.indexOf(U.str(b, "header"));
            return ha != hb ? Integer.compare(ha, hb) : U.str(a, "created").compareTo(U.str(b, "created"));
        });
        return new ArrayList<>(xs);
    }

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
        try {
            Path tmp = textPath().resolveSibling("creation-styles.md.tmp");
            Files.createDirectories(textPath().getParent());
            Files.writeString(tmp, sb.toString());
            Files.move(tmp, textPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { System.err.println("Couldn't write creation-styles.md: " + e.getMessage()); }
        Instructions.writeText();   // the projects' picks are in their instruction files
    }

    static String error(Map<String, Object> x) {
        String t = U.str(x, "title").strip(), body = U.str(x, "text").strip();
        if (t.isEmpty() || t.length() > 100) return "Give it a title of at most 100 characters.";
        if (body.isEmpty() || body.length() > 6000) return "Write how it's done (at most 6,000 characters).";
        if (headerError(U.str(x, "header")) != null) return "A header's name is 1 to 40 characters.";
        if (U.str(x, "by").length() > 60) return "by is at most 60 characters.";
        return null;
    }

    /** A project's picks: {header: card id}, at most one per header, each a card under that header; null when fine. */
    static String picksError(Object v) {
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
    static Map<String, Object> cleanPicks(Object v) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : U.map(v).entrySet()) if (e.getValue() != null && !"".equals(e.getValue())) out.put(e.getKey(), String.valueOf(e.getValue()));
        return out;
    }

    /** Sample styles (agents/sample-creation-styles.md: "## Header" then "- **Title:** how"), have: true when one with that title is there. */
    static List<Object> samples() {
        List<Object> out = new ArrayList<>();
        String header = "Visual style";
        try {
            for (String line : Files.readAllLines(Config.APP.resolve("agents").resolve("sample-creation-styles.md"))) {
                if (line.startsWith("## ")) { header = line.substring(3).strip(); continue; }
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^- \\*\\*(.+?):\\*\\* (.+)$").matcher(line);
                if (!m.matches()) continue;
                String title = m.group(1).strip(), h = header;
                boolean have = ALL.values().stream().anyMatch(x -> U.str(x, "title").equalsIgnoreCase(title) && U.str(x, "header").equals(h));
                out.add(U.obj("header", header, "title", title, "text", m.group(2).strip(), "have", have));
            }
        } catch (IOException e) { /* no samples */ }
        return out;
    }

    /** Projects that picked this card: their names. */
    static List<Object> usedBy(String id) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (U.map(p.get("styles")).containsValue(id)) out.add(U.str(p, "name"));
        return out;
    }

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("styles")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 1 && q.method().equals("GET")) return Api.Resp.ok(U.obj("styles", list(), "headers", headers(), "file", Store.udRel(textPath())));
        if (p.size() == 2 && p.get(1).equals("samples") && q.method().equals("GET")) return Api.Resp.ok(U.obj("samples", samples()));
        if (p.size() >= 2 && p.get(1).equals("headers") && q.method().equals("POST")) {
            String action = p.size() > 2 ? p.get(2) : "";
            if (action.isEmpty()) {
                String h = U.str(body, "name").strip(), bad = headerError(h);
                if (bad != null) return Api.Resp.err(400, bad);
                if (headers().contains(h)) return Api.Resp.err(400, "There's already a header called “" + h + "”.");
                OWN.add(h); saveHeaders();
                return Api.Resp.ok(U.obj("headers", headers()));
            }
            String from = U.str(body, action.equals("rename") ? "from" : "name").strip();
            if (HEADERS.contains(from)) return Api.Resp.err(400, "The built-in headers can't be renamed or removed.");
            if (!headers().contains(from)) return Api.Resp.err(404, "No such header.");
            if (action.equals("rename")) {
                String to = U.str(body, "to").strip(), bad = headerError(to);
                if (bad != null) return Api.Resp.err(400, bad);
                if (!to.equals(from) && headers().contains(to)) return Api.Resp.err(400, "There's already a header called “" + to + "”.");
                for (Map<String, Object> x : ALL.values()) if (U.str(x, "header").equals(from)) { x.put("header", to); x.put("updated", U.stamp()); Store.writeJson(dir().resolve(U.str(x, "id") + ".json"), x); }
                for (Map<String, Object> pr : Store.PROJECTS.values()) {   // the projects' picks follow
                    Map<String, Object> st = U.map(pr.get("styles"));
                    if (st.containsKey(from)) { Map<String, Object> n = new LinkedHashMap<>(); st.forEach((k, v) -> n.put(k.equals(from) ? to : k, v)); pr.put("styles", n); Store.saveProject(pr); }
                }
                int at = OWN.indexOf(from);
                if (at >= 0) OWN.set(at, to); else OWN.add(to);
            } else if (action.equals("remove")) {
                if (ALL.values().stream().anyMatch(x -> U.str(x, "header").equals(from))) return Api.Resp.err(400, "Move or delete its styles first.");
                OWN.remove(from);
            } else return null;
            saveHeaders(); writeText();
            return Api.Resp.ok(U.obj("headers", headers()));
        }
        String id = p.size() == 2 ? p.get(1) : U.str(body, "id");
        if ((p.size() == 1 || p.size() == 2) && q.method().equals("POST")) {
            Map<String, Object> was = id.isEmpty() ? null : ALL.get(id);
            if (!id.isEmpty() && was == null) return Api.Resp.err(404, "No such style.");
            Map<String, Object> x = new LinkedHashMap<>(was == null ? U.obj("by", "you") : was);
            for (String k : List.of("header", "title", "text", "by")) if (body.containsKey(k)) x.put(k, U.str(body, k).strip());
            String bad = error(x);
            if (bad != null) return Api.Resp.err(400, bad);
            if (was != null && !U.str(was, "header").equals(U.str(x, "header")) && !usedBy(id).isEmpty())
                return Api.Resp.err(400, "Projects picked it under " + U.str(was, "header") + " (" + String.join(", ", usedBy(id).stream().map(String::valueOf).toList()) + "): pick another there first, or duplicate it.");
            if (was == null) { x.put("id", "cs-" + U.hex(3)); x.put("created", U.stamp()); }
            x.put("updated", U.stamp());
            ALL.put(U.str(x, "id"), x);
            Store.writeJson(dir().resolve(U.str(x, "id") + ".json"), x);
            writeText();
            return Api.Resp.ok(x);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            Map<String, Object> gone = ALL.remove(id);
            if (gone == null) return Api.Resp.err(404, "No such style.");
            for (Map<String, Object> pr : Store.PROJECTS.values()) {   // projects that picked it: that header goes back to none
                Map<String, Object> st = U.map(pr.get("styles"));
                if (st.containsValue(id)) { Map<String, Object> n = new LinkedHashMap<>(st); n.values().removeIf(id::equals); if (n.isEmpty()) pr.remove("styles"); else pr.put("styles", n); Store.saveProject(pr); }
            }
            Bin.put("style", U.str(gone, "title"), List.of(dir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted
            Store.touch(dir().resolve(id + ".json"));
            writeText();
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    static void saveHeaders() { Store.writeJson(headersPath(), U.obj("headers", new ArrayList<Object>(OWN))); }
}
