package pixelstudios;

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
 * Where each kind of thing lives inside user-data/ (layout 2, 2026-11-27): grouped into a few folders instead of
 * twenty at the top.
 *
 *   settings/   settings.json, project-layout.json
 *   work/       projects, reels (videos), ideas, agent-scripts, exports
 *   branding/   library (captions and hashtags), watermarks, watermark-folders.json
 *   media/      audio, image-library, images
 *   catalog/    sites, site-marks, site-settings, site-usage, site-icons, local-models
 *   templates/  your own blocks and templates            (unchanged)
 *   models/     local models, one folder each             (unchanged)
 *   downloads/  the inbox your browser downloads into     (unchanged, so the browser setting keeps working)
 *   accounts/, youtube-client.json   connections            (unchanged, never read by agents)
 *   versions/   earlier versions, mirroring the paths above
 *
 * Every path the studio builds goes through {@link #dir}. {@link #migrate} moves an older user-data/ into this
 * layout on start (once), and rewrites the paths stored inside its JSON files.
 */
final class Layout {
    private Layout() {}

    /** Old top-level name → its place now. Names not listed stay at the top. */
    static final Map<String, String> PLACES = new LinkedHashMap<>();
    static {
        for (String n : List.of("settings.json", "project-layout.json")) PLACES.put(n, "settings/" + n);
        for (String n : List.of("projects", "reels", "ideas", "agent-scripts", "exports", "instructions", "bin")) PLACES.put(n, "work/" + n);
        for (String n : List.of("library", "watermarks", "watermark-folders.json")) PLACES.put(n, "branding/" + n);
        for (String n : List.of("audio", "image-library", "images")) PLACES.put(n, "media/" + n);
        for (String n : List.of("sites", "site-marks", "site-settings", "site-usage", "site-icons", "local-models")) PLACES.put(n, "catalog/" + n);
    }

    /** user-data/'s path for a kind of thing, by its old top-level name ("reels", "settings.json", "models"…). */
    static Path dir(String name) { return Config.UD.resolve(rel(name)); }

    /** Its path inside user-data/, e.g. "reels" → "work/reels". */
    static String rel(String name) { return PLACES.getOrDefault(name, name); }

    /** A path inside user-data/ as it was in the old layout → as it is now (anything else unchanged). */
    static String newRel(String rel) {
        if (rel.startsWith("versions/")) return "versions/" + newRel(rel.substring("versions/".length()));
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            String old = e.getKey();
            if (rel.equals(old) || rel.startsWith(old + "/")) return e.getValue() + rel.substring(old.length());
        }
        return rel;
    }

    /** The reverse of {@link #newRel}: a path as it is now → as it was in the old layout (for checks written in old names). */
    static String oldRel(String rel) {
        if (rel.startsWith("versions/")) return "versions/" + oldRel(rel.substring("versions/".length()));
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            String now = e.getValue();
            if (rel.equals(now) || rel.startsWith(now + "/")) return e.getKey() + rel.substring(now.length());
        }
        return rel;
    }

    /** Move an older user-data/ into this layout. Safe to run every start: does nothing once it's done. */
    static void migrate() throws IOException {
        Path ud = Config.UD;
        if (!Files.isDirectory(ud)) return;
        boolean moved = false;
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            moved |= move(ud.resolve(e.getKey()), ud.resolve(e.getValue()));
            moved |= move(ud.resolve("versions").resolve(e.getKey()), ud.resolve("versions").resolve(e.getValue()));
        }
        if (!moved) return;
        int files = 0;
        try (Stream<Path> all = Files.walk(ud)) {
            for (Path f : all.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                String rel = ud.relativize(f).toString().replace('\\', '/');
                if (rel.startsWith("accounts/") || rel.startsWith("models/") || rel.equals("youtube-client.json")) continue;   // never read
                if (rewrite(f)) files++;
            }
        }
        System.out.println("user-data/ moved into folders (settings, work, branding, media, catalog); paths updated in " + files + " files.");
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
        System.err.println("Not moved (both exist): " + src + " and " + dst);
        return false;
    }

    /** Old-layout paths stored in a JSON file (e.g. "images/projects/x.jpg") → new ones. Only strings that name a
     *  file or folder that really exists in user-data/ are changed, so text like "audio/wav" is left alone. */
    static boolean rewrite(Path f) {
        try {
            String text = Files.readString(f);
            Object o = Json.parse(text);
            boolean[] changed = {false};
            Object out = walk(o, changed);
            if (!changed[0]) return false;
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, Json.pretty(out));
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (Exception e) {
            System.err.println("Couldn't update paths in " + f + ": " + e.getMessage());
            return false;
        }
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
            if (!now.equals(bare) && Files.exists(Config.UD.resolve(now))) { changed[0] = true; return now + s.substring(bare.length()); }
        }
        return o;
    }
}
