package pixelstudios.addons.autopilot.tools;

import pixelstudios.catalog.CardNames;
import pixelstudios.catalog.Cards;
import pixelstudios.http.Response;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: card ids (2026-12-15, found in a supervised run: a model passed picture names where a scene's images need
 * card ids, retried about ten times, then made a second card with the same name). Lookups show each picture's card id;
 * the scene tools turn a name into the video's card id, adding the Catalog picture as a card when it is not one yet.
 */
public final class AutopilotCardIds {
    private AutopilotCardIds() {}

    /** Where a Catalog picture is a card: "in this video as s-…", "in the project as s-…", or "" (a card links it, or has its name). */
    public static List<String> cardsOf(String imageId, String name, String videoId) {
        List<String> out = new ArrayList<>();
        synchronized (Store.LOCK) {
            Map<String, Object> reel = videoId.isBlank() ? null : Store.REELS.get(videoId);
            Map<String, Object> project = reel == null ? null : Records.project(reel);
            if (reel != null) {
                for (Map<String, Object> c : Util.maps(reel.get(Keys.IMAGES))) if (is(c, imageId, name)) out.add("in this video as " + Util.str(c, Keys.ID));
                if (project != null) for (Map<String, Object> c : Util.maps(project.get(Keys.IMAGES))) if (is(c, imageId, name)) out.add("in the project as " + Util.str(c, Keys.ID));
            } else {
                for (Map<String, Object> p : Store.PROJECTS.values())
                    for (Map<String, Object> c : Util.maps(p.get(Keys.IMAGES))) if (is(c, imageId, name) && out.size() < 4) out.add("in project " + Util.str(p, Keys.ID) + " as " + Util.str(c, Keys.ID));
            }
        }
        return out;
    }

    /**
     * (2026-12-17, owner: found picture to card in one call) What a search result says about a Catalog picture for a video:
     * its card id when it is one already, else the exact call that makes it one.
     */
    public static String cardHint(String imageId, String name, String videoId) {
        List<String> cards = cardsOf(imageId, name, videoId);
        if (!cards.isEmpty()) return String.join("; ", cards);
        if (videoId.isBlank()) return "";
        return "not a card yet: " + imageId + ", add it in one call: set_video_card {\"video_id\": \"" + videoId + "\", \"image_id\": \"" + imageId + "\"}";
    }

    private static boolean is(Map<String, Object> card, String imageId, String name) {
        return imageId.equals(Util.str(card, Keys.LIBRARY)) || (!name.isBlank() && Util.str(card, Keys.NAME).strip().equalsIgnoreCase(name.strip()));
    }

