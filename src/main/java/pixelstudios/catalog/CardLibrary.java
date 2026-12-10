package pixelstudios.catalog;

import pixelstudios.store.dao.CatalogDao;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cards in named folders, kept as one JSON file each, with a list of the owner's own folders after the built-in ones, a
 * samples file to start from, and a Markdown copy for agents (2026-12-01). Two libraries use it: User's instructions →
 * Global Instructions ({@link Instructions}: folders are "topics") and → Creation style ({@link Styles}: folders are
 * "headers"). What differs between them is set here, once; the routes, checks, loading and Recently deleted are shared.
 *
 * <p>Routes, under /&lt;api&gt;: GET /samples; POST /&lt;folders&gt; {name} | /&lt;folders&gt;/rename {from, to} |
 * /&lt;folders&gt;/remove {name}; POST (new) or POST /&lt;id&gt; (change) {…fields}; DELETE /&lt;id&gt;. The GET of the
 * whole library stays with its class (each answers with its own extras).
 */
public final class CardLibrary {
    final String api, idPrefix, key, foldersKey, folder, textWhat, binKind, samplesFile;
    final List<String> builtin, fields;
    final int textMax;   // 0: no limit (both libraries since 2026-12-01: the owner wants cards as long as they need)
    /** true: removing a folder moves its cards to "Other"; false: a folder is removed only when it's empty. */
    final boolean moveOnRemove;
    public final Map<String, Map<String, Object>> all = new LinkedHashMap<>();
    final List<String> own = new ArrayList<>();
    /** What a new card starts as. */
    final Map<String, Object> fresh;
    /** After any change: write the Markdown copies again. */
    public Runnable changed = () -> {};
    /** Extra checks and changes for a card (body, card-so-far → problem or null); see the two classes. */
    public java.util.function.BiFunction<Map<String, Object>, Map<String, Object>, String> extra = (b, x) -> null;
    /** A folder renamed (from, to) or a card deleted (id, null): what else follows (a project's picks). */
    public java.util.function.BiConsumer<String, String> folderRenamed = (a, b) -> {}, cardGone = (a, b) -> {};

    public CardLibrary(String api, String idPrefix, String key, String foldersKey, String folder, List<String> builtin, List<String> fields,
                int textMax, String textWhat, boolean moveOnRemove, String binKind, String samplesFile, Map<String, Object> fresh) {
        this.api = api; this.idPrefix = idPrefix; this.key = key; this.foldersKey = foldersKey; this.folder = folder; this.builtin = builtin;
        this.fields = fields; this.textMax = textMax; this.textWhat = textWhat; this.moveOnRemove = moveOnRemove; this.binKind = binKind;
        this.samplesFile = samplesFile; this.fresh = fresh;
    }

    public Path dir() { return CatalogDao.cards(api); }
    Path foldersPath() { return dir().getParent().resolve(api.equals("instructions") ? "instruction-topics.json" : "style-headers.json"); }

    /** Every folder in order: the built-in ones, the owner's own, then any other a card uses. */
    public List<String> folders() {
        List<String> out = new ArrayList<>(builtin);
        for (String t : own) if (!out.contains(t)) out.add(t);
        for (Map<String, Object> x : all.values()) if (!U.str(x, key).isEmpty() && !out.contains(U.str(x, key))) out.add(U.str(x, key));
        return out;
    }

    public String folderError(String t) {
        return t.isBlank() || t.strip().length() > 40 || t.chars().anyMatch(Character::isISOControl) ? "A " + folder + "'s name is 1 to 40 characters." : null;
    }

    public void load() {
        all.clear();
        own.clear();
        for (Object o : U.list(U.map(StoreFiles.readJson(foldersPath())).get(foldersKey))) if (folderError(String.valueOf(o)) == null) own.add(String.valueOf(o).strip());
        try { Files.createDirectories(dir()); } catch (IOException e) { System.err.println("Couldn't read " + api + ": " + e.getMessage()); }
        StoreLoader.loadDir(dir(), "id", all, api);
        changed.run();
    }

    /** All cards: by folder (in order; any other last), then oldest first. */
    public List<Object> list() {
        List<String> order = folders();
        List<Map<String, Object>> xs = new ArrayList<>(all.values());
        xs.sort((a, b) -> {
            int ga = order.indexOf(U.str(a, key)), gb = order.indexOf(U.str(b, key));
            return ga != gb ? Integer.compare(ga < 0 ? 99 : ga, gb < 0 ? 99 : gb) : U.str(a, "created").compareTo(U.str(b, "created"));
        });
        return new ArrayList<>(xs);
    }

    /** A card's own fields: problem, or null. */
    public String error(Map<String, Object> x) {
        String t = U.str(x, "title").strip(), body = U.str(x, "text").strip();
        // (code review 2026-12-02 #23) these become one line (or a heading) of the agents' instructions: a line break in one
        // could add a heading and rules of its own
        for (String k : List.of("title", "when", "by", key)) if (U.str(x, k).matches("(?s).*[\\r\\n\\u2028\\u2029].*")) return "The " + (k.equals(key) ? folder : k) + " is one line (no line breaks).";
        if (t.isEmpty() || t.length() > 100) return "Give it a title of at most 100 characters.";
        if (body.isEmpty()) return "Write " + textWhat + ".";
        if (textMax > 0 && body.length() > textMax) return "Write " + textWhat + " (at most " + String.format("%,d", textMax) + " characters).";
        if (!U.str(x, key).isEmpty() && folderError(U.str(x, key)) != null) return folderError(U.str(x, key));
        if (U.str(x, "by").length() > 60) return "by is at most 60 characters.";
        return null;
    }

