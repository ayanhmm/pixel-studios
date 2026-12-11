package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.CaptionService;

/** A video's captioned version. */
public final class CaptionServiceImpl implements CaptionService {
    /** (code review 2026-12-02 #8) into Recently deleted. */
    @Override public Resp remove(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get(Keys.CAPTIONED));
        if (U.truthy(cap, Keys.FILE)) Bin.put(Keys.FILE, "Captioned version of “" + U.str(reel, Keys.TITLE) + "”", List.of(Config.ud().resolve(U.str(cap, Keys.FILE))), U.obj(Keys.REEL, U.str(reel, Keys.ID)));
        reel.remove(Keys.CAPTIONED);
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp upload(Map<String, Object> reel, Path upload, String filename) throws IOException {
        Map<String, Object> cap = U.map(reel.get(Keys.CAPTIONED));
        String ext = FileTypes.ext(Path.of(filename));
        if (upload == null || !FileTypes.VIDEO_EXT.contains(ext)) return Resp.err(400, "Choose a video file.");
        Captions.attachCaptioned(reel, upload, U.str(cap, Keys.SITE), ext);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp set(Map<String, Object> reel, Map<String, Object> body) {
        Map<String, Object> cap = U.map(reel.get(Keys.CAPTIONED));
        if (body.containsKey(Keys.USE)) {
            if (!U.truthy(cap, Keys.FILE)) return Resp.err(400, "There's no captioned version yet.");
            cap.put(Keys.USE, U.truthy(body, Keys.USE));
        } else {
            String site = U.str(body, Keys.SITE);
            if (Captions.captionsOff(reel)) return Resp.err(400, "This video is set to no captions. Choose a caption site for it first.");
            Map<String, Object> s = SiteData.allSites().get(site);
            if (s == null || !Config.siteKind(s).equals("captions")) return Resp.err(400, "Pick a site from Connections → Captions.");
            if (!U.truthy(reel, Keys.FINAL)) return Resp.err(400, "Build the video first: the caption site needs the finished video.");
            cap.put(Keys.SITE, site);
            cap.put(Keys.STATUS, "waiting");
            cap.put(Keys.SINCE, U.now());
        }
        reel.put(Keys.CAPTIONED, cap);
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.reelOut(reel));
    }
}
