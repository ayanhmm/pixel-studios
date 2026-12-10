package pixelstudios.catalog;

import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Cards;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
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

/**
 * A video marked as a <b>story</b> (reel.story = true) keeps its characters, places and things in reel.story_items:
 * [{id, kind: character | place | thing, name, notes, image?, waiting?: {site, since}}], with pictures in the video's
 * own folder (reels/&lt;video&gt;/story/). A picture can be uploaded, or made on an image site from Connections: the item
 * then waits, and the downloads watcher gives it the next picture downloaded from that site.
 * Each clip may name the items in it (clip.story_refs); their descriptions are added to its prompt, for continuity.
 * A <b>project</b> can keep common ones too (project.story_items, pictures in user-data/media/images/story/&lt;project&gt;/):
 * every story video in it can use them as well as its own.
 */
public final class Story {
    private Story() {}

    public static final List<String> KINDS = List.of("character", "place", "thing");
    public static final int MAX = 40;

    /** Whose items: a video's own (reel) or a project's common ones (project). */
    public record Owner(Map<String, Object> reel, Map<String, Object> project) {
        Map<String, Object> map() { return reel != null ? reel : project; }
        public Path dir() { return reel != null ? VideoDao.dir(reel).resolve("images") : CatalogDao.picturesDir().resolve("project-images").resolve(U.str(project, "id")); }
        void save() { if (reel != null) StoreSaves.saveReel(reel); else StoreSaves.saveProject(project); }
    }

    static Path dir(Map<String, Object> reel) { return VideoDao.dir(reel).resolve("images"); }

    static Map<String, Object> own(Map<String, Object> owner, String id) {
        for (Map<String, Object> x : U.maps(owner.get("images"))) if (U.str(x, "id").equals(id)) return x;
        return null;
    }

    /** One of the video's own items, else one of its project's common ones. */
    public static Map<String, Object> item(Map<String, Object> reel, String id) {
        Map<String, Object> x = own(reel, id);
        return x != null ? x : own(Records.project(reel), id);
    }

    /** The cards a scene names in its Images and BG tabs (place, characters, things), and any older image_refs. */
    static List<Object> cardIds(Map<String, Object> clip) {
        Map<String, Object> pics = U.map(clip.get("images"));
        List<Object> ids = new ArrayList<>();
        if (U.truthy(pics, "place")) ids.add(U.str(pics, "place"));
        for (String k : List.of("characters", "things")) for (Object o : U.list(pics.get(k))) ids.add(String.valueOf(o));
        for (Object o : U.list(clip.get("image_refs"))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
        return ids;
    }

    /** "In this scene" (image_refs, the Idea tab's ticks) is part of the Images tab since 2026-11-29: each ticked card goes
     *  into the scene's own pictures (a place when it has none; characters and things added to the ones it has, up to
     *  Templates.MAX_CHARS and MAX_THINGS: code review 2026-12-02 #20b, they used to stop at 3 and 10 and be ignored when
     *  the scene had any), and image_refs goes. Still accepted from scripts, the API and imports. True when it changed. */
    public static boolean refsToImages(Map<String, Object> reel, Map<String, Object> clip) {
        if (!clip.containsKey("image_refs")) return false;
        List<Object> refs = U.list(clip.remove("image_refs"));
        Map<String, Object> pics = new LinkedHashMap<>(U.map(clip.get("images")));
        boolean hadPlace = U.truthy(pics, "place");
        List<Object> chars = new ArrayList<>(U.list(pics.get("characters"))), things = new ArrayList<>(U.list(pics.get("things")));
        for (Object o : refs) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String id = U.str(x, "id");
            switch (U.str(x, "kind")) {
                case "place" -> { if (!hadPlace && !U.truthy(pics, "place")) pics.put("place", id); }
                case "thing" -> { if (!things.contains(id) && things.size() < Cards.MAX_THINGS) things.add(id); }
                default -> { if (!chars.contains(id) && chars.size() < Cards.MAX_CHARS) chars.add(id); }
            }
        }
        if (!chars.isEmpty()) pics.put("characters", chars);
        if (!things.isEmpty()) pics.put("things", things);
        if (pics.isEmpty()) clip.remove("images"); else clip.put("images", pics);
        return true;
    }

