package pixelstudios.catalog;

import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cards: what a project and a video keep for their scenes, each a name and a description that a file is linked to,
 * so a scene can name a card before it has its file (it can then be generated, see {@link Generate}).
 *
 * <ul>
 *   <li><b>Images</b>: the characters, places and things ({@link Story}: {@code images: [{id, kind, name, notes, image,
 *       library?, gen?}]}).</li>
 *   <li><b>Videos</b>: {@code videos: [{id: "v-…", name, notes, video: a Catalog → Videos id or "", gen?}]} on a project
 *       (every video in it can use them) and on a video (its own). Routes: {@code POST /reels/<rid>/videos {id?, name,
 *       notes?, video?, gen?}}, {@code DELETE /reels/<rid>/videos/<id>}, the same under {@code /projects/<pid>/videos}.
 *       Older lists of Catalog ids are turned into cards when read.</li>
 * </ul>
 * A scene names its pictures ({@code images.place / characters / things}) and its background video ({@code bg.video})
 * by a card's id, or (older) by a Catalog id; {@link #picture} and {@link #videoCard} resolve either.
 */
public final class Cards {
    private Cards() {}

    public static final int MAX_VIDEOS = 40;

    // ------------------------------------------------------------ resolving what a scene names
    /** A scene's picture by a card's id (the video's or its project's) or a Catalog id: {name, file (in user-data, or
     *  "" when the card has no picture yet), card?: true}; null when it's neither. */
    public static Map<String, Object> picture(Map<String, Object> reel, String id) {
        Map<String, Object> card = reel == null ? null : Story.item(reel, id);
        if (card != null) return Util.obj(Keys.NAME, Util.str(card, Keys.NAME), Keys.FILE, Util.str(card, Keys.IMAGE), Keys.CARD, true, Keys.KIND, Util.str(card, Keys.KIND));
        Map<String, Object> img = Store.IMAGES.get(id);
        return img == null ? null : Util.obj(Keys.NAME, Util.str(img, Keys.NAME), Keys.FILE, Util.str(img, Keys.FILE));
    }

    // ------------------------------------------------------------ only the video's and its project's own (2026-12-01)
    /** A scene's pictures, background video and background elements must be the video's or its project's own (owner:
     *  "an element can only be added to clip if its card is either in project or in video"): a card by its id, or a
     *  Catalog id that one of those cards uses (older scenes name pictures so). */
    public static boolean ownPicture(Map<String, Object> reel, String id) { return ownPicture(reel, reel == null ? null : Records.project(reel), id); }
    /** The same, with its project given (an import's check has a stand-in project; code review 2026-12-08 #24). */
    public static boolean ownPicture(Map<String, Object> reel, Map<String, Object> project, String id) {
        if (reel == null || id == null || id.isEmpty()) return false;
        if (Story.item(reel, id) != null) return true;
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> c : Util.maps(o.get(Keys.IMAGES))) if (id.equals(Util.str(c, Keys.LIBRARY))) return true;
        return false;
    }
    /** A video card of the video or its project by its id, or a Catalog video one of them uses. */
    public static boolean ownVideo(Map<String, Object> reel, String id) { return ownVideo(reel, reel == null ? null : Records.project(reel), id); }
    public static boolean ownVideo(Map<String, Object> reel, Map<String, Object> project, String id) {
        if (reel == null || id == null || id.isEmpty()) return false;
        if (videoCard(reel, project, id) != null) return true;
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> c : videos(o)) if (id.equals(Util.str(c, Keys.VIDEO))) return true;
        return false;
    }

    /** A video card of the video, else of its project. */
    public static Map<String, Object> videoCard(Map<String, Object> reel, String id) { return videoCard(reel, Records.project(reel), id); }
    public static Map<String, Object> videoCard(Map<String, Object> reel, Map<String, Object> project, String id) {
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project)) {
            if (o == null) continue;
            for (Map<String, Object> c : videos(o)) if (Util.str(c, Keys.ID).equals(id)) return c;
        }
        return null;
    }

    // ------------------------------------------------------------ video cards
    /** A project's or video's video cards (an older list of Catalog ids turned into cards, kept so). */
    public static List<Map<String, Object>> videos(Map<String, Object> owner) {
        List<Object> raw = Util.list(owner.get(Keys.VIDEOS));
        boolean old = raw.stream().anyMatch(o -> !(o instanceof Map));
        if (!old) return Util.maps(raw);
        List<Object> out = new ArrayList<>();
        for (Object o : raw) out.add(o instanceof Map ? o : card(String.valueOf(o)));
        owner.put(Keys.VIDEOS, out);
        return Util.maps(out);
    }

    public static Map<String, Object> card(String videoId) {
        Map<String, Object> v = Store.VIDEOS.get(videoId);
        return Util.obj(Keys.ID, Util.newId("v"), Keys.NAME, v == null ? "Video" : Util.str(v, Keys.NAME), Keys.NOTES, "", Keys.VIDEO, v == null ? "" : videoId, Keys.CREATED, Util.stamp());
    }

    /** A project or video as shown: each card with generate settings says whether it still needs making (gen_due). */
    public static Map<String, Object> decorate(Map<String, Object> owner) {
        Map<String, Object> o = new LinkedHashMap<>(owner);
        List<Object> imgs = new ArrayList<>(), vids = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) imgs.add(Story.out(x));
        for (Map<String, Object> x : videos(owner)) vids.add(out(x));
        if (owner.containsKey(Keys.IMAGES)) o.put(Keys.IMAGES, imgs);
        if (owner.containsKey(Keys.VIDEOS)) o.put(Keys.VIDEOS, vids);
        return o;
    }

    public static Map<String, Object> out(Map<String, Object> c) {
        Map<String, Object> o = new LinkedHashMap<>(c);
        if (c.get(Keys.GEN) instanceof Map) o.put(Keys.GEN_DUE, CatalogNeeds.generation().cardDue(c, "video"));
        return o;
    }

    /** Turns every project's and video's older list of Catalog ids into cards, once (on start). Under the lock. */
    public static void migrate() {
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Util.list(p.get(Keys.VIDEOS)).stream().anyMatch(o -> !(o instanceof Map))) { videos(p); StoreSaves.saveProject(p); }
        for (Map<String, Object> r : Store.REELS.values()) if (Util.list(r.get(Keys.VIDEOS)).stream().anyMatch(o -> !(o instanceof Map))) { videos(r); StoreSaves.saveReel(r); }
    }

    public static void save(Map<String, Object> owner, boolean reel) { if (reel) StoreSaves.saveReel(owner); else StoreSaves.saveProject(owner); }

    /** How many characters and things a template or a scene may have (2026-11-30: "any number"; these keep a frame drawable). */
    public static final int MAX_CHARS = pixelstudios.config.Limits.value("characters");   // configs/lists/limits.json
    public static final int MAX_THINGS = pixelstudios.config.Limits.value("things");
}