    /** A line for the head of open_video: this video's and its project's cards, name = id; "" when none. */
    public static String cardLine(String videoId) {
        StringBuilder b = new StringBuilder();
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(videoId);
            if (reel == null) return "";
            for (Map<String, Object> c : Util.maps(reel.get(Keys.IMAGES))) b.append(b.length() == 0 ? "" : ", ").append("“").append(Util.str(c, Keys.NAME)).append("” = ").append(Util.str(c, Keys.ID));
            if (b.length() > 0) b.insert(0, "This video's cards (a scene's images take these ids, not names): ");
            Map<String, Object> p = Records.project(reel);
            StringBuilder pb = new StringBuilder();
            if (p != null) for (Map<String, Object> c : Util.maps(p.get(Keys.IMAGES))) pb.append(pb.length() == 0 ? "" : ", ").append("“").append(Util.str(c, Keys.NAME)).append("” = ").append(Util.str(c, Keys.ID));
            if (pb.length() > 0) b.append(b.length() == 0 ? "" : "\n").append("The project's cards: ").append(pb);
        }
        return b.toString();
    }

    /** A project's cards as {name: id}, for open_project. */
    public static Map<String, Object> projectCards(String projectId) {
        Map<String, Object> out = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            Map<String, Object> p = Store.PROJECTS.get(projectId);
            if (p != null) for (Map<String, Object> c : Util.maps(p.get(Keys.IMAGES))) out.put(Util.str(c, Keys.NAME), Util.str(c, Keys.ID));
        }
        return out;
    }

    /**
     * Before change_scene: the names (and Catalog ids) in fields.images (place, characters, things) become the video's card ids.
     * A card of that name is used (never a second one made); else the Catalog picture of that id or exact name becomes a
     * card of the video. Returns an error text (a shared name: the ids to choose from), or null. The fields are changed in place.
     */
    public static String mapScenePictures(String videoId, Map<String, Object> a) throws IOException {
        Object f = a.get("fields");
        if (f instanceof String txt && txt.strip().startsWith("{")) { try { f = Json.parse(txt.strip()); a.put("fields", f); } catch (RuntimeException e) { return null; } }
        if (!(f instanceof Map<?, ?>) || !(Util.map(f).get(Keys.IMAGES) instanceof Map<?, ?>)) return null;
        Map<String, Object> pics = Util.map(Util.map(f).get(Keys.IMAGES));
        Map<String, Object> reel;
        synchronized (Store.LOCK) { reel = Store.REELS.get(videoId); }
        if (reel == null) return null;
        if (pics.get(Keys.PLACE) instanceof String p && !p.isBlank()) {
            String r = one(reel, p, "place");
            if (r != null && r.startsWith("!")) return r.substring(1);
            if (r != null) pics.put(Keys.PLACE, r);
        }
        for (String k : List.of("characters", "things")) {
            if (!(pics.get(k) instanceof List<?> l)) continue;
            List<Object> out = new ArrayList<>();
            for (Object o : l) {
                String r = o instanceof String s && !s.isBlank() ? one(reel, s, k.equals("characters") ? "character" : "thing") : null;
                if (r != null && r.startsWith("!")) return r.substring(1);
                out.add(r != null ? r : o);
            }
            pics.put(k, out);
        }
        return null;
    }

    /** The card id for a name or Catalog id; "!message" for an error; null to leave it as it is. */
    private static String one(Map<String, Object> reel, String s, String kind) throws IOException {
        if (Cards.ownPicture(reel, s)) return null;
        List<Map<String, Object>> hit = CardNames.named(reel, s);
        if (hit.size() == 1) return Util.str(hit.get(0), Keys.ID);
        if (hit.size() > 1) return "!'" + s + "' is the name of several cards (" + ids(hit) + "): use one of those ids.";
        Map<String, Object> img;
        List<String> same = new ArrayList<>();
        synchronized (Store.LOCK) {
            img = Store.IMAGES.get(s);
            if (img == null) for (Map<String, Object> x : Store.IMAGES.values()) if (Util.str(x, Keys.NAME).strip().equalsIgnoreCase(s.strip()) && !Util.truthy(x, Keys.HIDDEN)) { same.add(Util.str(x, Keys.ID)); img = x; }
        }
        if (same.size() > 1) return "!'" + s + "' is the name of several Catalog pictures (" + String.join(", ", same) + "): use one of those ids.";
        if (img == null) return null;   // unknown: the studio says so
        List<Map<String, Object>> byName = CardNames.named(reel, Util.str(img, Keys.NAME));   // a card of that name: use it, never a second one
        if (byName.size() == 1) return Util.str(byName.get(0), Keys.ID);
        if (byName.size() > 1) return "!The video has several cards called “" + Util.str(img, Keys.NAME) + "” (" + ids(byName) + "): use one of those ids.";
        Response made = AutopilotTools.api("POST", Util.obj(Keys.FROM_IMAGE, Util.str(img, Keys.ID), Keys.KIND, kind), "reels", Util.str(reel, Keys.ID), "images");   // not a card yet: it becomes one
        String id = Util.str(Util.map(made.body()), Keys.ID);
        return made.status() == 200 && !id.isBlank() ? id : "!Could not add “" + Util.str(img, Keys.NAME) + "” as a card of the video: " + AutopilotTools.bad(made);
    }

    private static String ids(List<Map<String, Object>> cards) {
        List<String> l = new ArrayList<>();
        for (Map<String, Object> c : cards) l.add(Util.str(c, Keys.ID));
        return String.join(", ", l);
    }
}
