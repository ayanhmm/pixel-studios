package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.CatalogFill;
import pixelstudios.catalog.api.VideoCardService;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Adding, changing and deleting video cards. */
public final class VideoCardServiceImpl implements VideoCardService {
    @Override public Response save(boolean reel, String ownerId, Map<String, Object> body) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        List<Object> list = new ArrayList<>(Cards.videos(owner));
        String id = Util.str(body, Keys.ID);
        Map<String, Object> c = null;
        for (Object o : list) if (Util.str(Util.map(o), Keys.ID).equals(id)) c = Util.map(o);
        if (!id.isEmpty() && c == null) return Response.err(404, "No such video card.");
        if (c == null && list.size() >= Cards.MAX_VIDEOS) return Response.err(400, "At most " + Cards.MAX_VIDEOS + " videos.");
        // (2026-12-15) Add from catalog: from_video (a Catalog → Videos id) fills what the card leaves blank (its name and
        // notes, from the video's name and description) and links the video when the card has none; typed text stays
        String fromVideo = Util.str(body, CatalogKeys.FROM_VIDEO);
        Map<String, Object> src = fromVideo.isEmpty() ? null : Store.VIDEOS.get(fromVideo);
        if (!fromVideo.isEmpty() && src == null) return Response.err(400, "There's no such video in Catalog → Videos.");
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : c == null ? "" : Util.str(c, Keys.NAME);
        if (name.isEmpty() && src != null) name = CatalogFill.name(src);
        if (name.isEmpty() || name.length() > 60) return Response.err(400, "Give it a name of at most 60 characters.");
        if (Util.str(body, Keys.NOTES).length() > 1000) return Response.err(400, "Notes are at most 1000 characters.");
        if (body.containsKey(Keys.VIDEO) && !Util.str(body, Keys.VIDEO).isEmpty() && !Store.VIDEOS.containsKey(Util.str(body, Keys.VIDEO))) return Response.err(400, "There's no such video in Catalog → Videos.");
        if (body.containsKey(Keys.GEN) && body.get(Keys.GEN) != null) {
            String bad = CatalogNeeds.generation().specError(body.get(Keys.GEN), "video", "");
            if (bad != null) return Response.err(400, bad);
        }
        if (c == null) { c = Util.obj(Keys.ID, Util.newId("v"), Keys.VIDEO, "", Keys.NOTES, "", Keys.CREATED, Util.stamp()); list.add(c); }
        c.put(Keys.NAME, name);
        if (body.containsKey(Keys.NOTES)) c.put(Keys.NOTES, Util.str(body, Keys.NOTES).strip());
        if (body.containsKey(Keys.VIDEO)) c.put(Keys.VIDEO, Util.str(body, Keys.VIDEO));
        if (src != null) {
            if (Util.str(c, Keys.NOTES).isBlank()) c.put(Keys.NOTES, CatalogFill.notes(src));
            if (Util.str(c, Keys.VIDEO).isEmpty()) c.put(Keys.VIDEO, fromVideo);
        }
        if (body.containsKey(Keys.GEN)) { if (body.get(Keys.GEN) == null) c.remove(Keys.GEN); else c.put(Keys.GEN, CatalogNeeds.generation().cleanSpec(body.get(Keys.GEN), Util.map(c.get(Keys.GEN)))); }
        owner.put(Keys.VIDEOS, list);
        Cards.save(owner, reel);
        return Response.ok(Cards.out(c));
    }

    @Override public Response delete(boolean reel, String ownerId, String cardId) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        List<Object> list = new ArrayList<>(Cards.videos(owner));
        Map<String, Object> gone = list.stream().map(Util::map).filter(o -> Util.str(o, Keys.ID).equals(cardId)).findFirst().orElse(null);
        if (gone == null) return Response.err(404, "No such video card.");
        list.remove(gone);
        owner.put(Keys.VIDEOS, list);
        Cards.save(owner, reel);
        // (code review 2026-12-02 #8) kept in Recently deleted, and the scenes that showed it as their background
        // stop naming it (else their next BG save was refused)
        List<Object> usedBy = new ArrayList<>();   // (code review 2026-12-08 #9) which scenes showed it, so restoring it puts it back there
        Map<String, Object> meta = Util.obj(Keys.OWNER, reel ? "reel" : "project", Keys.OWNER_ID, ownerId, Keys.CARD, new java.util.LinkedHashMap<>(gone), Keys.USED_BY, usedBy);
        for (Map<String, Object> r : Store.REELS.values()) {
            if (reel ? !Util.str(r, Keys.ID).equals(ownerId) : !Util.str(r, Keys.PROJECT).equals(ownerId)) continue;
            if (!reel && Cards.videoCard(r, cardId) != null) continue;   // the video has its own card of that id
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) {
                Map<String, Object> bg = Util.map(c.get(Keys.BG));
                if (!Util.str(bg, Keys.VIDEO).equals(cardId)) continue;
                usedBy.add(Util.obj(Keys.REEL, Util.str(r, Keys.ID), Keys.CLIP, Util.str(c, Keys.ID)));
                bg = new java.util.LinkedHashMap<>(bg);
                bg.remove(Keys.VIDEO);
                if (bg.isEmpty()) c.remove(Keys.BG); else c.put(Keys.BG, bg);
                StoreSaves.saveClip(r, c);
            }
        }
        String bin = Bin.put("video-card", Util.str(gone, Keys.NAME), List.of(), meta);
        return Response.ok(Util.obj(Keys.OK, true, CatalogKeys.BIN, bin));   // (code review 2026-12-08 #9) the page's undo restores this item
    }

    @Override public Response unanswered(boolean reel, String ownerId) {
        Map<String, Object> owner = owner(reel, ownerId);
        if (owner == null) return missing(reel);
        Cards.videos(owner);   // an older list of ids is turned into cards whenever it's looked at
        return null;
    }

    private static Map<String, Object> owner(boolean reel, String id) { return reel ? Store.REELS.get(id) : Store.PROJECTS.get(id); }

    private static Response missing(boolean reel) { return Response.err(404, reel ? "Reel not found" : "No such project."); }
}
