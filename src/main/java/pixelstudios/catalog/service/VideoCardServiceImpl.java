package pixelstudios.catalog.service;

import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.api.VideoCardService;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Adding, changing and deleting video cards. */
public final class VideoCardServiceImpl implements VideoCardService {
    @Override public Resp save(boolean reel, String ownerId, Map<String, Object> body) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        List<Object> list = new ArrayList<>(Cards.videos(owner));
        String id = U.str(body, "id");
        Map<String, Object> c = null;
        for (Object o : list) if (U.str(U.map(o), "id").equals(id)) c = U.map(o);
        if (!id.isEmpty() && c == null) return Resp.err(404, "No such video card.");
        if (c == null && list.size() >= Cards.MAX_VIDEOS) return Resp.err(400, "At most " + Cards.MAX_VIDEOS + " videos.");
        String name = body.containsKey("name") ? U.str(body, "name").strip() : c == null ? "" : U.str(c, "name");
        if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give it a name of at most 60 characters.");
        if (U.str(body, "notes").length() > 1000) return Resp.err(400, "Notes are at most 1000 characters.");
        if (body.containsKey("video") && !U.str(body, "video").isEmpty() && !Store.VIDEOS.containsKey(U.str(body, "video"))) return Resp.err(400, "There's no such video in Catalog → Videos.");
        if (body.containsKey("gen") && body.get("gen") != null) {
            String bad = CatalogNeeds.generation.specError(body.get("gen"), "video", "");
            if (bad != null) return Resp.err(400, bad);
        }
        if (c == null) { c = U.obj("id", U.newId("v"), "video", "", "notes", "", "created", U.stamp()); list.add(c); }
        c.put("name", name);
        if (body.containsKey("notes")) c.put("notes", U.str(body, "notes").strip());
        if (body.containsKey("video")) c.put("video", U.str(body, "video"));
        if (body.containsKey("gen")) { if (body.get("gen") == null) c.remove("gen"); else c.put("gen", CatalogNeeds.generation.cleanSpec(body.get("gen"), U.map(c.get("gen")))); }
        owner.put("videos", list);
        Cards.save(owner, reel);
        return Resp.ok(Cards.out(c));
    }

    @Override public Resp delete(boolean reel, String ownerId, String cardId) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        List<Object> list = new ArrayList<>(Cards.videos(owner));
        Map<String, Object> gone = list.stream().map(U::map).filter(o -> U.str(o, "id").equals(cardId)).findFirst().orElse(null);
        if (gone == null) return Resp.err(404, "No such video card.");
        list.remove(gone);
        owner.put("videos", list);
        Cards.save(owner, reel);
        // (code review 2026-12-02 #8) kept in Recently deleted, and the scenes that showed it as their background
        // stop naming it (else their next BG save was refused)
        List<Object> usedBy = new ArrayList<>();   // (code review 2026-12-08 #9) which scenes showed it, so restoring it puts it back there
        Map<String, Object> meta = U.obj("owner", reel ? "reel" : "project", "owner_id", ownerId, "card", new java.util.LinkedHashMap<>(gone), "used_by", usedBy);
        for (Map<String, Object> r : Store.REELS.values()) {
            if (reel ? !U.str(r, "id").equals(ownerId) : !U.str(r, "project").equals(ownerId)) continue;
            if (!reel && Cards.videoCard(r, cardId) != null) continue;   // the video has its own card of that id
            for (Map<String, Object> c : U.maps(r.get("clips"))) {
                Map<String, Object> bg = U.map(c.get("bg"));
                if (!U.str(bg, "video").equals(cardId)) continue;
                usedBy.add(U.obj("reel", U.str(r, "id"), "clip", U.str(c, "id")));
                bg = new java.util.LinkedHashMap<>(bg);
                bg.remove("video");
                if (bg.isEmpty()) c.remove("bg"); else c.put("bg", bg);
                StoreSaves.saveClip(r, c);
            }
        }
        String bin = Bin.put("video-card", U.str(gone, "name"), List.of(), meta);
        return Resp.ok(U.obj("ok", true, "bin", bin));   // (code review 2026-12-08 #9) the page's undo restores this item
    }

    @Override public Resp unanswered(boolean reel, String ownerId) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        Cards.videos(owner);   // an older list of ids is turned into cards whenever it's looked at
        return null;
    }

    private static Map<String, Object> owner(boolean reel, String id) { return reel ? Store.REELS.get(id) : Store.PROJECTS.get(id); }

    private static Resp missing(boolean reel) { return Resp.err(404, reel ? "Reel not found" : "No such project."); }
}
