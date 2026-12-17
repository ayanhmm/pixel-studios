package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Response;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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

    @Override public Response save(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> body) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        Map<String, Object> reel = owner.map();
        List<Object> items = new ArrayList<>(Util.list(reel.get(Keys.IMAGES)));
        String id = Util.str(body, Keys.ID);
        Map<String, Object> x = id.isEmpty() ? null : Story.own(reel, id);
        if (!id.isEmpty() && x == null) return Response.err(404, "No such character or place.");
        if (x == null && items.size() >= Story.MAX) return Response.err(400, "At most " + Story.MAX + " per video.");
        Map<String, Object> was = x == null ? Util.obj() : x;
        // (2026-12-15) Add from catalog: from_image (a Catalog → Images id, with variant?) fills what the card leaves blank
        // (its name, kind and notes) and links its picture; what was typed or already there is never replaced
        String fromImage = Util.str(body, Keys.FROM_IMAGE);
        Map<String, Object> src = fromImage.isEmpty() ? null : Store.IMAGES.get(fromImage);
        String variantWanted = Util.str(body, Keys.VARIANT);
        if (!fromImage.isEmpty()) {
            if (src == null) return Response.err(400, "There's no such picture in your images.");
            String bad = pictureError(src, variantWanted);
            if (bad != null) return Response.err(400, bad);
        }
        String typedName = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : Util.str(was, Keys.NAME);
        String name = typedName.isEmpty() && src != null ? CatalogFill.name(src) : typedName;
        String kind = body.containsKey(Keys.KIND) ? Util.str(body, Keys.KIND) : x != null ? Util.str(x, Keys.KIND) : src != null ? CatalogFill.kind(src) : "character";
        String notes = body.containsKey(Keys.NOTES) ? Util.str(body, Keys.NOTES) : Util.str(was, Keys.NOTES);
        if (notes.isBlank() && src != null) notes = CatalogFill.notes(src);
        String refused = CardValidator.error(name, kind, notes, body);
        if (refused != null) return Response.err(400, refused);
        boolean link = src != null && (x == null || Util.str(x, Keys.IMAGE).isEmpty());   // a card with a picture keeps it
        if (x == null) { x = Util.obj(Keys.ID, Util.newId("s"), Keys.CREATED, Util.stamp(), Keys.IMAGE, ""); items.add(x); }
        x.put(Keys.KIND, kind); x.put(Keys.NAME, name); x.put(Keys.NOTES, notes);
        if (body.containsKey(Keys.GEN)) { if (body.get(Keys.GEN) == null) x.remove(Keys.GEN); else x.put(Keys.GEN, CatalogNeeds.generation().cleanSpec(body.get(Keys.GEN), Util.map(x.get(Keys.GEN)))); }
        reel.put(Keys.IMAGES, items);
        owner.save();
        if (link) {
            Map<String, String> query = new LinkedHashMap<>();
            query.put(Keys.FROM_IMAGE, fromImage);
            if (!variantWanted.isBlank()) query.put(Keys.VARIANT, variantWanted);
            try { return setPicture(videoReel, project, x, query, Util.obj(), null, ""); }
            catch (IOException e) { return Response.err(500, "The card was added, but its picture couldn't be copied: " + e.getMessage()); }
        }
        return Response.ok(Story.out(x));
    }

    /** Why a picture (and its variant, "" = the picture itself) can't be a card's picture; null when it can. */
    private static String pictureError(Map<String, Object> img, String want) {
        Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);
        if (!want.isBlank() && var == null) return "“" + Util.str(img, Keys.NAME) + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".";
        return Files.isRegularFile(Config.ud().resolve(Util.str(var != null ? var : img, Keys.FILE))) ? null : "That picture's file is missing.";
    }

    /** Into Recently deleted: the card, and its own picture (never one of the Catalog's). */
    @Override public Response delete(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        Map<String, Object> reel = owner.map();
        List<Object> items = new ArrayList<>(Util.list(reel.get(Keys.IMAGES)));
        Path pic = Images.owned(Util.str(x, Keys.IMAGE));
        if (pic != null && pic.startsWith(CatalogDao.libraryPictures().toAbsolutePath().normalize())) pic = null;
        Bin.put(Keys.CARD, Util.str(x, Keys.NAME), pic == null ? List.of() : List.of(pic), Util.obj(Keys.OWNER, owner.reel() != null ? "reel" : "project", Keys.OWNER_ID, Util.str(owner.map(), Keys.ID), Keys.CARD, new LinkedHashMap<>(x)));
        items.removeIf(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(x, Keys.ID)));
        reel.put(Keys.IMAGES, items);
        for (Map<String, Object> r : owner.reel() != null ? List.of(owner.reel()) : Story.reelsOf(owner.project()))
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) {   // clips no longer name it
                List<Object> refs = new ArrayList<>(Util.list(c.get(Keys.IMAGE_REFS)));
                boolean changed = refs.remove(Util.str(x, Keys.ID));
                if (changed) c.put(Keys.IMAGE_REFS, refs);
                Map<String, Object> pics = new LinkedHashMap<>(Util.map(c.get(Keys.IMAGES)));   // its Images tab stops naming it
                if (Util.str(pics, Keys.PLACE).equals(Util.str(x, Keys.ID))) { pics.remove(Keys.PLACE); changed = true; }
                for (String k : List.of("characters", "things")) { List<Object> l = new ArrayList<>(Util.list(pics.get(k))); if (l.remove(Util.str(x, Keys.ID))) { changed = true; if (l.isEmpty()) pics.remove(k); else pics.put(k, l); } }
                if (changed) { if (pics.isEmpty()) c.remove(Keys.IMAGES); else c.put(Keys.IMAGES, pics); StoreSaves.saveClip(r, c); }
            }
        owner.save();
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response setPicture(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x,
                                     Map<String, String> query, Map<String, Object> body, Path upload, String filename) throws IOException {
        Story.Owner owner = new Story.Owner(videoReel, project);
        String fromImage = query.getOrDefault(Keys.FROM_IMAGE, Util.str(body, Keys.FROM_IMAGE));
        if (!fromImage.isEmpty()) {   // one of your images (Catalog → Images), copied: …/image?from_image=<id>[&variant=<id or name>]
            Map<String, Object> img = Store.IMAGES.get(fromImage);
            if (img == null) return Response.err(400, "There's no such picture in your images.");
            String want = query.getOrDefault(Keys.VARIANT, Util.str(body, Keys.VARIANT));
            Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);   // (2026-12-03) the card's own variant
            if (!want.isBlank() && var == null) return Response.err(400, "“" + Util.str(img, Keys.NAME) + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".");
            Path src = Config.ud().resolve(var != null ? Util.str(var, Keys.FILE) : Util.str(img, Keys.FILE));
            if (!Files.isRegularFile(src)) return Response.err(400, "That picture's file is missing.");
            if (var != null && !Util.truthy(var, Keys.DEFAULT)) x.put(Keys.VARIANT, Util.str(var, Keys.ID)); else x.remove(Keys.VARIANT);
            x.put(Keys.LIBRARY, fromImage);   // which of your images it is, so a scene's Images tab can offer it
            Story.setPicture(owner, x, src, src.getFileName().toString());
            return Response.ok(Story.out(x));
        }
        x.remove(Keys.LIBRARY);   // a picture of its own: not one of your images
        x.remove(Keys.VARIANT);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture.");
        Story.setPicture(owner, x, upload, filename);
        return Response.ok(Story.out(x));
    }

    @Override public Response awaitPicture(Map<String, Object> videoReel, Map<String, Object> ownProject, Map<String, Object> x, Map<String, Object> body) {
        Story.Owner owner = new Story.Owner(videoReel, ownProject);
        Map<String, Object> reel = owner.map();
        String site = Util.str(body, Keys.SITE);
        if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Response.err(400, "Pick an image site from Connections → Images.");
        x.put(Keys.WAITING, Util.obj(Keys.SITE, site, Keys.SINCE, Util.now()));
        owner.save();
        Map<String, Object> project = owner.project() != null ? owner.project() : Records.project(reel);
        return Response.ok(Util.obj(CatalogKeys.ITEM, Story.out(x), Keys.PROMPT, Story.picturePrompt(reel, project, x)));
    }

    @Override public Response cancelAwait(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        x.remove(Keys.WAITING);
        owner.save();
        return Response.ok(Story.out(x));
    }
}
