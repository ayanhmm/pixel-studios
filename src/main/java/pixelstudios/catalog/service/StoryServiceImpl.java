package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pixelstudios.catalog.CatalogFill;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.api.StoryService;
import pixelstudios.catalog.validation.CardValidator;

/** The characters, places and things of a video, or a project's common ones ({@link Story}). */
public final class StoryServiceImpl implements StoryService {
    @Override public Map<String, Object> findProject(String id) {
        return Store.PROJECTS.get(id);
    }

    @Override public Map<String, Object> find(Map<String, Object> videoReel, Map<String, Object> project, String id) {
        return Story.own(new Story.Owner(videoReel, project).map(), id);
    }

    @Override public Resp save(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> body) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        Map<String, Object> reel = owner.map();
        List<Object> items = new ArrayList<>(U.list(reel.get(Keys.IMAGES)));
        String id = U.str(body, Keys.ID);
        Map<String, Object> x = id.isEmpty() ? null : Story.own(reel, id);
        if (!id.isEmpty() && x == null) return Resp.err(404, "No such character or place.");
        if (x == null && items.size() >= Story.MAX) return Resp.err(400, "At most " + Story.MAX + " per video.");
        Map<String, Object> was = x == null ? U.obj() : x;
        // (2026-12-15) Add from catalog: from_image (a Catalog → Images id, with variant?) fills what the card leaves blank
        // (its name, kind and notes) and links its picture; what was typed or already there is never replaced
        String fromImage = U.str(body, Keys.FROM_IMAGE);
        Map<String, Object> src = fromImage.isEmpty() ? null : Store.IMAGES.get(fromImage);
        String variantWanted = U.str(body, Keys.VARIANT);
        if (!fromImage.isEmpty()) {
            if (src == null) return Resp.err(400, "There's no such picture in your images.");
            String bad = pictureError(src, variantWanted);
            if (bad != null) return Resp.err(400, bad);
        }
        String typedName = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : U.str(was, Keys.NAME);
        String name = typedName.isEmpty() && src != null ? CatalogFill.name(src) : typedName;
        String kind = body.containsKey(Keys.KIND) ? U.str(body, Keys.KIND) : x != null ? U.str(x, Keys.KIND) : src != null ? CatalogFill.kind(src) : "character";
        String notes = body.containsKey(Keys.NOTES) ? U.str(body, Keys.NOTES) : U.str(was, Keys.NOTES);
        if (notes.isBlank() && src != null) notes = CatalogFill.notes(src);
        String refused = CardValidator.error(name, kind, notes, body);
        if (refused != null) return Resp.err(400, refused);
        boolean link = src != null && (x == null || U.str(x, Keys.IMAGE).isEmpty());   // a card with a picture keeps it
        if (x == null) { x = U.obj(Keys.ID, U.newId("s"), Keys.CREATED, U.stamp(), Keys.IMAGE, ""); items.add(x); }
        x.put(Keys.KIND, kind); x.put(Keys.NAME, name); x.put(Keys.NOTES, notes);
        if (body.containsKey(Keys.GEN)) { if (body.get(Keys.GEN) == null) x.remove(Keys.GEN); else x.put(Keys.GEN, CatalogNeeds.generation().cleanSpec(body.get(Keys.GEN), U.map(x.get(Keys.GEN)))); }
        reel.put(Keys.IMAGES, items);
        owner.save();
        if (link) {
            Map<String, String> query = new LinkedHashMap<>();
            query.put(Keys.FROM_IMAGE, fromImage);
            if (!variantWanted.isBlank()) query.put(Keys.VARIANT, variantWanted);
            try { return setPicture(videoReel, project, x, query, U.obj(), null, ""); }
            catch (IOException e) { return Resp.err(500, "The card was added, but its picture couldn't be copied: " + e.getMessage()); }
        }
        return Resp.ok(Story.out(x));
    }

    /** Why a picture (and its variant, "" = the picture itself) can't be a card's picture; null when it can. */
    private static String pictureError(Map<String, Object> img, String want) {
        Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);
        if (!want.isBlank() && var == null) return "“" + U.str(img, Keys.NAME) + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".";
        return Files.isRegularFile(Config.ud().resolve(U.str(var != null ? var : img, Keys.FILE))) ? null : "That picture's file is missing.";
    }

    /** Into Recently deleted: the card, and its own picture (never one of the Catalog's). */
    @Override public Resp delete(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        Map<String, Object> reel = owner.map();
        List<Object> items = new ArrayList<>(U.list(reel.get(Keys.IMAGES)));
        Path pic = Images.owned(U.str(x, Keys.IMAGE));
        if (pic != null && pic.startsWith(CatalogDao.libraryPictures().toAbsolutePath().normalize())) pic = null;
        Bin.put(Keys.CARD, U.str(x, Keys.NAME), pic == null ? List.of() : List.of(pic), U.obj(Keys.OWNER, owner.reel() != null ? "reel" : "project", Keys.OWNER_ID, U.str(owner.map(), Keys.ID), Keys.CARD, new LinkedHashMap<>(x)));
        items.removeIf(o -> U.str(U.map(o), Keys.ID).equals(U.str(x, Keys.ID)));
        reel.put(Keys.IMAGES, items);
        for (Map<String, Object> r : owner.reel() != null ? List.of(owner.reel()) : Story.reelsOf(owner.project()))
            for (Map<String, Object> c : U.maps(r.get(Keys.CLIPS))) {   // clips no longer name it
                List<Object> refs = new ArrayList<>(U.list(c.get(Keys.IMAGE_REFS)));
                boolean changed = refs.remove(U.str(x, Keys.ID));
                if (changed) c.put(Keys.IMAGE_REFS, refs);
                Map<String, Object> pics = new LinkedHashMap<>(U.map(c.get(Keys.IMAGES)));   // its Images tab stops naming it
                if (U.str(pics, Keys.PLACE).equals(U.str(x, Keys.ID))) { pics.remove(Keys.PLACE); changed = true; }
                for (String k : List.of("characters", "things")) { List<Object> l = new ArrayList<>(U.list(pics.get(k))); if (l.remove(U.str(x, Keys.ID))) { changed = true; if (l.isEmpty()) pics.remove(k); else pics.put(k, l); } }
                if (changed) { if (pics.isEmpty()) c.remove(Keys.IMAGES); else c.put(Keys.IMAGES, pics); StoreSaves.saveClip(r, c); }
            }
        owner.save();
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp setPicture(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x,
                                     Map<String, String> query, Map<String, Object> body, Path upload, String filename) throws IOException {
        Story.Owner owner = new Story.Owner(videoReel, project);
        String fromImage = query.getOrDefault(Keys.FROM_IMAGE, U.str(body, Keys.FROM_IMAGE));
        if (!fromImage.isEmpty()) {   // one of your images (Catalog → Images), copied: …/image?from_image=<id>[&variant=<id or name>]
            Map<String, Object> img = Store.IMAGES.get(fromImage);
            if (img == null) return Resp.err(400, "There's no such picture in your images.");
            String want = query.getOrDefault(Keys.VARIANT, U.str(body, Keys.VARIANT));
            Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);   // (2026-12-03) the card's own variant
            if (!want.isBlank() && var == null) return Resp.err(400, "“" + U.str(img, Keys.NAME) + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".");
            Path src = Config.ud().resolve(var != null ? U.str(var, Keys.FILE) : U.str(img, Keys.FILE));
            if (!Files.isRegularFile(src)) return Resp.err(400, "That picture's file is missing.");
            if (var != null && !U.truthy(var, Keys.DEFAULT)) x.put(Keys.VARIANT, U.str(var, Keys.ID)); else x.remove(Keys.VARIANT);
            x.put(Keys.LIBRARY, fromImage);   // which of your images it is, so a scene's Images tab can offer it
            Story.setPicture(owner, x, src, src.getFileName().toString());
            return Resp.ok(Story.out(x));
        }
        x.remove(Keys.LIBRARY);   // a picture of its own: not one of your images
        x.remove(Keys.VARIANT);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture.");
        Story.setPicture(owner, x, upload, filename);
        return Resp.ok(Story.out(x));
    }

    @Override public Resp awaitPicture(Map<String, Object> videoReel, Map<String, Object> ownProject, Map<String, Object> x, Map<String, Object> body) {
        Story.Owner owner = new Story.Owner(videoReel, ownProject);
        Map<String, Object> reel = owner.map();
        String site = U.str(body, Keys.SITE);
        if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections → Images.");
        x.put(Keys.WAITING, U.obj(Keys.SITE, site, Keys.SINCE, U.now()));
        owner.save();
        Map<String, Object> project = owner.project() != null ? owner.project() : Records.project(reel);
        return Resp.ok(U.obj(CatalogKeys.ITEM, Story.out(x), Keys.PROMPT, Story.picturePrompt(reel, project, x)));
    }

    @Override public Resp cancelAwait(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        x.remove(Keys.WAITING);
        owner.save();
        return Resp.ok(Story.out(x));
    }
}
