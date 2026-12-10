package pixelstudios.videos.service;

import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ThumbnailService;

/** A video's thumbnail: from a frame, the project's template, a Catalog picture or an upload. */
public final class ThumbnailServiceImpl implements ThumbnailService {
    @Override public Resp remove(Map<String, Object> reel) throws IOException {
        Images.delete(U.str(U.map(reel.get("thumb")), "file"));
        reel.remove("thumb");
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp upload(Map<String, Object> reel, Path upload, String filename) throws IOException {
        if (upload == null || !Images.EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture (JPEG or PNG).");
        String was = Extras.setThumb(reel, Images.save(upload, filename, "thumbs", U.str(reel, "title"), 1280), "upload", null);
        return Resp.ok(thumbOut(reel, was));
    }

    @Override public Resp keep(Map<String, Object> reel) throws IOException {
        Map<String, Object> t = U.map(reel.get("thumb"));
        if (!U.truthy(t, "file")) return Resp.err(400, "There's no thumbnail to keep.");
        Map<String, Object> e = MediaStore.keepImage(Config.UD.resolve(U.str(t, "file")), "Thumbnail: " + U.str(reel, "title"), "thumbnail");
        return Resp.ok(Library.imageOut(e));
    }

    @Override public Resp choose(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String was;
        try {
            if (U.truthy(body, "image")) {   // a picture from Catalog → Images (a copy, sized for YouTube)
                Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
                if (img == null) return Resp.err(404, "That picture isn't in Catalog → Images.");
                was = Extras.setThumb(reel, Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(reel, "title"), 1280), "image", null);
            }
            else if (U.truthy(body, "project")) was = Extras.setThumb(reel, Extras.fromTemplate(reel, Records.project(reel)), "project", null);
            else if (body.get("frame") instanceof Number) {
                if (!U.truthy(reel, "final")) return Resp.err(400, "Build the video first, then pick a frame from it.");
                double t = Math.min(U.num(body, "frame"), Math.max(0, U.num(reel, "final_duration") - 0.05));
                was = Extras.setThumb(reel, Extras.frame(reel, t), "frame", U.round3(t));
            } else return Resp.err(400, "Send {frame: seconds} or {project: true}.");
        } catch (IOException e) {
            return Resp.err(400, e.getMessage());
        }
        return Resp.ok(thumbOut(reel, was));
    }

    /** The video, and (code review 2026-12-08 #8) the Recently deleted item holding the thumbnail it replaced, for undo. */
    private static Map<String, Object> thumbOut(Map<String, Object> reel, String was) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(Model.reelOut(reel));
        if (was != null) o.put("thumb_was", was);
        return o;
    }
}
