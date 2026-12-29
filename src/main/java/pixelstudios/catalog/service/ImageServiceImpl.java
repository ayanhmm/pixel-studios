package pixelstudios.catalog.service;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.Unlink;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.ImageService;
import pixelstudios.catalog.validation.PastedPictureValidator;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Pictures added to the Catalog (a file, or SVG code) and deleted from it. */
public final class ImageServiceImpl implements ImageService {
    @Override public Response upload(Path upload, String filename, Map<String, String> query) throws IOException {
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture.");
        String title = query.getOrDefault(Keys.NAME, "").strip();
        if (title.isEmpty()) title = Util.stem(Path.of(filename).getFileName().toString());
        List<Object> tags = MediaDetails.tags(query.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        String badDetails = MediaDetails.editError(MediaDetails.sentWith(query));
        if (badDetails != null) return Response.err(400, badDetails);
        String saved;
        try { saved = Images.save(upload, filename, "library", title, 2048); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        return Response.ok(Library.imageOut(add(title, saved, "upload", tags, query)));
    }

    @Override public Response addCode(Map<String, Object> body) throws IOException {
        String title = Util.str(body, Keys.NAME).strip();
        String bad = PastedPictureValidator.nameError(title);
        if (bad != null) return Response.err(400, bad);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        bad = MediaDetails.editError(MediaDetails.sentWith(body));
        if (bad != null) return Response.err(400, bad);
        String saved;
        try { saved = Images.saveSvg(CatalogDao.libraryPictures(), Util.str(body, Keys.SVG), title); }
        catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        return Response.ok(Library.imageOut(add(title, saved, "code", tags, body)));
    }

    private static Map<String, Object> add(String title, String saved, String source, List<Object> tags, Map<String, ?> sent) throws IOException {
        Map<String, Object> e = MediaStore.addImage(title, saved, source, tags), details = MediaDetails.sentWith(sent);
        if (details.isEmpty()) return e;
        MediaDetails.applyEdit(e, details, false);
        MediaStore.saveImageAndIndex(e);
        return e;
    }

    @Override public Response delete(String id, boolean force) throws IOException {
        Map<String, Object> e = Store.IMAGES.get(id);
        if (e == null) return missing();
        List<String> users = MediaStore.usesOf(Util.str(e, Keys.ID), Util.str(e, Keys.ID), false);   // (code review 2026-12-08 #10)
        for (Map<String, Object> v : Variants.list(e)) for (String u : MediaStore.usesOf(Util.str(v, Keys.ID), Util.str(e, Keys.ID), false)) if (!users.contains(u)) users.add(u);
        if (!users.isEmpty() && !force) return Response.err(409, MediaStore.inUseAsk(users, "picture"));   // (2026-12-24, owner) warn, and on "delete anyway" take it off them
        if (!users.isEmpty()) {
            Unlink.everywhere(Util.str(e, Keys.ID), Util.str(e, Keys.ID));
            for (Map<String, Object> v : Variants.list(e)) Unlink.everywhere(Util.str(v, Keys.ID), Util.str(e, Keys.ID));
        }
        List<Path> files = new ArrayList<>(Arrays.asList(Images.picture(Util.str(e, Keys.FILE)), SavedAnimations.owned(Util.str(e, Keys.LOTTIE))));
        for (Map<String, Object> v : Variants.list(e)) { files.add(Images.picture(Util.str(v, Keys.FILE))); files.add(Bin.ud(Util.str(v, Keys.MODEL))); if (Util.truthy(v, Keys.UNCLEANED)) files.add(Images.picture(Util.str(v, Keys.UNCLEANED))); }   // its variants go with it
        if (!Util.str(e, Keys.PREVIEW).isEmpty()) files.add(Images.picture(Util.str(e, Keys.PREVIEW)));   // (2026-12-26) and its preview picture
        for (Object m : Util.map(Util.map(e.get(Keys.MATERIAL)).get(Keys.MAPS)).values()) files.add(Images.picture(String.valueOf(m)));   // (2026-12-27) a surface material's other maps go with it
        files.add(Bin.ud(Util.str(e, Keys.MODEL)));   // (2026-12-03) a 3D model's .glb goes with its poster (and comes back with it)
        if (Util.truthy(e, Keys.UNCLEANED)) files.add(Images.picture(Util.str(e, Keys.UNCLEANED)));   // (2026-12-29) a cleaned cut-out made the default
        MediaDetails.toBin(Store::removeImage, "image", e, Library.imageDir().resolve(Util.str(e, Keys.ID) + ".json"), files.toArray(new Path[0]));
        MediaStore.writeIndex();
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response unanswered(String id) { return Store.IMAGES.get(id) == null ? missing() : null; }

    private static Response missing() { return Response.err(404, "No such picture."); }
}
