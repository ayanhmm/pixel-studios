package pixelstudios.store;

import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The search's to-do list (2026-12-29, the owner): which searchable items changed since a search last read them, one
 * {@code <source>/<id>} per line, each at most once, in user-data/settings/search-to-do.txt. It never holds what an item
 * says, only which one changed. The studio writes it at its one door for saves ({@link StoreChanges#touch}, which
 * {@link StoreFiles#writeJson} and {@link StoreFiles#writeText} call, and {@link StoreFiles#forget} for a folder deleted
 * whole), also while search by meaning is off or its add-on isn't there. Code that saves around that door says so itself
 * ({@link #noteItem}, {@link #noteList}, {@link #noteEverything}).
 *
 * <p>A line is {@code <source>/<id>} for a file that belongs to one item (a picture, a sound, a video, a project, a
 * project's video, a movement, a pose, a movable aspect), {@code <source>/*} for a list whose files don't (templates,
 * blocks, instructions, creation styles, guides, ready-made shapes): that whole list is compared. {@code *} means
 * everything (a backup was restored). Whoever reads the list (the semantic search add-on) takes it with {@link #take} and,
 * once what it read is saved, removes those lines with {@link #done}: a line whose item changed again since it was taken
 * stays. The core never needs that reader: without it the list only grows to one line per item.
 */
public final class ChangedItems {
    private ChangedItems() {}

    /** The line that means everything. */
    public static final String EVERYTHING = "*";
    /** A list's line ends with this. */
    public static final String WHOLE = "/*";
    private static final Pattern LINE = Pattern.compile("\\*|[a-z0-9][a-z0-9-]{0,40}/(\\*|[A-Za-z0-9][A-Za-z0-9_.:-]{0,199})");

    /** Paths in user-data/ (as {@link Store#udRel} gives them) that belong to one item: the pattern, its source. */
    private static final List<Object[]> ONE = List.of(
            new Object[] {Pattern.compile("media/image-library/([^/]+)\\.json"), "images"},
            new Object[] {Pattern.compile("media/audio/([^/]+)\\.json"), "audio"},
            new Object[] {Pattern.compile("media/videos/([^/]+)\\.json"), "videos"},
            new Object[] {Pattern.compile("work/projects/([^/]+)\\.json"), "projects"},
            new Object[] {Pattern.compile("catalog/movements/([^/]+)\\.json"), "movements"},
            new Object[] {Pattern.compile("catalog/poses/([^/]+)\\.json"), "poses"},
            new Object[] {Pattern.compile("catalog/aspects/([^/]+)\\.json"), "aspects"});
    /** Folders whose files belong to a list as a whole: the folder, its source. */
    private static final List<String[]> LISTS = List.of(new String[] {"catalog/templates/", "templates"}, new String[] {"catalog/blocks/", "blocks"},
            new String[] {"work/instructions/", "instructions"}, new String[] {"work/styles/", "styles"}, new String[] {"work/guides/", "guides"});
    private static final Pattern REEL = Pattern.compile("work/reels/([^/]+)(/.*)?");

    private static final Object LOCK = new Object();   // after Store.LOCK, never before it
    private static Map<String, Long> lines;            // line → the number of its last change (in memory only)
    private static long counter;
    private static boolean missing, damaged;
    private static Path file;
    private static Runnable listener = () -> { };

    /** The file, user-data/settings/search-to-do.txt. */
    public static Path file() { return Store.ud() == null ? null : Store.ud().resolve("settings").resolve("search-to-do.txt"); }

    /** Notes the change of a file inside user-data/, if it belongs to a searchable item (called by StoreChanges.touch). */
    static void note(Path p) {
        String rel;
        try { rel = Store.udRel(p); } catch (IllegalArgumentException e) { return; }
        String line = lineFor(rel);
        if (line != null) add(line);
    }

    /** The line a change to this file (its path inside user-data/) makes, or null when it belongs to no searchable item. */
    static String lineFor(String rel) {
        if (rel.startsWith("versions/") || rel.startsWith("work/bin/") || rel.endsWith(".tmp")) return null;
        for (Object[] o : ONE) {
            Matcher m = ((Pattern) o[0]).matcher(rel);
            if (m.matches()) return o[1] + "/" + m.group(1);
        }
        for (String[] l : LISTS) if (rel.startsWith(l[0]) || rel.equals(l[0].substring(0, l[0].length() - 1))) return l[1] + WHOLE;
        Matcher r = REEL.matcher(rel);
        if (r.matches()) {   // a project's video: anything in its folder (reel.json, a clip, its script) is its text
            String folder = r.group(1);
            synchronized (Store.LOCK) {
                for (Map<String, Object> reel : Store.REELS.values()) if (folder.equals(Util.str(reel, Keys.FOLDER))) return "reels/" + Util.str(reel, Keys.ID);
            }
            return "reels" + WHOLE;   // not known (yet, or any more): compare the list
        }
        return null;
    }

    /** A file inside user-data/ changed or went, saved without StoreFiles (a delete with Files.delete, a move). */
    public static void noteFile(Path p) { note(p); }

    /** One item of a source changed (for a save that doesn't go through StoreFiles). */
    public static void noteItem(String source, String id) { add(source + "/" + id); }

    /** Something in this source changed, but not one item alone: the whole list is compared. */
    public static void noteList(String source) { add(source + WHOLE); }

    /** Everything may have changed (a backup was restored): the reader compares everything. */
    public static void noteEverything() { add(EVERYTHING); }

    private static void add(String line) {
        if (!LINE.matcher(line).matches()) return;
        Runnable tell;
        synchronized (LOCK) {
            load();
            boolean isNew = !lines.containsKey(line);
            lines.put(line, ++counter);
            if (isNew) append(line);
            tell = listener;
        }
        try { tell.run(); } catch (RuntimeException e) { Log.warn("The search's to-do list: " + e.getMessage()); }
    }

    /** The lines now, each with the number of its last change: what {@link #done} is given back. */
    public static Map<String, Long> take() {
        synchronized (LOCK) { load(); return new LinkedHashMap<>(lines); }
    }

    /** How many lines wait. */
    public static int size() { synchronized (LOCK) { load(); return lines.size(); } }

    /** Removes these lines, each only if it hasn't changed again since it was taken (its number is the same). */
    public static void done(Map<String, Long> taken) {
        synchronized (LOCK) {
            load();
            boolean any = false;
            for (Map.Entry<String, Long> e : taken.entrySet())
                if (e.getValue().equals(lines.get(e.getKey()))) { lines.remove(e.getKey()); any = true; }
            if (any) rewrite();
        }
    }

    /** Whether the list can be trusted to hold every change: false when its file was missing or damaged at start (then
     *  the reader compares everything once and calls {@link #trusted}). */
    public static boolean trustworthy() { synchronized (LOCK) { load(); return !missing && !damaged; } }

    /** Why the list can't be trusted ("missing", "damaged"), or "". */
    public static String distrust() { synchronized (LOCK) { load(); return missing ? "missing" : damaged ? "damaged" : ""; } }

    /** The reader compared everything: the list is whole from now on. */
    public static void trusted() { synchronized (LOCK) { load(); missing = false; damaged = false; } }

    /** Who to tell when a line is added (one reader; it must not wait, and must not take the studio's lock). */
    public static void onChange(Runnable r) { synchronized (LOCK) { listener = r == null ? () -> { } : r; } }

    private static void load() {   // under LOCK
        Path f = file();
        if (f == null) { lines = new LinkedHashMap<>(); file = null; return; }   // no data folder yet
        if (lines != null && f.equals(file)) return;
        file = f;
        lines = new LinkedHashMap<>();
        missing = !Files.isRegularFile(f);
        damaged = false;
        if (missing) { rewrite(); return; }
        try {
            for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                String s = l.strip();
                if (s.isEmpty()) continue;
                if (LINE.matcher(s).matches()) lines.put(s, ++counter); else damaged = true;
            }
        } catch (IOException | RuntimeException e) { damaged = true; }
        if (damaged) { Log.warn("The search's to-do list was damaged: what can be read is kept, and everything is compared once."); rewrite(); }
    }

    private static void append(String line) {   // under LOCK
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) { Log.warn("Couldn't add to the search's to-do list: " + e.getMessage()); damaged = true; }
    }

    private static void rewrite() {   // under LOCK
        if (file == null) return;
        StringBuilder b = new StringBuilder();
        for (String l : new ArrayList<>(lines.keySet())) b.append(l).append('\n');
        try { StoreFiles.writeFileNow(file, b.toString()); }
        catch (IOException e) { Log.warn("Couldn't write the search's to-do list: " + e.getMessage()); damaged = true; }
    }

    /** Forgets what was read (a test or a second studio pointed at other data reads its own file next time). */
    static void reset() { synchronized (LOCK) { lines = null; file = null; } }
}
