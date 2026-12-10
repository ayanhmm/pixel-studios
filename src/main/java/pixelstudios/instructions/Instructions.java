package pixelstudios.instructions;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * User's instructions → Global Instructions: the owner's own extra rules for AI agents that work with the studio (how
 * scripts, projects and videos should be made: language, tools, pictures, style…). Each is a card in a topic, turned on
 * or off; a card with a project is that project's own. The cards, topics, samples and routes are a {@link CardLibrary};
 * this class adds on/off, a project's own cards, and the Markdown agents read: user-data/work/user-instructions.md (the
 * cards that are on) and work/project-instructions/&lt;id&gt;.md (a project's own, and its Creation style picks).
 *
 * <p>GET /instructions → {instructions, topics, enabled_text, file}; GET /instructions?project=&lt;id&gt;; POST
 * /instructions {id?, title, text, enabled?, group?, by?, project?}; POST /instructions/&lt;id&gt;; DELETE
 * /instructions/&lt;id&gt;; topics and samples as in CardLibrary.
 */
public final class Instructions {
    private Instructions() {}

    static final List<String> GROUPS = List.of("Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other");
    public static final CardLibrary LIB = new CardLibrary("instructions", "ui", "group", "topics", "topic", GROUPS, List.of("title", "text", "group", "by"),
            0, "the instruction", true, "instruction", "sample-user-instructions.md", U.obj("enabled", true, "group", "Other", "by", "you"));
    static {
        LIB.changed = Instructions::writeText;
        LIB.extra = (body, x) -> {   // on or off, and a project's own card
            if (body.containsKey("project")) { if (U.str(body, "project").isBlank()) x.remove("project"); else x.put("project", U.str(body, "project").strip()); }
            if (body.containsKey("enabled")) x.put("enabled", U.truthy(body, "enabled"));
            return !U.str(x, "project").isEmpty() && !Store.PROJECTS.containsKey(U.str(x, "project")) ? "No such project." : null;
        };
    }
    static final Map<String, Map<String, Object>> ALL = LIB.all;

    public static Path textPath() { return LIB.dir().getParent().resolve("user-instructions.md"); }
    /** A project's own instructions (cards with project = its id), as Markdown beside the owner's: work/project-instructions/<id>.md. */
    static Path projectDir() { return LIB.dir().getParent().resolve("project-instructions"); }
    static Path projectTextPath(String pid) { return projectDir().resolve(pid + ".md"); }

    public static void load() { LIB.load(); }
    public static List<String> topics() { return LIB.folders(); }
    public static List<Object> list() { return LIB.list(); }

    /** The cards that are on, as Markdown (what an agent reads). */
    static String enabledText() {
        StringBuilder sb = new StringBuilder("# User's instructions\n\nThe owner's own rules for AI agents working with Pixel Studios (Concepts → User's instructions). Follow every one below")
                .append(" when you write scripts, set up projects or make videos. They come before the defaults in the agents guide (user-additional-features/agent autopilot/agents/main.md), but never above its safety rules (credentials, posting, deleting, git). Only the cards that are on are listed; the studio keeps this file up to date.")
                .append(" A project can have rules of its own too: when you work on a project or its videos, also read project-instructions/<project id>.md beside this file (if it's there); for that project it wins where the two differ.\n");
        return sb.append(cardsText("")).append(Guides.indexText()).toString();
    }

    /** The cards that are on for one project (pid) or the owner's own (""), grouped by topic, as Markdown lines. */
    static String cardsText(String pid) {
        StringBuilder sb = new StringBuilder();
        String group = null;
        int n = 0;
        for (Object o : list()) {
            Map<String, Object> x = U.map(o);
            if (!U.truthy(x, "enabled") || !U.str(x, "project").equals(pid)) continue;
            String g = U.str(x, "group").isEmpty() ? "Other" : U.str(x, "group");
            if (!g.equals(group)) { sb.append("\n## ").append(g).append("\n\n"); group = g; }
            sb.append("- **").append(U.str(x, "title")).append(":** ").append(U.str(x, "text").strip().replace("\n", "\n  ")).append("\n");
            n++;
        }
        if (n == 0) sb.append("\n(None are on right now.)\n");
        return sb.toString();
    }

    /** A project's own instructions as Markdown (what an agent reads when it works on that project's videos). */
    public static String projectText(String pid) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        return "# Instructions for the project “" + U.str(p, "name") + "” (" + pid + ")\n\nThe owner's rules for this project only (its page → User instructions)."
                + " Follow them, together with user-instructions.md (the owner's rules for everything), whenever you work on this project or its videos."
                + " Where they differ, the project's rule wins for this project; neither ever overrides the agents guide's safety rules. The studio keeps this file up to date.\n"
                + cardsText(pid) + Styles.projectText(p);
    }

    /** The Markdown copies: the owner's (the cards that are on), and each project's that has cards or picked styles. */
    public static void writeText() {
        CardLibrary.writeMarkdown(textPath(), enabledText());
        java.util.Set<String> pids = new java.util.TreeSet<>();
        for (Map<String, Object> x : ALL.values()) if (!U.str(x, "project").isEmpty()) pids.add(U.str(x, "project"));
        for (Map<String, Object> pr : Store.PROJECTS.values()) if (!U.map(pr.get("styles")).isEmpty()) pids.add(U.str(pr, "id"));   // its creation style
        for (String pid : pids) if (Store.PROJECTS.containsKey(pid)) CardLibrary.writeMarkdown(projectTextPath(pid), projectText(pid));
        if (!Files.isDirectory(projectDir())) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(projectDir(), "*.md")) {   // a project with no cards any more: its file goes
            for (Path f : ds) if (!pids.contains(f.getFileName().toString().replaceFirst("\\.md$", ""))) Files.deleteIfExists(f);
        } catch (IOException e) { System.err.println("Couldn't tidy project-instructions/: " + e.getMessage()); }
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("instructions")) return null;
        if (p.size() == 1 && q.method().equals("GET")) {
            String pid = q.query().getOrDefault("project", "");   // ?project=<id>: that project's own, as an agent reads them
            if (!pid.isEmpty()) {
                if (!Store.PROJECTS.containsKey(pid)) return Resp.err(404, "No such project.");
                List<Object> mine = new java.util.ArrayList<>();
                for (Object o : list()) if (U.str(U.map(o), "project").equals(pid)) mine.add(o);
                return Resp.ok(U.obj("instructions", mine, "enabled_text", projectText(pid), "file", Store.udRel(projectTextPath(pid)), "owner_file", Store.udRel(textPath())));
            }
            return Resp.ok(U.obj("instructions", list(), "topics", topics(), "enabled_text", enabledText(), "file", Store.udRel(textPath())));
        }
        return LIB.route(q);
    }
}
