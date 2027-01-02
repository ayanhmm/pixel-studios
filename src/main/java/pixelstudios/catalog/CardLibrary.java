package pixelstudios.catalog;

import pixelstudios.util.Log;
import java.util.Collections;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.addons.AddOns;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.Util;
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
 * "headers"). What differs between them is set here, once; the routes, checks, loading and Recently deleted are shared
 * (the routes in web.CardLibraryRoutes, what they do in catalog.service.CardLibraryServiceImpl).
 *
 * <p>Routes, under /&lt;api&gt;: GET /samples; POST /&lt;folders&gt; {name} | /&lt;folders&gt;/rename {from, to} |
 * /&lt;folders&gt;/remove {name}; POST (new) or POST /&lt;id&gt; (change) {…fields}; DELETE /&lt;id&gt;. The GET of the
 * whole library stays with its class (each answers with its own extras).
 */
public final class CardLibrary {
    public final String api, idPrefix, key, foldersKey, folder, binKind;
    final String textWhat, samplesFile;
    public final List<String> fields;
    final int textMax;   // 0: no limit (both libraries since 2026-12-01: the owner wants cards as long as they need)
    /** true: removing a folder moves its cards to "Other"; false: a folder is removed only when it's empty. */
    public final boolean moveOnRemove;
    private final Map<String, Map<String, Object>> cards = new LinkedHashMap<>();
    private final List<String> own = new ArrayList<>();
    /** The cards by id. Read-only: changed with putCard and removeCard. */
    public final Map<String, Map<String, Object>> all = Collections.unmodifiableMap(cards);
    /** What a new card starts as. */
    public final Map<String, Object> fresh;
    /** After any change: write the Markdown copies again. */
    public Runnable changed = () -> {};
    /** Extra checks and changes for a card (body, card-so-far → problem or null); see the two classes. */
    public java.util.function.BiFunction<Map<String, Object>, Map<String, Object>, String> extra = (b, x) -> null;
    /** A folder renamed (from, to) or a card deleted (id, null): what else follows (a project's picks). */
    public java.util.function.BiConsumer<String, String> folderRenamed = (a, b) -> {}, cardGone = (a, b) -> {};

    public CardLibrary(String api, String idPrefix, String key, String foldersKey, String folder, List<String> fields,
                int textMax, String textWhat, boolean moveOnRemove, String binKind, String samplesFile, Map<String, Object> fresh) {
        this.api = api; this.idPrefix = idPrefix; this.key = key; this.foldersKey = foldersKey; this.folder = folder;
        this.fields = fields; this.textMax = textMax; this.textWhat = textWhat; this.moveOnRemove = moveOnRemove; this.binKind = binKind;
        this.samplesFile = samplesFile; this.fresh = fresh;
    }

    public Path dir() { return CatalogDao.cards(api); }
    Path foldersPath() { return dir().getParent().resolve(api.equals("instructions") ? "instruction-topics.json" : "style-headers.json"); }

    /** The built-in folders, in order: configs/lists/card-folders.json (2027-01-02), under this library's api name. */
    public List<String> builtin() { return CardFolders.names(api); }

    /** Every folder in order: the built-in ones, the owner's own, then any other a card uses. */
    public List<String> folders() {
        List<String> out = new ArrayList<>(builtin());
        for (String t : own) if (!out.contains(t)) out.add(t);
        for (Map<String, Object> x : all.values()) if (!Util.str(x, key).isEmpty() && !out.contains(Util.str(x, key))) out.add(Util.str(x, key));
        return out;
    }

    public String folderError(String t) {
        return t.isBlank() || t.strip().length() > 40 || t.chars().anyMatch(Character::isISOControl) ? "A " + folder + "'s name is 1 to 40 characters." : null;
    }

    public void putCard(String id, Map<String, Object> card) { cards.put(id, card); }

    /** What was there, or null. */
    public Map<String, Object> removeCard(String id) { return cards.remove(id); }

    /** A new folder of the owner's own, after the others. */
    public void addFolder(String name) { own.add(name); }

    /** In the owner's list, in its old place; added at the end if it wasn't one of theirs. */
    public void renameFolder(String from, String to) {
        int at = own.indexOf(from);
        if (at >= 0) own.set(at, to); else own.add(to);
    }

