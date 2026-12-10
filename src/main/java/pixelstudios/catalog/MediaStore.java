package pixelstudios.catalog;

import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.TemplateData;
import pixelstudios.util.Probe;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Saving media files, and where they are used. */
public final class MediaStore {
    /** user-data/media/image-index.json: every image in one file (id, name, kind, tags, rig, file, licence, source), so
     *  an AI agent (or anything else) finds an image that's already here with one read, before looking anywhere else.
     *  Written again after every change; never versioned. */
    static Path indexPath() { return CatalogDao.catalogFile("image-index.json"); }

    public static void writeIndex() {
        try {
            List<Object> all = new ArrayList<>();
            for (Object o : Library.list(Store.IMAGES)) {
                Map<String, Object> x = U.map(o), e = new java.util.LinkedHashMap<>();
                for (String k : List.of("id", "name", "description", "aliases", "tags", "rig", "moves", "file", "source", "license", "license_name", "creator", "credit", "landing", "lottie", "transparent", "hidden", "parent", "accuracy", "created", "variant_id", "variant_name", "variant_description", "variant_tags", "drawn_facing")) if (x.get(k) != null && !"".equals(x.get(k))) e.put(k, x.get(k));
                e.put("kind", !U.str(x, "lottie").isEmpty() ? "lottie" : U.str(x, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
                e.put("url", "/user-data/" + U.str(x, "file"));
                List<Object> vs = new ArrayList<>();   // (2026-12-03) its variants: what a scene or card may pick
                for (Map<String, Object> v : Variants.list(x)) {
                    Map<String, Object> vo = U.obj("id", U.str(v, "id"), "name", U.str(v, "name"), "url", "/user-data/" + U.str(v, "file"));
                    if (U.truthy(v, "description")) vo.put("description", U.str(v, "description"));   // what's different about it (2026-12-03)
                    if (!U.list(v.get("tags")).isEmpty()) vo.put("tags", v.get("tags"));
                    vs.add(vo);
                }
                if (!vs.isEmpty()) e.put("variants", vs);
                all.add(e);
            }
            Map<String, Object> idx = U.obj("_note", "Every image in Pixel Studios (Catalog → Images), kept up to date by the studio. Check here first: use an image that's already here before searching online or making one.",
                    "updated", U.stamp(), "count", (long) all.size(), "images", all);
            StoreFiles.writeFileNow(indexPath(), Json.pretty(idx));
        } catch (IOException e) {
            System.err.println("Couldn't write the image index: " + e.getMessage());
        }
    }

    /** A new picture in the image library, from a file saved in user-data/; an SVG's rig parts are noted. */
    public static Map<String, Object> addImage(String title, String saved, String source, List<Object> tags) throws IOException {
        Map<String, Object> e = U.obj("id", U.newId("img"), "name", title, "file", saved, "source", source, "tags", tags, "created", U.stamp());
        Transparency.note(e, Config.UD.resolve(saved));   // no background: it can be a prop
        if (saved.endsWith(".svg")) Images.noteRig(e, Config.UD.resolve(saved));
        LibraryRigs.syncRig(e);   // a rigged drawing is tagged "rigged"
        Store.IMAGES.put(U.str(e, "id"), e);
        saveImageAndIndex(e);
        return e;
    }

    /** Writes a Catalog image's record (the index is not rewritten). */
    public static void saveImage(Map<String, Object> e) { StoreFiles.writeJson(Library.imageDir().resolve(U.str(e, "id") + ".json"), e); }

    /** Writes a Catalog image's record, then the image index (user-data/media/image-index.json has every picture). */
    public static void saveImageAndIndex(Map<String, Object> e) {
        saveImage(e);
        writeIndex();
    }

    /** (code review 2026-12-08 #10) Where a Catalog id (a sound, picture or variant) is named: your templates and blocks,
     *  projects, videos and their scenes, other pictures' movements (not skipImage) and your movements. sceneVoice: false
     *  leaves out a scene's own voice. */
    public static List<String> usesOf(String id, String skipImage, boolean noSceneVoice) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (names(t, id)) out.add("template “" + U.str(t, "name") + "”");
        for (Map<String, Object> b : TemplateData.MY_BLOCKS.values()) if (names(b, id)) out.add("block “" + U.str(b, "name") + "”");
        for (Map<String, Object> p : Store.PROJECTS.values()) if (names(p, id)) out.add("project “" + U.str(p, "name") + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            Map<String, Object> top = new java.util.LinkedHashMap<>(r);
            top.remove("clips");
            if (names(top, id)) { out.add("video “" + U.str(r, "title") + "”"); continue; }
            for (Map<String, Object> c : U.maps(r.get("clips"))) {
                Map<String, Object> cc = c;
                if (noSceneVoice) { cc = new java.util.LinkedHashMap<>(c); cc.remove("voice"); }
                if (names(cc, id)) { out.add("a scene of “" + U.str(r, "title") + "”"); break; }
            }
        }
        if (skipImage != null) for (Map<String, Object> im : Store.IMAGES.values())
            if (!U.str(im, "id").equals(skipImage) && !U.str(im, "id").equals(id) && (names(im.get("moves"), id) || Variants.list(im).stream().anyMatch(v -> names(v.get("moves"), id))))
                out.add("picture “" + U.str(im, "name") + "” (its movements)");
        for (Map<String, Object> m : Movements.MINE.values()) if (names(m, id)) out.add("movement “" + U.str(m, "name") + "”");
        return out;
    }

    public static String inUse(List<String> users) {
        return "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? " and " + (users.size() - 5) + " more" : "") + ". Take it off them first.";
    }

    private static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) { for (Object v : m.values()) if (names(v, id)) return true; return false; }
        if (o instanceof List<?> l) { for (Object v : l) if (names(v, id)) return true; return false; }
        return o instanceof String s && s.equals(id);
    }

    /** Writes a Catalog audio's record. */
    public static void saveAudio(Map<String, Object> a) { StoreFiles.writeJson(Library.audioDir().resolve(U.str(a, "id") + ".json"), a); }

    /** (2026-12-02) A WAV made in the studio (a recorded or uploaded voice), moved into Catalog → Audios with its tags.
     *  Call under the lock. */
    public static Map<String, Object> keepAudio(Path wav, String name, String kind, List<Object> tags, String note) throws IOException {
        Path dst = freeFile(Library.audioDir().resolve("files"), name, ".wav");
        Files.move(wav, dst, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> a = U.obj("id", U.newId("aud"), "name", name, "kind", kind, "file", UserData.relative(dst), "duration", Probe.duration(dst),
                "created", U.stamp(), "note", note, "tags", new ArrayList<>(tags));
        Store.AUDIO.put(U.str(a, "id"), a);
        saveAudio(a);
        return a;
    }

    /** A file name that's free in dir, readable, from the name the owner gave (never replacing a file). */
    public static Path freeFile(Path dir, String name, String ext) throws IOException {
        Files.createDirectories(dir);
        String base = name.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
        if (base.isEmpty()) base = "file";
        if (base.length() > 60) base = U.head(base, 60).strip();
        // (code review 2026-12-02 #33) a name handed out is kept for this run: two saves of one name at once (outside the
        // lock) each get their own file
        synchronized (GIVEN) {
            Path f = dir.resolve(base + ext);
            for (int n = 2; Files.exists(f) || GIVEN.contains(f); n++) f = dir.resolve(base + " (" + n + ")" + ext);
            GIVEN.add(f);
            return f;
        }
    }
    private static final java.util.Set<Path> GIVEN = new java.util.HashSet<>();

    /** Keep a picture already in user-data/media/images/ in the image library too (a copy, so each can go its own way). */
    public static Map<String, Object> keepImage(Path src, String name, String source) throws IOException {
        String ext = src.toString().toLowerCase(Locale.ROOT).endsWith(".png") ? ".png" : ".jpg";
        Path dst = freeFile(CatalogDao.libraryPictures(), name, ext);
        Files.copy(src, dst);
        Map<String, Object> e = U.obj("id", U.newId("img"), "name", name, "file", UserData.relative(dst), "source", source, "created", U.stamp());
        Transparency.note(e, dst);
        Store.IMAGES.put(U.str(e, "id"), e);
        saveImageAndIndex(e);
        return e;
    }
}
