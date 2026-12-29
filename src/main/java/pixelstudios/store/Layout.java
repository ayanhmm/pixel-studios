package pixelstudios.store;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Where each kind of thing lives inside user-data/ (layout 3, 2026-11-29: folders named as the screen names them;
 * layout 2, 2026-11-27, grouped twenty top-level folders into a few).
 *
 *   settings/     settings.json, project-layout.json
 *   work/         projects, reels (videos), ideas, agent-scripts, exports
 *   branding/     library (captions and hashtags), watermarks, watermark-folders.json
 *   media/        audio, image-library, images (a video's Images: work/reels/&lt;video&gt;/images/; a project's:
 *                 media/images/project-images/&lt;project&gt;/)
 *   connections/  sites, site-marks, site-settings, site-usage, site-icons, local-models   (Connections; was catalog/)
 *   catalog/      your own blocks and templates, tags.json                                  (Catalog; was templates/)
 *   models/       local models, one folder each             (unchanged)
 *   downloads/  the inbox your browser downloads into     (unchanged, so the browser setting keeps working)
 *   accounts/, youtube-client.json   connections            (unchanged, never read by agents)
 *   versions/   earlier versions, mirroring the paths above
 *
 * Every path the studio builds goes through {@link #dir}. {@link #migrate} moves an older user-data/ into this
 * layout on start (once), and rewrites the paths stored inside its JSON files. Files keep their names: only the
 * folders they're in, and the paths pointing at them, change. It also renames the fields of older records
 * ({@link #renameKeys}): a project's and video's story_items are images, a scene's pictures are images and its
 * story_refs image_refs, and site kinds are video, clipping, captions, audio, images and scoring.
 */
public final class Layout {
    private Layout() {}

    /** What's in Connections (user-data/connections/, user-data/catalog/ in layout 2). */
    static final List<String> CONNECTIONS = List.of("sites", "site-marks", "site-settings", "site-usage", "site-icons", "local-models");
    /** Old top-level name → its place now. Names not listed stay at the top. */
    static final Map<String, String> PLACES = new LinkedHashMap<>();
    static {
        for (String n : List.of("settings.json", "project-layout.json")) PLACES.put(n, "settings/" + n);
        for (String n : List.of("projects", "reels", "ideas", "agent-scripts", "exports", "instructions", "styles", "guides", "bin", "builds", "queues")) PLACES.put(n, "work/" + n);
        for (String n : List.of("library", "watermarks", "watermark-folders.json")) PLACES.put(n, "branding/" + n);
        for (String n : List.of("audio", "image-library", "images", "videos")) PLACES.put(n, "media/" + n);
        for (String n : CONNECTIONS) PLACES.put(n, "connections/" + n);
        PLACES.put(Keys.TEMPLATES, "catalog");
    }
    /** Layout 2 → 3 for paths inside a folder: a video's and a project's story pictures are their Images. */
    private static final List<String[]> INNER = List.of(
            new String[]{"^(work/reels/[^/]+)/story(/|$)", "$1/images$2"},
            new String[]{"^media/images/story(/|$)", "media/images/project-images$1"});

    /** user-data/'s path for a kind of thing, by its old top-level name ("reels", "settings.json", "models"…). */
    public static Path dir(String name) { return Config.ud().resolve(rel(name)); }

    /** Its path inside user-data/, e.g. "reels" → "work/reels". */
    static String rel(String name) { return PLACES.getOrDefault(name, name); }

    /** A path inside user-data/ as it was in the old layout → as it is now (anything else unchanged). */
    public static String newRel(String rel) {
        if (rel.startsWith("versions/")) return "versions/" + newRel(rel.substring("versions/".length()));
        return inner(top(rel));
    }
    private static String top(String rel) {
        for (String n : CONNECTIONS) {   // layout 2's catalog/ is connections/
            String old = "catalog/" + n;
            if (rel.equals(old) || rel.startsWith(old + "/")) return "connections/" + n + rel.substring(old.length());
        }
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            String old = e.getKey();
            if (rel.equals(old) || rel.startsWith(old + "/")) return e.getValue() + rel.substring(old.length());
        }
        return rel;
    }
    private static String inner(String rel) {
        for (String[] r : INNER) { String now = rel.replaceFirst(r[0], r[1]); if (!now.equals(rel)) return now; }
        return rel;
    }

    /** The reverse of {@link #newRel}: a path as it is now → as it was in the old layout (for checks written in old names). */
    public static String oldRel(String rel) {
        if (rel.startsWith("versions/")) return "versions/" + oldRel(rel.substring("versions/".length()));
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            String now = e.getValue();
            if (rel.equals(now) || rel.startsWith(now + "/")) return e.getKey() + rel.substring(now.length());
        }
        return rel;
    }

    /** Move an older user-data/ into this layout. Safe to run every start: does nothing once it's done. */
    static void migrate() throws IOException {
        Path ud = Config.ud();
        if (!Files.isDirectory(ud)) return;
        boolean moved = false;
        for (String n : CONNECTIONS) {   // layout 2 → 3: catalog/ is connections/ (before templates/ becomes catalog/)
            moved |= move(ud.resolve("catalog").resolve(n), ud.resolve("connections").resolve(n));
            moved |= move(ud.resolve("versions").resolve("catalog").resolve(n), ud.resolve("versions").resolve("connections").resolve(n));
        }
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            moved |= move(ud.resolve(e.getKey()), ud.resolve(e.getValue()));
            moved |= move(ud.resolve("versions").resolve(e.getKey()), ud.resolve("versions").resolve(e.getValue()));
        }
        for (Path root : List.of(ud, ud.resolve("versions"))) {   // a video's story/ is its images/; a project's in project-images/
            Path reels = root.resolve("work").resolve("reels");
            if (Files.isDirectory(reels)) try (DirectoryStream<Path> ds = Files.newDirectoryStream(reels, Files::isDirectory)) {
                for (Path r : ds) if (Files.isDirectory(r.resolve("story"))) moved |= move(r.resolve("story"), r.resolve("images"));
            }
            moved |= move(root.resolve("media").resolve("images").resolve("story"), root.resolve("media").resolve("images").resolve("project-images"));
        }
        Path mark = ud.resolve("settings").resolve("layout.json");
        if (!moved && Files.isRegularFile(mark)) return;
        int files = 0;
        try (Stream<Path> all = Files.walk(ud)) {
            for (Path f : all.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                String rel = ud.relativize(f).toString().replace('\\', '/');
                if (rel.startsWith("accounts/") || rel.startsWith("models/") || rel.equals("youtube-client.json")) continue;   // never read
                if (rewrite(f)) files++;
            }
        }
        Files.createDirectories(mark.getParent());
        Files.writeString(mark, "{\n  \"layout\": 3,\n  \"note\": \"user-data/ is in layout 3: folders and fields named as the screen names them\"\n}\n");
        if (files > 0) Log.info("user-data/ is in layout 3 (connections/, catalog/, images/ folders; fields named as on screen): " + files + " files updated.");
    }

    /** src → dst; when both are folders, their contents are merged (nothing is overwritten). */
    private static boolean move(Path src, Path dst) throws IOException {
        if (!Files.exists(src, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false;
        if (!Files.exists(dst)) {
            Files.createDirectories(dst.getParent());
            Files.move(src, dst);
            return true;
        }
        if (Files.isDirectory(src) && Files.isDirectory(dst)) {
            List<Path> kids = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(src)) { for (Path k : ds) kids.add(k); }
            for (Path k : kids) move(k, dst.resolve(k.getFileName().toString()));
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(src)) { if (!ds.iterator().hasNext()) Files.delete(src); }
            return true;
        }
        Log.warn("Not moved (both exist): " + src + " and " + dst);
        return false;
    }

    /** Old-layout paths stored in a JSON file (e.g. "images/projects/x.jpg") → new ones. Only strings that name a
     *  file or folder that really exists in user-data/ are changed, so text like "audio/wav" is left alone. */
    public static boolean rewrite(Path f) {
        try {
            ReadCounter.count();
            String text = Files.readString(f);
            Object o = Json.parse(text);
            boolean[] changed = {false};
            Object out = walk(o, changed);
            String what = whatIs(Config.ud().relativize(f).toString().replace('\\', '/'));
            if (out instanceof Map<?, ?> m && !what.isEmpty()) { Map<String, Object> x = Util.map(m); if (renameKeys(x, what)) { changed[0] = true; out = x; } }
            if (!changed[0]) return false;
            StoreFiles.writeFileNow(f, Json.pretty(out));
            return true;
        } catch (Exception e) {
            Log.warn("Couldn't update paths in " + f + ": " + e.getMessage());
            return false;
        }
    }

    /** What a JSON file inside user-data/ holds, by its path ("" when its fields never change names). */
    static String whatIs(String rel) {
        if (rel.startsWith("versions/")) rel = rel.substring("versions/".length());
        if (rel.matches("work/projects/[^/]+\\.json(/.*)?")) return "project";
        if (rel.matches("work/reels/[^/]+/clips/.*")) return "clip";
        if (rel.matches("work/reels/[^/]+/reel\\.json(/.*)?")) return "reel";
        if (rel.startsWith("work/agent-scripts/")) return "script";
        if (rel.startsWith("connections/sites/") || rel.startsWith("catalog/sites/")) return "site";
        return "";
    }

    /** An older record's fields → their names now (what = project, reel, clip, script or site). True when it changed. */
    public static boolean renameKeys(Map<String, Object> x, String what) {
        boolean changed = false;
        switch (what) {
            case "project", "script" -> changed = rename(x, "story_items", "images");
            case "reel" -> {
                changed = rename(x, "story_items", "images");
                if (x.remove(Keys.STORY) != null) changed = true;   // every video is a story now
                for (Object c : Util.list(x.get(Keys.CLIPS))) if (c instanceof Map<?, ?> cm) changed |= renameKeys(Util.map(cm), "clip");
            }
            case "clip" -> { changed = rename(x, "pictures", "images"); changed |= rename(x, "story_refs", "image_refs"); }
            case "site" -> {
                String k = Util.str(x, Keys.KIND), now = Config.normKind(k);
                if (x.containsKey(Keys.KIND) && !now.equals(k)) { x.put(Keys.KIND, now); changed = true; }
            }
            default -> { }
        }
        return changed;
    }
    private static boolean rename(Map<String, Object> x, String old, String now) {
        if (!x.containsKey(old)) return false;
        Object v = x.remove(old);
        x.putIfAbsent(now, v);
        return true;
    }

    /** A request's older field names → the names now (story_items, story_refs and a scene's pictures), so older
     *  pages, agents and scripts keep working. */
    public static void aliasBody(List<String> parts, Map<String, Object> body) {
        if (body == null || parts.isEmpty() || !List.of("reels", "projects", "agent-scripts").contains(parts.get(0))) return;
        try {
            rename(body, "story_items", "images");
            rename(body, "story_refs", "image_refs");
            if (parts.size() >= 4 && parts.get(0).equals("reels") && parts.get(2).equals("clips")) rename(body, "pictures", "images");
        } catch (UnsupportedOperationException ignored) { /* an empty, fixed body */ }
    }

    private static Object walk(Object o, boolean[] changed) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> x = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) x.put(String.valueOf(e.getKey()), walk(e.getValue(), changed));
            return x;
        }
        if (o instanceof List<?> l) {
            List<Object> x = new ArrayList<>();
            for (Object v : l) x.add(walk(v, changed));
            return x;
        }
        if (o instanceof String s && s.indexOf('/') > 0 && !s.contains("://")) {   // a path, never a plain word like "audio"
            String bare = s.replaceAll("[?#].*$", ""), now = newRel(bare);
            if (!now.equals(bare) && Files.exists(Config.ud().resolve(now))) { changed[0] = true; return now + s.substring(bare.length()); }
        }
        return o;
    }
}
