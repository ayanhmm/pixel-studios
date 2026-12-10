package pixelstudios;

import pixelstudios.util.U;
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

    // ------------------------------------------------------------ only the video's and its project's own (2026-12-01)
    /** A scene's pictures, background video and background elements must be the video's or its project's own (Ayan:
     *  "an element can only be added to clip if its card is either in project or in video"): a card by its id, or a
     *  Catalog id that one of those cards uses (older scenes name pictures so). */
    static boolean ownPicture(Map<String, Object> reel, String id) { return ownPicture(reel, reel == null ? null : Model.project(reel), id); }
    /** The same, with its project given (an import's check has a stand-in project; code review 2026-12-08 #24). */
    static boolean ownPicture(Map<String, Object> reel, Map<String, Object> project, String id) {
        if (reel == null || id == null || id.isEmpty()) return false;
        if (Story.item(reel, id) != null) return true;
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> c : U.maps(o.get("images"))) if (id.equals(U.str(c, "library"))) return true;
        return false;
    }
    /** A video card of the video or its project by its id, or a Catalog video one of them uses. */
    static boolean ownVideo(Map<String, Object> reel, String id) { return ownVideo(reel, reel == null ? null : Model.project(reel), id); }
    static boolean ownVideo(Map<String, Object> reel, Map<String, Object> project, String id) {
        if (reel == null || id == null || id.isEmpty()) return false;
        if (videoCard(reel, project, id) != null) return true;
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> c : videos(o)) if (id.equals(U.str(c, "video"))) return true;
        return false;
    }
    /** A background element that is one of the video's or project's ready ones (Components → Elements): the same action
     *  and the same picture (the scene's own copy may change its settings and movements). */
    static boolean ownElement(Map<String, Object> reel, Map<String, Object> e) { return ownElement(reel, reel == null ? null : Model.project(reel), e); }
    static boolean ownElement(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> e) {
        if (reel == null) return false;
        String el = TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get("element")), im = U.str(e, "image");
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> x : U.maps(o.get("elements")))
                if (U.str(x, "element").equals(el) && U.str(x, "image").equals(im)) return true;
        return false;
    }

    /** A video card of the video, else of its project. */
    static Map<String, Object> videoCard(Map<String, Object> reel, String id) { return videoCard(reel, Model.project(reel), id); }
    static Map<String, Object> videoCard(Map<String, Object> reel, Map<String, Object> project, String id) {
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project)) {
            if (o == null) continue;
            for (Map<String, Object> c : videos(o)) if (U.str(c, "id").equals(id)) return c;
        }
        return null;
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
        return U.obj("id", U.newId("v"), "name", v == null ? "Video" : U.str(v, "name"), "notes", "", "video", v == null ? "" : videoId, "created", U.stamp());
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
        for (Map<String, Object> p : Store.PROJECTS.values()) if (U.list(p.get("videos")).stream().anyMatch(o -> !(o instanceof Map))) { videos(p); StoreSaves.saveProject(p); }
        for (Map<String, Object> r : Store.REELS.values()) if (U.list(r.get("videos")).stream().anyMatch(o -> !(o instanceof Map))) { videos(r); StoreSaves.saveReel(r); }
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
            Map<String, Object> gone = list.stream().map(U::map).filter(o -> U.str(o, "id").equals(p.get(3))).findFirst().orElse(null);
            if (gone == null) return Api.Resp.err(404, "No such video card.");
            list.remove(gone);
            owner.put("videos", list);
            save(owner, reel);
            // (code review 2026-12-02 #8) kept in Recently deleted, and the scenes that showed it as their background
            // stop naming it (else their next BG save was refused)
            List<Object> usedBy = new ArrayList<>();   // (code review 2026-12-08 #9) which scenes showed it, so restoring it puts it back there
            Map<String, Object> meta = U.obj("owner", reel ? "reel" : "project", "owner_id", p.get(1), "card", new java.util.LinkedHashMap<>(gone), "used_by", usedBy);
            for (Map<String, Object> r : Store.REELS.values()) {
                if (reel ? !U.str(r, "id").equals(p.get(1)) : !U.str(r, "project").equals(p.get(1))) continue;
                if (!reel && videoCard(r, p.get(3)) != null) continue;   // the video has its own card of that id
                for (Map<String, Object> c : U.maps(r.get("clips"))) {
                    Map<String, Object> bg = U.map(c.get("bg"));
                    if (!U.str(bg, "video").equals(p.get(3))) continue;
                    usedBy.add(U.obj("reel", U.str(r, "id"), "clip", U.str(c, "id")));
                    bg = new java.util.LinkedHashMap<>(bg);
                    bg.remove("video");
                    if (bg.isEmpty()) c.remove("bg"); else c.put("bg", bg);
                    StoreSaves.saveClip(r, c);
                }
            }
            String bin = Bin.put("video-card", U.str(gone, "name"), List.of(), meta);
            return Api.Resp.ok(U.obj("ok", true, "bin", bin));   // (code review 2026-12-08 #9) the page's undo restores this item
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
        if (c == null) { c = U.obj("id", U.newId("v"), "video", "", "notes", "", "created", U.stamp()); list.add(c); }
        c.put("name", name);
        if (body.containsKey("notes")) c.put("notes", U.str(body, "notes").strip());
        if (body.containsKey("video")) c.put("video", U.str(body, "video"));
        if (body.containsKey("gen")) { if (body.get("gen") == null) c.remove("gen"); else c.put("gen", Generate.cleanSpec(body.get("gen"), U.map(c.get("gen")))); }
        owner.put("videos", list);
        save(owner, reel);
        return Api.Resp.ok(out(c));
    }

    static void save(Map<String, Object> owner, boolean reel) { if (reel) StoreSaves.saveReel(owner); else StoreSaves.saveProject(owner); }
}