    public void removeFolder(String name) { own.remove(name); }

    public void load() {
        cards.clear();
        own.clear();
        for (Object o : Util.list(Util.map(StoreFiles.readJson(foldersPath())).get(foldersKey))) if (folderError(String.valueOf(o)) == null) own.add(String.valueOf(o).strip());
        try { Files.createDirectories(dir()); } catch (IOException e) { Log.warn("Couldn't read " + api + ": " + e.getMessage()); }
        StoreLoader.loadDir(dir(), "id", cards, api);
        changed.run();
    }

    /** All cards: by folder (in order; any other last), then oldest first. */
    public List<Object> list() {
        List<String> order = folders();
        List<Map<String, Object>> xs = new ArrayList<>(all.values());
        xs.sort((a, b) -> {
            int ga = order.indexOf(Util.str(a, key)), gb = order.indexOf(Util.str(b, key));
            return ga != gb ? Integer.compare(ga < 0 ? 99 : ga, gb < 0 ? 99 : gb) : Util.str(a, Keys.CREATED).compareTo(Util.str(b, Keys.CREATED));
        });
        return new ArrayList<>(xs);
    }

    /** A card's own fields: problem, or null. */
    public String error(Map<String, Object> x) {
        String t = Util.str(x, Keys.TITLE).strip(), body = Util.str(x, Keys.TEXT).strip();
        // (code review 2026-12-02 #23) these become one line (or a heading) of the agents' instructions: a line break in one
        // could add a heading and rules of its own
        for (String k : List.of("title", "when", "by", key)) if (Util.str(x, k).matches("(?s).*[\\r\\n\\u2028\\u2029].*")) return "The " + (k.equals(key) ? folder : k) + " is one line (no line breaks).";
        if (t.isEmpty() || t.length() > 100) return "Give it a title of at most 100 characters.";
        if (body.isEmpty()) return "Write " + textWhat + ".";
        if (textMax > 0 && body.length() > textMax) return "Write " + textWhat + " (at most " + String.format("%,d", textMax) + " characters).";
        if (!Util.str(x, key).isEmpty() && folderError(Util.str(x, key)) != null) return folderError(Util.str(x, key));
        if (Util.str(x, Keys.BY).length() > 60) return "by is at most 60 characters.";
        return null;
    }

    public void saveFolders() { StoreFiles.writeJson(foldersPath(), Util.obj(foldersKey, new ArrayList<Object>(own))); }
    public void save(Map<String, Object> x) { StoreFiles.writeJson(dir().resolve(Util.str(x, Keys.ID) + ".json"), x); }

    /** The samples file ("## Folder" then "- **Title:** text"), each with have: true when you have one with that title (there). */
    public List<Object> samples() {
        List<Object> out = new ArrayList<>();
        List<String> first = builtin();
        String g = first.isEmpty() ? "" : first.get(0);
        java.util.regex.Pattern line = java.util.regex.Pattern.compile("^- \\*\\*(.+?):\\*\\* (.+)$");
        try {
            Path docs = AddOns.agentDocs();   // the samples come with the agent files
            if (docs == null) return out;
            for (String l : Files.readAllLines(docs.resolve(samplesFile))) {
                if (l.startsWith("## ")) { g = l.substring(3).strip(); continue; }
                java.util.regex.Matcher m = line.matcher(l);
                if (!m.matches()) continue;
                String title = m.group(1).strip(), gg = g;
                boolean have = all.values().stream().anyMatch(x -> Util.str(x, Keys.TITLE).equalsIgnoreCase(title) && (key.equals("group") || Util.str(x, key).equals(gg)));
                out.add(Util.obj(key, g, Keys.TITLE, title, Keys.TEXT, m.group(2).strip(), CatalogKeys.HAVE, have));
            }
        } catch (IOException e) { /* no samples */ }
        return out;
    }

    /** Whether a card may move to another folder (a style a project picked under its header may not); null when it may. */
    public java.util.function.Function<Map<String, Object>, String> moveCheck = (x) -> null;

    /** A Markdown file written whole (the copy agents read). */
    public static void writeMarkdown(Path p, String text) {
        try { StoreFiles.writeFileNow(p, text); } catch (IOException e) { Log.warn("Couldn't write " + p.getFileName() + ": " + e.getMessage()); }
    }
}
