package pixelstudios.catalog;

import pixelstudios.catalog.api.VideoFolders;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Records;
import pixelstudios.catalog.Images;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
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
        public Path dir() { return reel != null ? VideoFolders.get().dir(reel).resolve("images") : CatalogDao.picturesDir().resolve("project-images").resolve(Util.str(project, Keys.ID)); }
        public void save() { if (reel != null) StoreSaves.saveReel(reel); else StoreSaves.saveProject(project); }
    }

    static Path dir(Map<String, Object> reel) { return VideoFolders.get().dir(reel).resolve("images"); }

    public static Map<String, Object> own(Map<String, Object> owner, String id) {
        for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(id)) return x;
        return null;
    }

    /** One of the video's own items, else one of its project's common ones. */
    public static Map<String, Object> item(Map<String, Object> reel, String id) {
        Map<String, Object> x = own(reel, id);
        return x != null ? x : own(Records.project(reel), id);
    }

    /** The cards a scene names in its Images and BG tabs (place, characters, things), and any older image_refs. */
    static List<Object> cardIds(Map<String, Object> clip) {
        Map<String, Object> pics = Util.map(clip.get(Keys.IMAGES));
        List<Object> ids = new ArrayList<>();
        if (Util.truthy(pics, Keys.PLACE)) ids.add(Util.str(pics, Keys.PLACE));
        for (String k : List.of("characters", "things")) for (Object o : Util.list(pics.get(k))) ids.add(String.valueOf(o));
        for (Object o : Util.list(clip.get(Keys.IMAGE_REFS))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
        return ids;
    }

    /** "In this scene" (image_refs, the Idea tab's ticks) is part of the Images tab since 2026-11-29: each ticked card goes
     *  into the scene's own pictures (a place when it has none; characters and things added to the ones it has, up to
     *  Templates.MAX_CHARS and MAX_THINGS: code review 2026-12-02 #20b, they used to stop at 3 and 10 and be ignored when
     *  the scene had any), and image_refs goes. Still accepted from scripts, the API and imports. True when it changed. */
    public static boolean refsToImages(Map<String, Object> reel, Map<String, Object> clip) {
        if (!clip.containsKey(Keys.IMAGE_REFS)) return false;
        List<Object> refs = Util.list(clip.remove(Keys.IMAGE_REFS));
        Map<String, Object> pics = new LinkedHashMap<>(Util.map(clip.get(Keys.IMAGES)));
        boolean hadPlace = Util.truthy(pics, Keys.PLACE);
        List<Object> chars = new ArrayList<>(Util.list(pics.get(Keys.CHARACTERS))), things = new ArrayList<>(Util.list(pics.get(Keys.THINGS)));
        for (Object o : refs) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String id = Util.str(x, Keys.ID);
            switch (Util.str(x, Keys.KIND)) {
                case "place" -> { if (!hadPlace && !Util.truthy(pics, Keys.PLACE)) pics.put(Keys.PLACE, id); }
                case "thing" -> { if (!things.contains(id) && things.size() < Cards.MAX_THINGS) things.add(id); }
                default -> { if (!chars.contains(id) && chars.size() < Cards.MAX_CHARS) chars.add(id); }
            }
        }
        if (!chars.isEmpty()) pics.put(Keys.CHARACTERS, chars);
        if (!things.isEmpty()) pics.put(Keys.THINGS, things);
        if (pics.isEmpty()) clip.remove(Keys.IMAGES); else clip.put(Keys.IMAGES, pics);
        return true;
    }

    /** Every video's clips: their image_refs into their Images (once, on start). */
    public static void refsToImagesAll() {
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (refsToImages(r, c)) StoreSaves.saveClip(r, c);
    }

    /** What's added to a clip's prompt (for a video site): the cards it names, "Keep these consistent: Mira (character):
     *  red scarf, …; The harbour (place): …". */
    public static String promptAddition(Map<String, Object> reel, Map<String, Object> clip) {
        List<String> bits = new ArrayList<>();
        for (Object o : cardIds(clip)) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String notes = Util.str(x, Keys.NOTES).strip().replaceAll("\\s+", " ");
            bits.add(Util.str(x, Keys.NAME) + " (" + Util.str(x, Keys.KIND) + ")" + (notes.isEmpty() ? "" : ": " + notes));
        }
        return bits.isEmpty() ? "" : "Keep these consistent: " + String.join("; ", bits);
    }

    /** The image-site prompt for an item's picture. */
    public static String picturePrompt(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> x) {
        String what = switch (Util.str(x, Keys.KIND)) {
            case "place" -> "Establishing shot of a place, no people";
            case "thing" -> "Product-style picture of one object, plain background";
            default -> "Character reference sheet: full body, front and side view, plain light background";
        };
        String style = Util.str(project, Keys.PROMPT_SUFFIX).strip();
        return what + ". " + Util.str(x, Keys.NAME) + (Util.str(x, Keys.NOTES).isBlank() ? "" : ": " + Util.str(x, Keys.NOTES).strip()) + "." + (style.isEmpty() ? "" : " Style: " + style + ".");
    }

    public static List<Map<String, Object>> reelsOf(Map<String, Object> project) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : Store.REELS.values()) if (Util.str(r, Keys.PROJECT).equals(Util.str(project, Keys.ID))) out.add(r);
        return out;
    }

    /** A new picture for an item (uploaded or picked up from downloads); the old one is deleted. */
    public static void setPicture(Owner owner, Map<String, Object> x, Path src, String filename) throws IOException {
        String saved = Images.saveTo(owner.dir(), src, filename, Util.str(x, Keys.NAME), 1600);
        Images.toBin(Util.str(x, Keys.IMAGE), "Old picture of “" + Util.str(x, Keys.NAME) + "”");   // (2026-12-02) into Recently deleted
        x.put(Keys.IMAGE, saved);
        x.remove(Keys.WAITING);
        owner.save();
    }

    public static Map<String, Object> out(Map<String, Object> x) {
        Map<String, Object> o = new LinkedHashMap<>(x);
        o.put(Keys.FILE, Util.truthy(x, Keys.IMAGE) ? "user-data/" + Util.str(x, Keys.IMAGE) : "");
        if (x.get(Keys.GEN) instanceof Map) o.put(Keys.GEN_DUE, CatalogNeeds.generation().cardDue(x, "image"));
        return o;
    }

    static boolean exists(Path p) { return p != null && Files.isRegularFile(p); }
}
