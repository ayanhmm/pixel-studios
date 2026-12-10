package pixelstudios.catalog.service;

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
        List<Object> items = new ArrayList<>(U.list(reel.get("images")));
        String id = U.str(body, "id");
        Map<String, Object> x = id.isEmpty() ? null : Story.own(reel, id);
        if (!id.isEmpty() && x == null) return Resp.err(404, "No such character or place.");
        if (x == null && items.size() >= Story.MAX) return Resp.err(400, "At most " + Story.MAX + " per video.");
        Map<String, Object> was = x == null ? U.obj() : x;
        String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(was, "name");
        String kind = body.containsKey("kind") ? U.str(body, "kind") : x == null ? "character" : U.str(x, "kind");
        String notes = body.containsKey("notes") ? U.str(body, "notes") : U.str(was, "notes");
        String refused = CardValidator.error(name, kind, notes, body);
        if (refused != null) return Resp.err(400, refused);
        if (x == null) { x = U.obj("id", U.newId("s"), "created", U.stamp(), "image", ""); items.add(x); }
        x.put("kind", kind); x.put("name", name); x.put("notes", notes);
        if (body.containsKey("gen")) { if (body.get("gen") == null) x.remove("gen"); else x.put("gen", CatalogNeeds.generation.cleanSpec(body.get("gen"), U.map(x.get("gen")))); }
        reel.put("images", items);
        owner.save();
        return Resp.ok(Story.out(x));
    }

    /** Into Recently deleted: the card, and its own picture (never one of the Catalog's). */
    @Override public Resp delete(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        Map<String, Object> reel = owner.map();
        List<Object> items = new ArrayList<>(U.list(reel.get("images")));
        Path pic = Images.owned(U.str(x, "image"));
        if (pic != null && pic.startsWith(CatalogDao.libraryPictures().toAbsolutePath().normalize())) pic = null;
        Bin.put("card", U.str(x, "name"), pic == null ? List.of() : List.of(pic), U.obj("owner", owner.reel() != null ? "reel" : "project", "owner_id", U.str(owner.map(), "id"), "card", new LinkedHashMap<>(x)));
        items.removeIf(o -> U.str(U.map(o), "id").equals(U.str(x, "id")));
        reel.put("images", items);
        for (Map<String, Object> r : owner.reel() != null ? List.of(owner.reel()) : Story.reelsOf(owner.project()))
            for (Map<String, Object> c : U.maps(r.get("clips"))) {   // clips no longer name it
                List<Object> refs = new ArrayList<>(U.list(c.get("image_refs")));
                boolean changed = refs.remove(U.str(x, "id"));
                if (changed) c.put("image_refs", refs);
                Map<String, Object> pics = new LinkedHashMap<>(U.map(c.get("images")));   // its Images tab stops naming it
                if (U.str(pics, "place").equals(U.str(x, "id"))) { pics.remove("place"); changed = true; }
                for (String k : List.of("characters", "things")) { List<Object> l = new ArrayList<>(U.list(pics.get(k))); if (l.remove(U.str(x, "id"))) { changed = true; if (l.isEmpty()) pics.remove(k); else pics.put(k, l); } }
                if (changed) { if (pics.isEmpty()) c.remove("images"); else c.put("images", pics); StoreSaves.saveClip(r, c); }
            }
        owner.save();
        return Resp.ok(U.obj("ok", true));
    }

    @Override public Resp setPicture(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x,
                                     Map<String, String> query, Map<String, Object> body, Path upload, String filename) throws IOException {
        Story.Owner owner = new Story.Owner(videoReel, project);
        String fromImage = query.getOrDefault("from_image", U.str(body, "from_image"));
        if (!fromImage.isEmpty()) {   // one of your images (Catalog → Images), copied: …/image?from_image=<id>[&variant=<id or name>]
            Map<String, Object> img = Store.IMAGES.get(fromImage);
            if (img == null) return Resp.err(400, "There's no such picture in your images.");
            String want = query.getOrDefault("variant", U.str(body, "variant"));
            Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);   // (2026-12-03) the card's own variant
            if (!want.isBlank() && var == null) return Resp.err(400, "“" + U.str(img, "name") + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".");
            Path src = Config.UD.resolve(var != null ? U.str(var, "file") : U.str(img, "file"));
            if (!Files.isRegularFile(src)) return Resp.err(400, "That picture's file is missing.");
            if (var != null && !U.truthy(var, "default")) x.put("variant", U.str(var, "id")); else x.remove("variant");
            x.put("library", fromImage);   // which of your images it is, so a scene's Images tab can offer it
            Story.setPicture(owner, x, src, src.getFileName().toString());
            return Resp.ok(Story.out(x));
        }
        x.remove("library");   // a picture of its own: not one of your images
        x.remove("variant");
        if (upload == null || !Images.EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture.");
        Story.setPicture(owner, x, upload, filename);
        return Resp.ok(Story.out(x));
    }

    @Override public Resp awaitPicture(Map<String, Object> videoReel, Map<String, Object> ownProject, Map<String, Object> x, Map<String, Object> body) {
        Story.Owner owner = new Story.Owner(videoReel, ownProject);
        Map<String, Object> reel = owner.map();
        String site = U.str(body, "site");
        if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections → Images.");
        x.put("waiting", U.obj("site", site, "since", U.now()));
        owner.save();
        Map<String, Object> project = owner.project() != null ? owner.project() : Records.project(reel);
        return Resp.ok(U.obj("item", Story.out(x), "prompt", Story.picturePrompt(reel, project, x)));
    }

    @Override public Resp cancelAwait(Map<String, Object> videoReel, Map<String, Object> project, Map<String, Object> x) {
        Story.Owner owner = new Story.Owner(videoReel, project);
        x.remove("waiting");
        owner.save();
        return Resp.ok(Story.out(x));
    }
}
