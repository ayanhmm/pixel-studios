package pixelstudios.videos.service;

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
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (U.truthy(cap, "file")) Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
        reel.remove("captioned");
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp upload(Map<String, Object> reel, Path upload, String filename) throws IOException {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        String ext = FileTypes.ext(Path.of(filename));
        if (upload == null || !FileTypes.VIDEO_EXT.contains(ext)) return Resp.err(400, "Choose a video file.");
        Captions.attachCaptioned(reel, upload, U.str(cap, "site"), ext);
        return Resp.ok(Model.reelOut(reel));
    }

    @Override public Resp set(Map<String, Object> reel, Map<String, Object> body) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (body.containsKey("use")) {
            if (!U.truthy(cap, "file")) return Resp.err(400, "There's no captioned version yet.");
            cap.put("use", U.truthy(body, "use"));
        } else {
            String site = U.str(body, "site");
            if (Captions.captionsOff(reel)) return Resp.err(400, "This video is set to no captions. Choose a caption site for it first.");
            Map<String, Object> s = SiteData.allSites().get(site);
            if (s == null || !Config.siteKind(s).equals("captions")) return Resp.err(400, "Pick a site from Connections → Captions.");
            if (!U.truthy(reel, "final")) return Resp.err(400, "Build the video first: the caption site needs the finished video.");
            cap.put("site", site);
            cap.put("status", "waiting");
            cap.put("since", U.now());
        }
        reel.put("captioned", cap);
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.reelOut(reel));
    }
}
