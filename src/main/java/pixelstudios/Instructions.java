package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * User's instructions (Concepts → User's instructions): the owner's own extra rules for AI agents that work with the
 * studio (how scripts, projects and videos should be made: language, tools, pictures, style…). Each is a card that can
 * be turned on or off. One file per card in user-data/work/instructions/, and user-data/work/user-instructions.md
 * always holds the ones that are on, in one place, for an agent to read before it starts.
 *
 * <p>GET /instructions → {instructions, enabled_text}; POST /instructions {id?, title, text, enabled?, group?, by?};
 * POST /instructions/&lt;id&gt; {…any of those}; DELETE /instructions/&lt;id&gt;.
 */
final class Instructions {
    private Instructions() {}

    static final List<String> GROUPS = List.of("Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other");
    static final Map<String, Map<String, Object>> ALL = new LinkedHashMap<>();
    /** The owner's own topics (folders for cards), in order, after the built-in ones; kept even while empty. */
    static final List<String> TOPICS = new ArrayList<>();

    static Path topicsPath() { return Layout.dir("instructions").getParent().resolve("instruction-topics.json"); }

    /** Every topic in order: the built-in ones, the owner's own, then any other a card uses. */
    static List<String> topics() {
        List<String> out = new ArrayList<>(GROUPS);
        for (String t : TOPICS) if (!out.contains(t)) out.add(t);
        for (Map<String, Object> x : ALL.values()) if (!U.str(x, "group").isEmpty() && !out.contains(U.str(x, "group"))) out.add(U.str(x, "group"));
        return out;
    }

    static String topicError(String t) {
        return t.isBlank() || t.strip().length() > 40 || t.chars().anyMatch(Character::isISOControl) ? "A topic's name is 1 to 40 characters." : null;
    }

    static void saveTopics() { Store.writeJson(topicsPath(), U.obj("topics", new ArrayList<Object>(TOPICS))); }

    static Path dir() { return Layout.dir("instructions"); }
    static Path textPath() { return Layout.dir("instructions").getParent().resolve("user-instructions.md"); }
    /** A project's own instructions (cards with project = its id), as Markdown beside the owner's: work/project-instructions/<id>.md. */
    static Path projectDir() { return Layout.dir("instructions").getParent().resolve("project-instructions"); }
    static Path projectTextPath(String pid) { return projectDir().resolve(pid + ".md"); }