    void saveFolders() { StoreFiles.writeJson(foldersPath(), U.obj(foldersKey, new ArrayList<Object>(own))); }
    void save(Map<String, Object> x) { StoreFiles.writeJson(dir().resolve(U.str(x, "id") + ".json"), x); }

    /** The samples file ("## Folder" then "- **Title:** text"), each with have: true when you have one with that title (there). */
    List<Object> samples() {
        List<Object> out = new ArrayList<>();
        String g = builtin.get(0);
        java.util.regex.Pattern line = java.util.regex.Pattern.compile("^- \\*\\*(.+?):\\*\\* (.+)$");
        try {
            Path docs = AddOns.agentDocs();   // the samples come with the agent files
            if (docs == null) return out;
            for (String l : Files.readAllLines(docs.resolve(samplesFile))) {
                if (l.startsWith("## ")) { g = l.substring(3).strip(); continue; }
                java.util.regex.Matcher m = line.matcher(l);
                if (!m.matches()) continue;
                String title = m.group(1).strip(), gg = g;
                boolean have = all.values().stream().anyMatch(x -> U.str(x, "title").equalsIgnoreCase(title) && (key.equals("group") || U.str(x, key).equals(gg)));
                out.add(U.obj(key, g, "title", title, "text", m.group(2).strip(), "have", have));
            }
        } catch (IOException e) { /* no samples */ }
        return out;
    }

    /** The shared routes (see the class); null when it isn't one of them. */
    public Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals(api)) return null;
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("samples") && q.method().equals("GET")) return Resp.ok(U.obj("samples", samples()));
        if (p.size() >= 2 && p.get(1).equals(foldersKey) && q.method().equals("POST")) return folderRoute(p.size() > 2 ? p.get(2) : "", body);
        String id = p.size() == 2 ? p.get(1) : U.str(body, "id");
        if ((p.size() == 1 || p.size() == 2) && q.method().equals("POST")) {
            Map<String, Object> was = id.isEmpty() ? null : all.get(id);
            if (!id.isEmpty() && was == null) return Resp.err(404, "No such " + noun() + ".");
            Map<String, Object> x = new LinkedHashMap<>(was == null ? fresh : was);
            for (String k : fields) if (body.containsKey(k)) x.put(k, U.str(body, k).strip());
            String bad = error(x);
            if (bad == null) bad = extra.apply(body, x);
            if (bad == null && was != null && !U.str(was, key).equals(U.str(x, key))) bad = moveError(was);
            if (bad != null) return Resp.err(400, bad);
            if (was == null) { x.put("id", U.newId(idPrefix)); x.put("created", U.stamp()); }
            x.put("updated", U.stamp());
            all.put(U.str(x, "id"), x);
            save(x);
            changed.run();
            return Resp.ok(x);
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            Map<String, Object> gone = all.remove(id);
            if (gone == null) return Resp.err(404, "No such " + noun() + ".");
            cardGone.accept(id, null);
            Bin.put(binKind, U.str(gone, "title"), List.of(dir().resolve(id + ".json")), U.obj("id", id));   // into Recently deleted
            changed.run();
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
    private String noun() { return api.equals("instructions") ? "instruction" : "style"; }
    /** Whether a card may move to another folder (a style a project picked under its header may not); null when it may. */
    public java.util.function.Function<Map<String, Object>, String> moveCheck = (x) -> null;
    private String moveError(Map<String, Object> was) { return moveCheck.apply(was); }

    /** Folders: add one (""), rename it (cards follow), or remove it (cards move to Other, or refused while it has cards). */
    private Resp folderRoute(String action, Map<String, Object> body) {
        if (action.isEmpty()) {
            String t = U.str(body, "name").strip(), bad = folderError(t);
            if (bad != null) return Resp.err(400, bad);
            if (folders().contains(t)) return Resp.err(400, "There's already a " + folder + " called “" + t + "”.");
            own.add(t); saveFolders();
            return Resp.ok(U.obj(foldersKey, folders()));
        }
        if (!action.equals("rename") && !action.equals("remove")) return null;
        String from = U.str(body, action.equals("rename") ? "from" : "name").strip();
        if (builtin.contains(from)) return Resp.err(400, "The built-in " + folder + "s can't be renamed or removed.");
        if (!folders().contains(from)) return Resp.err(404, "No such " + folder + ".");
        String to = action.equals("rename") ? U.str(body, "to").strip() : "Other";
        if (action.equals("rename")) {
            String bad = folderError(to);
            if (bad != null) return Resp.err(400, bad);
            if (!to.equals(from) && folders().contains(to)) return Resp.err(400, "There's already a " + folder + " called “" + to + "”.");
        } else if (!moveOnRemove && all.values().stream().anyMatch(x -> U.str(x, key).equals(from))) return Resp.err(400, "Move or delete its " + noun() + "s first.");
        for (Map<String, Object> x : all.values())
            if (U.str(x, key).equals(from)) { x.put(key, to); x.put("updated", U.stamp()); save(x); }
        if (action.equals("rename")) folderRenamed.accept(from, to);
        int at = own.indexOf(from);
        if (action.equals("rename")) { if (at >= 0) own.set(at, to); else own.add(to); } else own.remove(from);
        saveFolders(); changed.run();
        return Resp.ok(U.obj(foldersKey, folders()));
    }

    /** A Markdown file written whole (the copy agents read). */
    public static void writeMarkdown(Path p, String text) {
        try { StoreFiles.writeFileNow(p, text); } catch (IOException e) { System.err.println("Couldn't write " + p.getFileName() + ": " + e.getMessage()); }
    }
}
