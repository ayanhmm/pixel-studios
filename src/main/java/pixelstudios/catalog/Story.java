package pixelstudios.catalog;

import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Records;
import pixelstudios.catalog.Images;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A video marked as a <b>story</b> (reel.story = true) keeps its characters, places and things in reel.story_items:
 * [{id, kind: character | place | thing, name, notes, image?, waiting?: {site, since}}], with pictures in the video's
 * own folder (reels/&lt;video&gt;/story/). A picture can be uploaded, or made on an image site from Connections: the item
 * then waits, and the downloads watcher gives it the next picture downloaded from that site.
 * Each clip may name the items in it (clip.story_refs); their descriptions are added to its prompt, for continuity.
 * A <b>project</b> can keep common ones too (project.story_items, pictures in user-data/media/images/story/&lt;project&gt;/):
 * every story video in it can use them as well as its own.
 */
public final class Story {
    private Story() {}

    public static final List<String> KINDS = List.of("character", "place", "thing");
    public static final int MAX = 40;

    /** Whose items: a video's own (reel) or a project's common ones (project). */
    public record Owner(Map<String, Object> reel, Map<String, Object> project) {
        public Map<String, Object> map() { return reel != null ? reel : project; }
        public Path dir() { return reel != null ? VideoDao.dir(reel).resolve("images") : CatalogDao.picturesDir().resolve("project-images").resolve(U.str(project, "id")); }
        public void save() { if (reel != null) StoreSaves.saveReel(reel); else StoreSaves.saveProject(project); }
    }

    static Path dir(Map<String, Object> reel) { return VideoDao.dir(reel).resolve("images"); }

    public static Map<String, Object> own(Map<String, Object> owner, String id) {
        for (Map<String, Object> x : U.maps(owner.get("images"))) if (U.str(x, "id").equals(id)) return x;
        return null;
    }

    /** One of the video's own items, else one of its project's common ones. */
    public static Map<String, Object> item(Map<String, Object> reel, String id) {
        Map<String, Object> x = own(reel, id);
        return x != null ? x : own(Records.project(reel), id);
    }

    /** The cards a scene names in its Images and BG tabs (place, characters, things), and any older image_refs. */
    static List<Object> cardIds(Map<String, Object> clip) {
        Map<String, Object> pics = U.map(clip.get("images"));
        List<Object> ids = new ArrayList<>();
        if (U.truthy(pics, "place")) ids.add(U.str(pics, "place"));
        for (String k : List.of("characters", "things")) for (Object o : U.list(pics.get(k))) ids.add(String.valueOf(o));
        for (Object o : U.list(clip.get("image_refs"))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
        return ids;
    }

    /** "In this scene" (image_refs, the Idea tab's ticks) is part of the Images tab since 2026-11-29: each ticked card goes
     *  into the scene's own pictures (a place when it has none; characters and things added to the ones it has, up to
     *  Templates.MAX_CHARS and MAX_THINGS: code review 2026-12-02 #20b, they used to stop at 3 and 10 and be ignored when
     *  the scene had any), and image_refs goes. Still accepted from scripts, the API and imports. True when it changed. */
    public static boolean refsToImages(Map<String, Object> reel, Map<String, Object> clip) {
        if (!clip.containsKey("image_refs")) return false;
        List<Object> refs = U.list(clip.remove("image_refs"));
        Map<String, Object> pics = new LinkedHashMap<>(U.map(clip.get("images")));
        boolean hadPlace = U.truthy(pics, "place");
        List<Object> chars = new ArrayList<>(U.list(pics.get("characters"))), things = new ArrayList<>(U.list(pics.get("things")));
        for (Object o : refs) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String id = U.str(x, "id");
            switch (U.str(x, "kind")) {
                case "place" -> { if (!hadPlace && !U.truthy(pics, "place")) pics.put("place", id); }
                case "thing" -> { if (!things.contains(id) && things.size() < Cards.MAX_THINGS) things.add(id); }
                default -> { if (!chars.contains(id) && chars.size() < Cards.MAX_CHARS) chars.add(id); }
            }
        }
        if (!chars.isEmpty()) pics.put("characters", chars);
        if (!things.isEmpty()) pics.put("things", things);
        if (pics.isEmpty()) clip.remove("images"); else clip.put("images", pics);
        return true;
    }

    /** Every video's clips: their image_refs into their Images (once, on start). */
    public static void refsToImagesAll() {
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : U.maps(r.get("clips"))) if (refsToImages(r, c)) StoreSaves.saveClip(r, c);
    }

    /** What's added to a clip's prompt (for a video site): the cards it names, "Keep these consistent: Mira (character):
     *  red scarf, …; The harbour (place): …". */
    public static String promptAddition(Map<String, Object> reel, Map<String, Object> clip) {
        List<String> bits = new ArrayList<>();
        for (Object o : cardIds(clip)) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String notes = U.str(x, "notes").strip().replaceAll("\\s+", " ");
            bits.add(U.str(x, "name") + " (" + U.str(x, "kind") + ")" + (notes.isEmpty() ? "" : ": " + notes));
        }
        return bits.isEmpty() ? "" : "Keep these consistent: " + String.join("; ", bits);
    }

    /** The image-site prompt for an item's picture. */
    public static String picturePrompt(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> x) {
        String what = switch (U.str(x, "kind")) {
            case "place" -> "Establishing shot of a place, no people";
            case "thing" -> "Product-style picture of one object, plain background";
            default -> "Character reference sheet: full body, front and side view, plain light background";
        };
        String style = U.str(project, "prompt_suffix").strip();
        return what + ". " + U.str(x, "name") + (U.str(x, "notes").isBlank() ? "" : ": " + U.str(x, "notes").strip()) + "." + (style.isEmpty() ? "" : " Style: " + style + ".");
    }

    public static List<Map<String, Object>> reelsOf(Map<String, Object> project) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : Store.REELS.values()) if (U.str(r, "project").equals(U.str(project, "id"))) out.add(r);
        return out;
    }

    /** A new picture for an item (uploaded or picked up from downloads); the old one is deleted. */
    public static void setPicture(Owner owner, Map<String, Object> x, Path src, String filename) throws IOException {
        String saved = Images.saveTo(owner.dir(), src, filename, U.str(x, "name"), 1600);
        Images.toBin(U.str(x, "image"), "Old picture of “" + U.str(x, "name") + "”");   // (2026-12-02) into Recently deleted
        x.put("image", saved);
        x.remove("waiting");
        owner.save();
    }

    public static Map<String, Object> out(Map<String, Object> x) {
        Map<String, Object> o = new LinkedHashMap<>(x);
        o.put("file", U.truthy(x, "image") ? "user-data/" + U.str(x, "image") : "");
        if (x.get("gen") instanceof Map) o.put("gen_due", CatalogNeeds.generation.cardDue(x, "image"));
        return o;
    }

    static boolean exists(Path p) { return p != null && Files.isRegularFile(p); }
}
