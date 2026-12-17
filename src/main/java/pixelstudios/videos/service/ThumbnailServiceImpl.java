package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Response;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ThumbnailService;

/** A video's thumbnail: from a frame, the project's template, a Catalog picture or an upload. */
public final class ThumbnailServiceImpl implements ThumbnailService {
    @Override public Response remove(Map<String, Object> reel) throws IOException {
        Images.delete(Util.str(Util.map(reel.get(Keys.THUMB)), Keys.FILE));
        reel.remove(Keys.THUMB);
        StoreSaves.saveReel(reel);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response upload(Map<String, Object> reel, Path upload, String filename) throws IOException {
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture (JPEG or PNG).");
        String was = Extras.setThumb(reel, Images.save(upload, filename, "thumbs", Util.str(reel, Keys.TITLE), 1280), "upload", null);
        return Response.ok(thumbOut(reel, was));
    }

    @Override public Response keep(Map<String, Object> reel) throws IOException {
        Map<String, Object> t = Util.map(reel.get(Keys.THUMB));
        if (!Util.truthy(t, Keys.FILE)) return Response.err(400, "There's no thumbnail to keep.");
        Map<String, Object> e = MediaStore.keepImage(Config.ud().resolve(Util.str(t, Keys.FILE)), "Thumbnail: " + Util.str(reel, Keys.TITLE), "thumbnail");
        return Response.ok(Library.imageOut(e));
    }

    @Override public Response choose(Map<String, Object> reel, Map<String, Object> body) throws IOException {
        String was;
        try {
            if (Util.truthy(body, Keys.IMAGE)) {   // a picture from Catalog → Images (a copy, sized for YouTube)
                Map<String, Object> img = Store.IMAGES.get(Util.str(body, Keys.IMAGE));
                if (img == null) return Response.err(404, "That picture isn't in Catalog → Images.");
                was = Extras.setThumb(reel, Images.save(Config.ud().resolve(Util.str(img, Keys.FILE)), Util.str(img, Keys.FILE), "thumbs", Util.str(reel, Keys.TITLE), 1280), "image", null);
            }
            else if (Util.truthy(body, Keys.PROJECT)) was = Extras.setThumb(reel, Extras.fromTemplate(reel, Records.project(reel)), "project", null);
            else if (body.get(Keys.FRAME) instanceof Number) {
                if (!Util.truthy(reel, Keys.FINAL)) return Response.err(400, "Build the video first, then pick a frame from it.");
                double t = Math.min(Util.num(body, Keys.FRAME), Math.max(0, Util.num(reel, Keys.FINAL_DURATION) - 0.05));
                was = Extras.setThumb(reel, Extras.frame(reel, t), "frame", Util.round3(t));
            } else return Response.err(400, "Send {frame: seconds} or {project: true}.");
        } catch (IOException e) {
            return Response.err(400, e.getMessage());
        }
        return Response.ok(thumbOut(reel, was));
    }

    /** The video, and (code review 2026-12-08 #8) the Recently deleted item holding the thumbnail it replaced, for undo. */
    private static Map<String, Object> thumbOut(Map<String, Object> reel, String was) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(Model.reelOut(reel));
        if (was != null) o.put(VideoKeys.THUMB_WAS, was);
        return o;
    }
}
