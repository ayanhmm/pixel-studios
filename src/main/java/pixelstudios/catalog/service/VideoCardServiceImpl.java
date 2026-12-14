package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.CatalogFill;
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
        String id = U.str(body, Keys.ID);
        Map<String, Object> c = null;
        for (Object o : list) if (U.str(U.map(o), Keys.ID).equals(id)) c = U.map(o);
        if (!id.isEmpty() && c == null) return Resp.err(404, "No such video card.");
        if (c == null && list.size() >= Cards.MAX_VIDEOS) return Resp.err(400, "At most " + Cards.MAX_VIDEOS + " videos.");
        // (2026-12-15) Add from catalog: from_video (a Catalog → Videos id) fills what the card leaves blank (its name and
        // notes, from the video's name and description) and links the video when the card has none; typed text stays
        String fromVideo = U.str(body, CatalogKeys.FROM_VIDEO);
        Map<String, Object> src = fromVideo.isEmpty() ? null : Store.VIDEOS.get(fromVideo);
        if (!fromVideo.isEmpty() && src == null) return Resp.err(400, "There's no such video in Catalog → Videos.");
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : c == null ? "" : U.str(c, Keys.NAME);
        if (name.isEmpty() && src != null) name = CatalogFill.name(src);
        if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give it a name of at most 60 characters.");
        if (U.str(body, Keys.NOTES).length() > 1000) return Resp.err(400, "Notes are at most 1000 characters.");
        if (body.containsKey(Keys.VIDEO) && !U.str(body, Keys.VIDEO).isEmpty() && !Store.VIDEOS.containsKey(U.str(body, Keys.VIDEO))) return Resp.err(400, "There's no such video in Catalog → Videos.");
        if (body.containsKey(Keys.GEN) && body.get(Keys.GEN) != null) {
            String bad = CatalogNeeds.generation().specError(body.get(Keys.GEN), "video", "");
            if (bad != null) return Resp.err(400, bad);
        }
        if (c == null) { c = U.obj(Keys.ID, U.newId("v"), Keys.VIDEO, "", Keys.NOTES, "", Keys.CREATED, U.stamp()); list.add(c); }
        c.put(Keys.NAME, name);
        if (body.containsKey(Keys.NOTES)) c.put(Keys.NOTES, U.str(body, Keys.NOTES).strip());
        if (body.containsKey(Keys.VIDEO)) c.put(Keys.VIDEO, U.str(body, Keys.VIDEO));
        if (src != null) {
            if (U.str(c, Keys.NOTES).isBlank()) c.put(Keys.NOTES, CatalogFill.notes(src));
            if (U.str(c, Keys.VIDEO).isEmpty()) c.put(Keys.VIDEO, fromVideo);
        }
        if (body.containsKey(Keys.GEN)) { if (body.get(Keys.GEN) == null) c.remove(Keys.GEN); else c.put(Keys.GEN, CatalogNeeds.generation().cleanSpec(body.get(Keys.GEN), U.map(c.get(Keys.GEN)))); }
        owner.put(Keys.VIDEOS, list);
        Cards.save(owner, reel);
        return Resp.ok(Cards.out(c));
    }

    @Override public Resp delete(boolean reel, String ownerId, String cardId) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        List<Object> list = new ArrayList<>(Cards.videos(owner));
        Map<String, Object> gone = list.stream().map(U::map).filter(o -> U.str(o, Keys.ID).equals(cardId)).findFirst().orElse(null);
        if (gone == null) return Resp.err(404, "No such video card.");
        list.remove(gone);
        owner.put(Keys.VIDEOS, list);
        Cards.save(owner, reel);
        // (code review 2026-12-02 #8) kept in Recently deleted, and the scenes that showed it as their background
        // stop naming it (else their next BG save was refused)
        List<Object> usedBy = new ArrayList<>();   // (code review 2026-12-08 #9) which scenes showed it, so restoring it puts it back there
        Map<String, Object> meta = U.obj(Keys.OWNER, reel ? "reel" : "project", Keys.OWNER_ID, ownerId, Keys.CARD, new java.util.LinkedHashMap<>(gone), Keys.USED_BY, usedBy);
        for (Map<String, Object> r : Store.REELS.values()) {
            if (reel ? !U.str(r, Keys.ID).equals(ownerId) : !U.str(r, Keys.PROJECT).equals(ownerId)) continue;
            if (!reel && Cards.videoCard(r, cardId) != null) continue;   // the video has its own card of that id
            for (Map<String, Object> c : U.maps(r.get(Keys.CLIPS))) {
                Map<String, Object> bg = U.map(c.get(Keys.BG));
                if (!U.str(bg, Keys.VIDEO).equals(cardId)) continue;
                usedBy.add(U.obj(Keys.REEL, U.str(r, Keys.ID), Keys.CLIP, U.str(c, Keys.ID)));
                bg = new java.util.LinkedHashMap<>(bg);
                bg.remove(Keys.VIDEO);
                if (bg.isEmpty()) c.remove(Keys.BG); else c.put(Keys.BG, bg);
                StoreSaves.saveClip(r, c);
            }
        }
        String bin = Bin.put("video-card", U.str(gone, Keys.NAME), List.of(), meta);
        return Resp.ok(U.obj(Keys.OK, true, CatalogKeys.BIN, bin));   // (code review 2026-12-08 #9) the page's undo restores this item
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