    /** Every video's clips: their image_refs into their Images (once, on start). */
    public static void refsToImagesAll() {
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : U.maps(r.get("clips"))) if (refsToImages(r, c)) StoreSaves.saveClip(r, c);
    }

    /** What's added to a clip's prompt (for a video site): the cards it names, "Keep these consistent: Mira (character):
     *  red scarf, …; The harbour (place): …". */
    public static String promptAddition(Map<String, Object> reel, Map<String, Object> clip) {
        List<String> bits = new ArrayList<>();
        for (Object o : cardIds(clip)) {
            Map<String, Object> x = item(reel, String.valueOf(o));
            if (x == null) continue;
            String notes = U.str(x, "notes").strip().replaceAll("\\s+", " ");
            bits.add(U.str(x, "name") + " (" + U.str(x, "kind") + ")" + (notes.isEmpty() ? "" : ": " + notes));
        }
        return bits.isEmpty() ? "" : "Keep these consistent: " + String.join("; ", bits);
    }

    /** The image-site prompt for an item's picture. */
    static String picturePrompt(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> x) {
        String what = switch (U.str(x, "kind")) {
            case "place" -> "Establishing shot of a place, no people";
            case "thing" -> "Product-style picture of one object, plain background";
            default -> "Character reference sheet: full body, front and side view, plain light background";
        };
        String style = U.str(project, "prompt_suffix").strip();
        return what + ". " + U.str(x, "name") + (U.str(x, "notes").isBlank() ? "" : ": " + U.str(x, "notes").strip()) + "." + (style.isEmpty() ? "" : " Style: " + style + ".");
    }

    /** reels/&lt;rid&gt;/story…: POST story {id?, kind, name, notes}; DELETE story/&lt;sid&gt;; POST story/&lt;sid&gt;/image (raw);
     *  POST story/&lt;sid&gt;/await {site}; POST story/&lt;sid&gt;/cancel. */
    public static Resp route(Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        return route(q, new Owner(reel, null), sub);
    }

    /** projects/&lt;pid&gt;/story…: the same, for the project's common characters, places and things. */
    public static Resp projectRoute(Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.size() < 3 || !parts.get(0).equals("projects") || !List.of("images", "story").contains(parts.get(2))) return null;   // story: the older name
        Map<String, Object> p = Store.PROJECTS.get(parts.get(1));
        if (p == null) return Resp.err(404, "No such project.");
        return route(q, new Owner(null, p), parts.subList(2, parts.size()));
    }

    static Resp route(Req q, Owner owner, List<String> sub) throws IOException {
        if (sub.isEmpty() || !List.of("images", "story").contains(sub.get(0))) return null;   // story: the older name
        Map<String, Object> body = q.body(), reel = owner.map();
        List<Object> items = new ArrayList<>(U.list(reel.get("images")));
        if (sub.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            Map<String, Object> x = id.isEmpty() ? null : own(reel, id);
            if (!id.isEmpty() && x == null) return Resp.err(404, "No such character or place.");
            if (x == null && items.size() >= MAX) return Resp.err(400, "At most " + MAX + " per video.");
            Map<String, Object> was = x == null ? U.obj() : x;
            String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(was, "name");
            if (name.isEmpty()) return Resp.err(400, "Give it a name.");
            if (name.length() > 60) return Resp.err(400, "Names are at most 60 characters.");
            String kind = body.containsKey("kind") ? U.str(body, "kind") : x == null ? "character" : U.str(x, "kind");
            if (!KINDS.contains(kind)) return Resp.err(400, "kind must be one of " + KINDS + ".");
            String notes = body.containsKey("notes") ? U.str(body, "notes") : U.str(was, "notes");
            if (notes.length() > 1000) return Resp.err(400, "Notes are at most 1000 characters.");
            if (body.containsKey("gen") && body.get("gen") != null) {   // its picture got from a prompt (Generate)
                String bad = CatalogNeeds.generation.specError(body.get("gen"), "image", kind);
                if (bad != null) return Resp.err(400, bad);
            }
            if (x == null) { x = U.obj("id", U.newId("s"), "created", U.stamp(), "image", ""); items.add(x); }
            x.put("kind", kind); x.put("name", name); x.put("notes", notes);
            if (body.containsKey("gen")) { if (body.get("gen") == null) x.remove("gen"); else x.put("gen", CatalogNeeds.generation.cleanSpec(body.get("gen"), U.map(x.get("gen")))); }
            reel.put("images", items);
            owner.save();
            return Resp.ok(out(x));
        }
        if (sub.size() < 2) return null;
        Map<String, Object> x = own(reel, sub.get(1));
        if (x == null) return Resp.err(404, "No such character or place.");
        String action = sub.size() > 2 ? sub.get(2) : "";
        if (action.isEmpty() && q.method().equals("DELETE")) {   // into Recently deleted: the card, and its own picture (never one of the Catalog's)
            Path pic = Images.owned(U.str(x, "image"));
            if (pic != null && pic.startsWith(CatalogDao.libraryPictures().toAbsolutePath().normalize())) pic = null;
            Bin.put("card", U.str(x, "name"), pic == null ? List.of() : List.of(pic), U.obj("owner", owner.reel() != null ? "reel" : "project", "owner_id", U.str(owner.map(), "id"), "card", new LinkedHashMap<>(x)));
            items.removeIf(o -> U.str(U.map(o), "id").equals(U.str(x, "id")));
            reel.put("images", items);
            for (Map<String, Object> r : owner.reel() != null ? List.of(owner.reel()) : reelsOf(owner.project()))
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
        if (action.equals("image") && q.method().equals("POST")) {
            String fromImage = q.query().getOrDefault("from_image", U.str(body, "from_image"));
            if (!fromImage.isEmpty()) {   // one of your images (Catalog → Images), copied: …/image?from_image=<id>[&variant=<id or name>]
                Map<String, Object> img = Store.IMAGES.get(fromImage);
                if (img == null) return Resp.err(400, "There's no such picture in your images.");
                String want = q.query().getOrDefault("variant", U.str(body, "variant"));
                Map<String, Object> var = want.isBlank() ? null : Variants.find(img, want);   // (2026-12-03) the card's own variant
                if (!want.isBlank() && var == null) return Resp.err(400, "“" + U.str(img, "name") + "” has no variant '" + want + "'" + Variants.variantsHint(img) + ".");
                Path src = Config.UD.resolve(var != null ? U.str(var, "file") : U.str(img, "file"));
                if (!Files.isRegularFile(src)) return Resp.err(400, "That picture's file is missing.");
                if (var != null && !U.truthy(var, "default")) x.put("variant", U.str(var, "id")); else x.remove("variant");
                x.put("library", fromImage);   // which of your images it is, so a scene's Images tab can offer it
                setPicture(owner, x, src, src.getFileName().toString());
                return Resp.ok(out(x));
            }
            x.remove("library");   // a picture of its own: not one of your images
            x.remove("variant");
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture.");
            setPicture(owner, x, q.upload(), q.filename());
            return Resp.ok(out(x));
        }
        if (action.equals("await") && q.method().equals("POST")) {
            String site = U.str(body, "site");
            if (!"images".equals(Config.siteKind(SiteData.allSites().get(site)))) return Resp.err(400, "Pick an image site from Connections → Images.");
            x.put("waiting", U.obj("site", site, "since", U.now()));
            owner.save();
            Map<String, Object> project = owner.project() != null ? owner.project() : Records.project(reel);
            return Resp.ok(U.obj("item", out(x), "prompt", picturePrompt(reel, project, x)));
        }
        if (action.equals("cancel") && q.method().equals("POST")) {
            x.remove("waiting");
            owner.save();
            return Resp.ok(out(x));
        }
        return null;
    }

    static List<Map<String, Object>> reelsOf(Map<String, Object> project) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : Store.REELS.values()) if (U.str(r, "project").equals(U.str(project, "id"))) out.add(r);
        return out;
    }

    /** A new picture for an item (uploaded or picked up from downloads); the old one is deleted. */
    public static void setPicture(Owner owner, Map<String, Object> x, Path src, String filename) throws IOException {
        String saved = Images.saveTo(owner.dir(), src, filename, U.str(x, "name"), 1600);
        Images.toBin(U.str(x, "image"), "Old picture of “" + U.str(x, "name") + "”");   // (2026-12-02) into Recently deleted
        x.put("image", saved);
        x.remove("waiting");
        owner.save();
    }

    public static Map<String, Object> out(Map<String, Object> x) {
        Map<String, Object> o = new LinkedHashMap<>(x);
        o.put("file", U.truthy(x, "image") ? "user-data/" + U.str(x, "image") : "");
        if (x.get("gen") instanceof Map) o.put("gen_due", CatalogNeeds.generation.cardDue(x, "image"));
        return o;
    }

    static boolean exists(Path p) { return p != null && Files.isRegularFile(p); }
}
