package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Resp;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.U;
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
    @Override public Resp awaitVideo(Map<String, Object> reel, Map<String, Object> clip) {
        clip.put(Keys.STATUS, "waiting");
        clip.put(Keys.WAITING_SINCE, U.now());
        clip.put(Keys.ERROR, "");
        StoreSaves.saveClip(reel, clip);
        return Resp.ok(Model.clipOut(reel, clip));
    }

    @Override public Resp cancelAwait(Map<String, Object> reel, Map<String, Object> clip) {
        clip.remove(Keys.WAITING_SINCE);
        clip.put(Keys.STATUS, U.truthy(clip, Keys.ORIGINAL) ? "ready" : "new");
        StoreSaves.saveClip(reel, clip);
        return Resp.ok(Model.clipOut(reel, clip));
    }

    @Override public Resp reprocess(Map<String, Object> reel, Map<String, Object> clip) {
        if (!U.truthy(clip, Keys.ORIGINAL)) return Resp.err(400, "No video in this clip yet.");
        Media.reprocess(reel, clip);
        return Resp.ok(Model.clipOut(reel, clip));
    }

    @Override public Resp upload(Map<String, Object> reel, Map<String, Object> clip, Path upload, String filename) throws IOException {
        String name = Path.of(filename).getFileName().toString();
        if (!FileTypes.VIDEO_EXT.contains(FileTypes.ext(Path.of(name))) || upload == null) return Resp.err(400, "Not a video file.");
        ClipCopies.markManual(clip, name);
        Media.attachFile(reel, clip, upload, true);
        return Resp.ok(Model.clipOut(reel, clip));
    }

    @Override public Resp importFile(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) throws IOException {
        String p = U.str(body, Keys.PATH);
        if (p.startsWith("~")) p = System.getProperty("user.home") + p.substring(1);
        Path src = Path.of(p.isEmpty() ? "." : p);
        if (!Files.isRegularFile(src) || !FileTypes.VIDEO_EXT.contains(FileTypes.ext(src)))
            return Resp.err(400, "path must be an existing video file");
        ClipCopies.markManual(clip, src.getFileName().toString());
        Media.attachFile(reel, clip, src, U.truthy(body, Keys.MOVE));
        return Resp.ok(Model.clipOut(reel, clip));
    }
}