    static void load() {
        ALL.clear();
        TOPICS.clear();
        for (Object o : U.list(U.map(Store.readJson(topicsPath())).get("topics"))) if (topicError(String.valueOf(o)) == null) TOPICS.add(String.valueOf(o).strip());
        try {
            Files.createDirectories(dir());
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.json")) {
                List<Path> fs = new ArrayList<>(); ds.forEach(fs::add); fs.sort(null);
                for (Path f : fs) { Map<String, Object> x = Store.readJson(f); if (x != null && U.truthy(x, "id")) ALL.put(U.str(x, "id"), U.clean(x)); }
            }
        } catch (IOException e) { System.err.println("Couldn't read the user's instructions: " + e.getMessage()); }
        writeText();
    }

    /** All cards: by group (in GROUPS order), then oldest first. */
    static List<Object> list() {
        List<Map<String, Object>> xs = new ArrayList<>(ALL.values());
        xs.sort((a, b) -> {
            List<String> order = topics();
            int ga = order.indexOf(U.str(a, "group")), gb = order.indexOf(U.str(b, "group"));
            return ga != gb ? Integer.compare(ga < 0 ? 99 : ga, gb < 0 ? 99 : gb) : U.str(a, "created").compareTo(U.str(b, "created"));
        });
        return new ArrayList<>(xs);
    }

    /** The cards that are on, as Markdown (what an agent reads). */
    static String enabledText() {
        StringBuilder sb = new StringBuilder("# User's instructions\n\nThe owner's own rules for AI agents working with Pixel Studios (Concepts → User's instructions). Follow every one below")
                .append(" when you write scripts, set up projects or make videos. They come before the defaults in the agents guide (agents/main.md), but never above its safety rules (credentials, posting, deleting, git). Only the cards that are on are listed; the studio keeps this file up to date.")
                .append(" A project can have rules of its own too: when you work on a project or its videos, also read project-instructions/<project id>.md beside this file (if it's there); for that project it wins where the two differ.\n");
        return sb.append(cardsText("")).toString();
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
    static String projectText(String pid) {
        Map<String, Object> p = Store.PROJECTS.get(pid);
        return "# Instructions for the project “" + U.str(p, "name") + "” (" + pid + ")\n\nThe owner's rules for this project only (its page → User instructions)."
                + " Follow them, together with user-instructions.md (the owner's rules for everything), whenever you work on this project or its videos."
                + " Where they differ, the project's rule wins for this project; neither ever overrides the agents guide's safety rules. The studio keeps this file up to date.\n"
                + cardsText(pid) + Styles.projectText(p);
    }

    static void writeText() {
        try {
            write(textPath(), enabledText());
            java.util.Set<String> pids = new java.util.TreeSet<>();
            for (Map<String, Object> x : ALL.values()) if (!U.str(x, "project").isEmpty()) pids.add(U.str(x, "project"));
            for (Map<String, Object> pr : Store.PROJECTS.values()) if (!U.map(pr.get("styles")).isEmpty()) pids.add(U.str(pr, "id"));   // its creation style
            for (String pid : pids) if (Store.PROJECTS.containsKey(pid)) write(projectTextPath(pid), projectText(pid));
            if (Files.isDirectory(projectDir()))   // a project with no cards any more: its file goes
                try (DirectoryStream<Path> ds = Files.newDirectoryStream(projectDir(), "*.md")) {
                    for (Path f : ds) if (!pids.contains(f.getFileName().toString().replaceFirst("\\.md$", ""))) Files.deleteIfExists(f);
                }
        } catch (IOException e) { System.err.println("Couldn't write user-instructions.md: " + e.getMessage()); }
    }
    private static void write(Path p, String text) throws IOException {
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        Files.createDirectories(p.getParent());
        Files.writeString(tmp, text);
        Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    static String error(Map<String, Object> x) {
        String t = U.str(x, "title").strip(), body = U.str(x, "text").strip();
        if (t.isEmpty() || t.length() > 100) return "Give it a title of at most 100 characters.";
        if (body.isEmpty() || body.length() > 4000) return "Write the instruction (at most 4,000 characters).";
        if (!U.str(x, "group").isEmpty() && topicError(U.str(x, "group")) != null) return "A topic's name is 1 to 40 characters.";
        if (U.str(x, "by").length() > 60) return "by is at most 60 characters.";
        if (!U.str(x, "project").isEmpty() && !Store.PROJECTS.containsKey(U.str(x, "project"))) return "No such project.";
        return null;
    }

    /** Sample instructions for a new owner (agents/sample-user-instructions.md: "## Topic" then "- **Title:** text"),
     *  each with have: true when a card with that title is already there. */
    static List<Object> samples() {
        List<Object> out = new ArrayList<>();
        String group = "Other";
        try {
            for (String line : Files.readAllLines(Config.APP.resolve("agents").resolve("sample-user-instructions.md"))) {
                if (line.startsWith("## ")) { group = line.substring(3).strip(); continue; }
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^- \\*\\*(.+?):\\*\\* (.+)$").matcher(line);
                if (!m.matches()) continue;
                String title = m.group(1).strip();
                boolean have = ALL.values().stream().anyMatch(x -> U.str(x, "title").equalsIgnoreCase(title));
                out.add(U.obj("group", group, "title", title, "text", m.group(2).strip(), "have", have));
            }
        } catch (IOException e) { /* no samples file: none */ }
        return out;
    }

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("instructions")) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("samples") && q.method().equals("GET")) return Api.Resp.ok(U.obj("samples", samples()));
        if (p.size() == 1 && q.method().equals("GET")) {
            String pid = q.query().getOrDefault("project", "");   // ?project=<id>: that project's own, as an agent reads them
            if (!pid.isEmpty()) {
                if (!Store.PROJECTS.containsKey(pid)) return Api.Resp.err(404, "No such project.");
                List<Object> mine = new ArrayList<>();
                for (Object o : list()) if (U.str(U.map(o), "project").equals(pid)) mine.add(o);
                return Api.Resp.ok(U.obj("instructions", mine, "enabled_text", projectText(pid), "file", Store.udRel(projectTextPath(pid)), "owner_file", Store.udRel(textPath())));
            }
            return Api.Resp.ok(U.obj("instructions", list(), "topics", topics(), "enabled_text", enabledText(), "file", Store.udRel(textPath())));
        }
        // topics: POST /instructions/topics {name} adds one; …/topics/rename {from, to} renames it (its cards follow);
        // …/topics/remove {name} takes it away (its cards move to "Other"). The built-in topics stay.
        if (p.size() >= 2 && p.get(1).equals("topics") && q.method().equals("POST")) {
            String action = p.size() > 2 ? p.get(2) : "";
            if (action.isEmpty()) {
                String t = U.str(body, "name").strip(), bad = topicError(t);
                if (bad != null) return Api.Resp.err(400, bad);
                if (topics().contains(t)) return Api.Resp.err(400, "There's already a topic called “" + t + "”.");
                TOPICS.add(t); saveTopics();
                return Api.Resp.ok(U.obj("topics", topics()));
            }
            String from = U.str(body, action.equals("rename") ? "from" : "name").strip();
            if (GROUPS.contains(from)) return Api.Resp.err(400, "The built-in topics can't be renamed or removed.");
            if (!topics().contains(from)) return Api.Resp.err(404, "No such topic.");
            String to = action.equals("rename") ? U.str(body, "to").strip() : "Other";
            if (action.equals("rename")) {
                String bad = topicError(to);
                if (bad != null) return Api.Resp.err(400, bad);
                if (!to.equals(from) && topics().contains(to)) return Api.Resp.err(400, "There's already a topic called “" + to + "”.");
            } else if (!action.equals("remove")) return null;
            for (Map<String, Object> x : ALL.values())
                if (U.str(x, "group").equals(from)) { x.put("group", to); x.put("updated", U.stamp()); Store.writeJson(dir().resolve(U.str(x, "id") + ".json"), x); }
            int at = TOPICS.indexOf(from);
            if (action.equals("rename")) { if (at >= 0) TOPICS.set(at, to); else TOPICS.add(to); } else TOPICS.remove(from);
            saveTopics(); writeText();
            return Api.Resp.ok(U.obj("topics", topics()));
        }
        String id = p.size() == 2 ? p.get(1) : U.str(body, "id");
        if ((p.size() == 1 || p.size() == 2) && q.method().equals("POST")) {
            Map<String, Object> was = id.isEmpty() ? null : ALL.get(id);
            if (!id.isEmpty() && was == null) return Api.Resp.err(404, "No such instruction.");
            Map<String, Object> x = new LinkedHashMap<>(was == null ? U.obj("enabled", true, "group", "Other", "by", "you") : was);
            for (String k : List.of("title", "text", "group", "by")) if (body.containsKey(k)) x.put(k, U.str(body, k).strip());
            if (body.containsKey("project")) { if (U.str(body, "project").isBlank()) x.remove("project"); else x.put("project", U.str(body, "project").strip()); }   // a project's own card
            if (body.containsKey("enabled")) x.put("enabled", U.truthy(body, "enabled"));
            String bad = error(x);
            if (bad != null) return Api.Resp.err(400, bad);
            if (was == null) { x.put("id", "ui-" + U.hex(3)); x.put("created", U.stamp()); }
            x.put("updated", U.stamp());
            ALL.put(U.str(x, "id"), x);
            Store.writeJson(dir().resolve(U.str(x, "id") + ".json"), x);
            writeText();
            return Api.Resp.ok(x);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            Map<String, Object> gone = ALL.remove(id);
            if (gone == null) return Api.Resp.err(404, "No such instruction.");
            Bin.put("instruction", U.str(gone, "title"), List.of(dir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted
            Store.touch(dir().resolve(id + ".json"));
            writeText();
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
