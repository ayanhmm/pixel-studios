package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
    @Override public Response remove(Map<String, Object> reel) {
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        if (Util.truthy(cap, Keys.FILE)) Bin.put(Keys.FILE, "Captioned version of “" + Util.str(reel, Keys.TITLE) + "”", List.of(Config.ud().resolve(Util.str(cap, Keys.FILE))), Util.obj(Keys.REEL, Util.str(reel, Keys.ID)));
        reel.remove(Keys.CAPTIONED);
        StoreSaves.saveReel(reel);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response upload(Map<String, Object> reel, Path upload, String filename) throws IOException {
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        String ext = FileTypes.ext(Path.of(filename));
        if (upload == null || !FileTypes.VIDEO_EXT.contains(ext)) return Response.err(400, "Choose a video file.");
        Captions.attachCaptioned(reel, upload, Util.str(cap, Keys.SITE), ext);
        return Response.ok(Model.reelOut(reel));
    }

    @Override public Response set(Map<String, Object> reel, Map<String, Object> body) {
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        if (body.containsKey(Keys.USE)) {
            if (!Util.truthy(cap, Keys.FILE)) return Response.err(400, "There's no captioned version yet.");
            cap.put(Keys.USE, Util.truthy(body, Keys.USE));
        } else {
            String site = Util.str(body, Keys.SITE);
            if (Captions.captionsOff(reel)) return Response.err(400, "This video is set to no captions. Choose a caption site for it first.");
            Map<String, Object> s = SiteData.allSites().get(site);
            if (s == null || !Config.siteKind(s).equals("captions")) return Response.err(400, "Pick a site from Connections → Captions.");
            if (!Util.truthy(reel, Keys.FINAL)) return Response.err(400, "Build the video first: the caption site needs the finished video.");
            cap.put(Keys.SITE, site);
            cap.put(Keys.STATUS, "waiting");
            cap.put(Keys.SINCE, Util.now());
        }
        reel.put(Keys.CAPTIONED, cap);
        StoreSaves.saveReel(reel);
        return Response.ok(Model.reelOut(reel));
    }
}
