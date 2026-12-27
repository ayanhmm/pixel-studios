package pixelstudios.catalog;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.TemplateData;
import pixelstudios.util.Probe;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
                Map<String, Object> x = Util.map(o), e = new java.util.LinkedHashMap<>();
                for (String k : List.of("id", "name", "description", "aliases", "tags", "rig", "moves", "file", "source", "license", "license_name", "creator", "credit", "landing", "lottie", "transparent", "hidden", "parent", "accuracy", "created", "variant_id", "variant_name", "variant_description", "variant_tags", "drawn_facing")) if (x.get(k) != null && !"".equals(x.get(k))) e.put(k, x.get(k));
                e.put(Keys.KIND, !Util.str(x, Keys.LOTTIE).isEmpty() ? "lottie" : Util.str(x, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
                e.put(Keys.URL, "/user-data/" + Util.str(x, Keys.FILE));
                Library.withScoreAndSources(e, x);   // (2026-12-17) source tags and accuracy, to filter by
                List<Object> vs = new ArrayList<>();   // (2026-12-03) its variants: what a scene or card may pick
                for (Map<String, Object> v : Variants.list(x)) {
                    Map<String, Object> vo = Util.obj(Keys.ID, Util.str(v, Keys.ID), Keys.NAME, Util.str(v, Keys.NAME), Keys.URL, "/user-data/" + Util.str(v, Keys.FILE));
                    if (Util.truthy(v, Keys.DESCRIPTION)) vo.put(Keys.DESCRIPTION, Util.str(v, Keys.DESCRIPTION));   // what's different about it (2026-12-03)
                    if (!Util.list(v.get(Keys.TAGS)).isEmpty()) vo.put(Keys.TAGS, v.get(Keys.TAGS));
                    vs.add(vo);
                }
                if (!vs.isEmpty()) e.put(Keys.VARIANTS, vs);
                all.add(e);
            }
            Map<String, Object> idx = Util.obj(Keys._NOTE, "Every image in Pixel Studios (Catalog → Images), kept up to date by the studio. Check here first: use an image that's already here before searching online or making one.",
                    Keys.UPDATED, Util.stamp(), Keys.COUNT, (long) all.size(), Keys.IMAGES, all);
            StoreFiles.writeFileNow(indexPath(), Json.pretty(idx));
        } catch (IOException e) {
            Log.warn("Couldn't write the image index: " + e.getMessage());
        }
    }

    /** A new picture in the image library, from a file saved in user-data/; an SVG's rig parts are noted. */
    public static Map<String, Object> addImage(String title, String saved, String source, List<Object> tags) throws IOException {
        Map<String, Object> e = Util.obj(Keys.ID, Util.newId("img"), Keys.NAME, title, Keys.FILE, saved, Keys.SOURCE, source, Keys.TAGS, tags, Keys.CREATED, Util.stamp());
        Transparency.note(e, Config.ud().resolve(saved));   // no background: it can be a prop
        if (saved.endsWith(".svg")) Images.noteRig(e, Config.ud().resolve(saved));
        LibraryRigs.syncRig(e);   // a rigged drawing is tagged "rigged"
        Store.putImage(Util.str(e, Keys.ID), e);
        saveImageAndIndex(e);
        return e;
    }

    /** Writes a Catalog image's record (the index is not rewritten). */
    public static void saveImage(Map<String, Object> e) { StoreFiles.writeJson(Library.imageDir().resolve(Util.str(e, Keys.ID) + ".json"), e); }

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
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (names(t, id)) out.add("template “" + Util.str(t, Keys.NAME) + "”");
        for (Map<String, Object> b : TemplateData.MY_BLOCKS.values()) if (names(b, id)) out.add("block “" + Util.str(b, Keys.NAME) + "”");
        for (Map<String, Object> p : Store.PROJECTS.values()) if (names(p, id)) out.add("project “" + Util.str(p, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            Map<String, Object> top = new java.util.LinkedHashMap<>(r);
            top.remove(Keys.CLIPS);
            if (names(top, id)) { out.add("video “" + Util.str(r, Keys.TITLE) + "”"); continue; }
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) {
                Map<String, Object> cc = c;
                if (noSceneVoice) { cc = new java.util.LinkedHashMap<>(c); cc.remove(Keys.VOICE); cc.remove(Keys.NARRATION_KEPT); }
                if (names(cc, id)) { out.add("a scene of “" + Util.str(r, Keys.TITLE) + "”"); break; }
            }
        }
        if (skipImage != null) for (Map<String, Object> im : Store.IMAGES.values())
            if (!Util.str(im, Keys.ID).equals(skipImage) && !Util.str(im, Keys.ID).equals(id) && (names(im.get(Keys.MOVES), id) || Variants.list(im).stream().anyMatch(v -> names(v.get(Keys.MOVES), id))))
                out.add("picture “" + Util.str(im, Keys.NAME) + "” (its movements)");
        for (Map<String, Object> m : Movements.MINE.values()) if (names(m, id)) out.add("movement “" + Util.str(m, Keys.NAME) + "”");
        return out;
    }

    public static String inUse(List<String> users) {
        return "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? " and " + (users.size() - 5) + " more" : "") + ". Take it off them first.";
    }

    /** (2026-12-24, owner) The warning shown before a delete that takes it off what uses it; the page asks "Delete it anyway?". */
    public static String inUseAsk(List<String> users, String what) {
        return "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? " and " + (users.size() - 5) + " more" : "")
            + ". If you delete it, each of them simply goes back to having no " + what + ". Delete it anyway?";
    }

    private static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) { for (Object v : m.values()) if (names(v, id)) return true; return false; }
        if (o instanceof List<?> l) { for (Object v : l) if (names(v, id)) return true; return false; }
        return o instanceof String s && s.equals(id);
    }

    /** Writes a Catalog audio's record. */
    public static void saveAudio(Map<String, Object> a) { StoreFiles.writeJson(Library.audioDir().resolve(Util.str(a, Keys.ID) + ".json"), a); }

    /** (2026-12-02) A WAV made in the studio (a recorded or uploaded voice), moved into Catalog → Audios with its tags.
     *  Call under the lock. */
    public static Map<String, Object> keepAudio(Path wav, String name, String kind, List<Object> tags, String note) throws IOException {
        Path dst = freeFile(Library.audioDir().resolve("files"), name, ".wav");
        Files.move(wav, dst, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> a = Util.obj(Keys.ID, Util.newId("aud"), Keys.NAME, name, Keys.KIND, kind, Keys.FILE, UserData.relative(dst), Keys.DURATION, Probe.duration(dst),
                Keys.CREATED, Util.stamp(), Keys.NOTE, note, Keys.TAGS, new ArrayList<>(tags));
        Store.putAudio(Util.str(a, Keys.ID), a);
        saveAudio(a);
        return a;
    }

    /** A file name that's free in dir, readable, from the name the owner gave (never replacing a file). */
    public static Path freeFile(Path dir, String name, String ext) throws IOException {
        Files.createDirectories(dir);
        String base = name.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
        if (base.isEmpty()) base = "file";
        if (base.length() > 60) base = Util.head(base, 60).strip();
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
        Map<String, Object> e = Util.obj(Keys.ID, Util.newId("img"), Keys.NAME, name, Keys.FILE, UserData.relative(dst), Keys.SOURCE, source, Keys.CREATED, Util.stamp());
        Transparency.note(e, dst);
        Store.putImage(Util.str(e, Keys.ID), e);
        saveImageAndIndex(e);
        return e;
    }
}
