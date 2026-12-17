package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Response;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import pixelstudios.videos.ClipCopies;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.ClipVideoService;

/** A scene's own video file. */
public final class ClipVideoServiceImpl implements ClipVideoService {
    @Override public Response awaitVideo(Map<String, Object> reel, Map<String, Object> clip) {
        clip.put(Keys.STATUS, "waiting");
        clip.put(Keys.WAITING_SINCE, Util.now());
        clip.put(Keys.ERROR, "");
        StoreSaves.saveClip(reel, clip);
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response cancelAwait(Map<String, Object> reel, Map<String, Object> clip) {
        clip.remove(Keys.WAITING_SINCE);
        clip.put(Keys.STATUS, Util.truthy(clip, Keys.ORIGINAL) ? "ready" : "new");
        StoreSaves.saveClip(reel, clip);
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response reprocess(Map<String, Object> reel, Map<String, Object> clip) {
        if (!Util.truthy(clip, Keys.ORIGINAL)) return Response.err(400, "No video in this clip yet.");
        Media.reprocess(reel, clip);
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response upload(Map<String, Object> reel, Map<String, Object> clip, Path upload, String filename) throws IOException {
        String name = Path.of(filename).getFileName().toString();
        if (!FileTypes.VIDEO_EXT.contains(FileTypes.ext(Path.of(name))) || upload == null) return Response.err(400, "Not a video file.");
        ClipCopies.markManual(clip, name);
        Media.attachFile(reel, clip, upload, true);
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response importFile(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) throws IOException {
        String p = Util.str(body, Keys.PATH);
        if (p.startsWith("~")) p = System.getProperty("user.home") + p.substring(1);
        Path src = Path.of(p.isEmpty() ? "." : p);
        if (!Files.isRegularFile(src) || !FileTypes.VIDEO_EXT.contains(FileTypes.ext(src)))
            return Response.err(400, "path must be an existing video file");
        ClipCopies.markManual(clip, src.getFileName().toString());
        Media.attachFile(reel, clip, src, Util.truthy(body, Keys.MOVE));
        return Response.ok(Model.clipOut(reel, clip));
    }
}
