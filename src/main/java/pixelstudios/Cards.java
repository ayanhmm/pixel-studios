package pixelstudios;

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
 * by a card's id, or (older) by a Catalog id; {@link #picture} and {@link #videoOf} resolve either.
 */
final class Cards {
    private Cards() {}

    static final int MAX_VIDEOS = 40;

    // ------------------------------------------------------------ resolving what a scene names
    /** A scene's picture by a card's id (the video's or its project's) or a Catalog id: {name, file (in user-data, or
     *  "" when the card has no picture yet), card?: true}; null when it's neither. */
    static Map<String, Object> picture(Map<String, Object> reel, String id) {
        Map<String, Object> card = reel == null ? null : Story.item(reel, id);
        if (card != null) return U.obj("name", U.str(card, "name"), "file", U.str(card, "image"), "card", true, "kind", U.str(card, "kind"));
        Map<String, Object> img = Store.IMAGES.get(id);
        return img == null ? null : U.obj("name", U.str(img, "name"), "file", U.str(img, "file"));
    }

    /** A video card of the video, else of its project. */
    static Map<String, Object> videoCard(Map<String, Object> reel, String id) {
        for (Map<String, Object> o : java.util.Arrays.asList(reel, Model.project(reel))) {
            if (o == null) continue;
            for (Map<String, Object> c : videos(o)) if (U.str(c, "id").equals(id)) return c;
        }
        return null;
    }

    /** The Catalog video a scene's background names (a card's id, or a Catalog id); "" when none yet. */
    static String videoOf(Map<String, Object> reel, String id) {
        Map<String, Object> c = reel == null ? null : videoCard(reel, id);
        if (c != null) return U.str(c, "video");
        return Store.VIDEOS.containsKey(id) ? id : "";
    }

    // ------------------------------------------------------------ video cards
    /** A project's or video's video cards (an older list of Catalog ids turned into cards, kept so). */
    static List<Map<String, Object>> videos(Map<String, Object> owner) {
        List<Object> raw = U.list(owner.get("videos"));
        boolean old = raw.stream().anyMatch(o -> !(o instanceof Map));
        if (!old) return U.maps(raw);
        List<Object> out = new ArrayList<>();
        for (Object o : raw) out.add(o instanceof Map ? o : card(String.valueOf(o)));
        owner.put("videos", out);
        return U.maps(out);
    }

    static Map<String, Object> card(String videoId) {
        Map<String, Object> v = Store.VIDEOS.get(videoId);
        return U.obj("id", "v-" + U.hex(3), "name", v == null ? "Video" : U.str(v, "name"), "notes", "", "video", v == null ? "" : videoId, "created", U.stamp());
    }

    /** A project or video as shown: each card with generate settings says whether it still needs making (gen_due). */
    static Map<String, Object> decorate(Map<String, Object> owner) {
        Map<String, Object> o = new LinkedHashMap<>(owner);
        List<Object> imgs = new ArrayList<>(), vids = new ArrayList<>();
        for (Map<String, Object> x : U.maps(owner.get("images"))) imgs.add(Story.out(x));
        for (Map<String, Object> x : videos(owner)) vids.add(out(x));
        if (owner.containsKey("images")) o.put("images", imgs);
        if (owner.containsKey("videos")) o.put("videos", vids);
        return o;
    }

    static Map<String, Object> out(Map<String, Object> c) {
        Map<String, Object> o = new LinkedHashMap<>(c);
        if (c.get("gen") instanceof Map) o.put("gen_due", Generate.cardDue(c, "video"));
        return o;
    }

    /** Turns every project's and video's older list of Catalog ids into cards, once (on start). Under the lock. */
    static void migrate() {
        for (Map<String, Object> p : Store.PROJECTS.values()) if (U.list(p.get("videos")).stream().anyMatch(o -> !(o instanceof Map))) { videos(p); Store.saveProject(p); }
        for (Map<String, Object> r : Store.REELS.values()) if (U.list(r.get("videos")).stream().anyMatch(o -> !(o instanceof Map))) { videos(r); Store.saveReel(r); }
    }

    /** /reels/<rid>/videos… and /projects/<pid>/videos… (cards). Under the lock. */
    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() < 3 || p.size() > 4 || !p.get(2).equals("videos") || !List.of("reels", "projects").contains(p.get(0))) return null;
        if (p.size() == 4 && !q.method().equals("DELETE")) return null;
        boolean reel = p.get(0).equals("reels");
        Map<String, Object> owner = reel ? Store.REELS.get(p.get(1)) : Store.PROJECTS.get(p.get(1));
        if (owner == null) return Api.Resp.err(404, reel ? "Reel not found" : "No such project.");
        List<Object> list = new ArrayList<>(videos(owner));
        Map<String, Object> body = q.body();
        if (p.size() == 4) {
            if (!list.removeIf(o -> U.str(U.map(o), "id").equals(p.get(3)))) return Api.Resp.err(404, "No such video card.");
            owner.put("videos", list);
            save(owner, reel);
            return Api.Resp.ok(U.obj("ok", true));
        }
        if (!q.method().equals("POST")) return null;
        String id = U.str(body, "id");
        Map<String, Object> c = null;
        for (Object o : list) if (U.str(U.map(o), "id").equals(id)) c = U.map(o);
        if (!id.isEmpty() && c == null) return Api.Resp.err(404, "No such video card.");
        if (c == null && list.size() >= MAX_VIDEOS) return Api.Resp.err(400, "At most " + MAX_VIDEOS + " videos.");
        String name = body.containsKey("name") ? U.str(body, "name").strip() : c == null ? "" : U.str(c, "name");
        if (name.isEmpty() || name.length() > 60) return Api.Resp.err(400, "Give it a name of at most 60 characters.");
        if (U.str(body, "notes").length() > 1000) return Api.Resp.err(400, "Notes are at most 1000 characters.");
        if (body.containsKey("video") && !U.str(body, "video").isEmpty() && !Store.VIDEOS.containsKey(U.str(body, "video"))) return Api.Resp.err(400, "There's no such video in Catalog → Videos.");
        if (body.containsKey("gen") && body.get("gen") != null) {
            String bad = Generate.specError(body.get("gen"), "video", "");
            if (bad != null) return Api.Resp.err(400, bad);
        }
        if (c == null) { c = U.obj("id", "v-" + U.hex(3), "video", "", "notes", "", "created", U.stamp()); list.add(c); }
        c.put("name", name);
        if (body.containsKey("notes")) c.put("notes", U.str(body, "notes").strip());
        if (body.containsKey("video")) c.put("video", U.str(body, "video"));
        if (body.containsKey("gen")) { if (body.get("gen") == null) c.remove("gen"); else c.put("gen", Generate.cleanSpec(body.get("gen"), U.map(c.get("gen")))); }
        owner.put("videos", list);
        save(owner, reel);
        return Api.Resp.ok(out(c));
    }

    static void save(Map<String, Object> owner, boolean reel) { if (reel) Store.saveReel(owner); else Store.saveProject(owner); }
}
