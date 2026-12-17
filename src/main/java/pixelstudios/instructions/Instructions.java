package pixelstudios.instructions;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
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
            0, "the instruction", true, "instruction", "sample-user-instructions.md", Util.obj(Keys.ENABLED, true, Keys.GROUP, "Other", Keys.BY, "you"));
    static {
        LIB.changed = Instructions::writeText;
        LIB.extra = (body, x) -> {   // on or off, and a project's own card
            if (body.containsKey(Keys.PROJECT)) { if (Util.str(body, Keys.PROJECT).isBlank()) x.remove(Keys.PROJECT); else x.put(Keys.PROJECT, Util.str(body, Keys.PROJECT).strip()); }
            if (body.containsKey(Keys.ENABLED)) x.put(Keys.ENABLED, Util.truthy(body, Keys.ENABLED));
            return !Util.str(x, Keys.PROJECT).isEmpty() && !Store.PROJECTS.containsKey(Util.str(x, Keys.PROJECT)) ? "No such project." : null;
        };
    }
    static final Map<String, Map<String, Object>> ALL = LIB.all;

    public static Path textPath() { return LIB.dir().getParent().resolve("user-instructions.md"); }
    /** A project's own instructions (cards with project = its id), as Markdown beside the owner's: work/project-instructions/<id>.md. */
    static Path projectDir() { return LIB.dir().getParent().resolve("project-instructions"); }
    public static Path projectTextPath(String pid) { return projectDir().resolve(pid + ".md"); }

    public static void load() { LIB.load(); }
    public static List<String> topics() { return LIB.folders(); }
    public static List<Object> list() { return LIB.list(); }

    /** The cards that are on, as Markdown (what an agent reads). */
    public static String enabledText() {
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
            Map<String, Object> x = Util.map(o);
            if (!Util.truthy(x, Keys.ENABLED) || !Util.str(x, Keys.PROJECT).equals(pid)) continue;
            String g = Util.str(x, Keys.GROUP).isEmpty() ? "Other" : Util.str(x, Keys.GROUP);
            if (!g.equals(group)) { sb.append("\n## ").append(g).append("\n\n"); group = g; }
            sb.append("- **").append(Util.str(x, Keys.TITLE)).append(":** ").append(Util.str(x, Keys.TEXT).strip().replace("\n", "\n  ")).append("\n");
            n++;
        }
        if (n == 0) sb.append("\n(None are on right now.)\n");
        return sb.toString();
    }

    /** A project's own instructions as Markdown (what an agent reads when it works on that project's videos). */
    public static String projectText(String pid) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        return "# Instructions for the project “" + Util.str(p, Keys.NAME) + "” (" + pid + ")\n\nThe owner's rules for this project only (its page → User instructions)."
                + " Follow them, together with user-instructions.md (the owner's rules for everything), whenever you work on this project or its videos."
                + " Where they differ, the project's rule wins for this project; neither ever overrides the agents guide's safety rules. The studio keeps this file up to date.\n"
                + cardsText(pid) + Styles.projectText(p);
    }

    /** The Markdown copies: the owner's (the cards that are on), and each project's that has cards or picked styles. */
    public static void writeText() {
        CardLibrary.writeMarkdown(textPath(), enabledText());
        java.util.Set<String> pids = new java.util.TreeSet<>();
        for (Map<String, Object> x : ALL.values()) if (!Util.str(x, Keys.PROJECT).isEmpty()) pids.add(Util.str(x, Keys.PROJECT));
        for (Map<String, Object> pr : Store.PROJECTS.values()) if (!Util.map(pr.get(Keys.STYLES)).isEmpty()) pids.add(Util.str(pr, Keys.ID));   // its creation style
        for (String pid : pids) if (Store.PROJECTS.containsKey(pid)) CardLibrary.writeMarkdown(projectTextPath(pid), projectText(pid));
        if (!Files.isDirectory(projectDir())) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(projectDir(), "*.md")) {   // a project with no cards any more: its file goes
            for (Path f : ds) if (!pids.contains(f.getFileName().toString().replaceFirst("\\.md$", ""))) Files.deleteIfExists(f);
        } catch (IOException e) { Log.warn("Couldn't tidy project-instructions/: " + e.getMessage()); }
    }

}
