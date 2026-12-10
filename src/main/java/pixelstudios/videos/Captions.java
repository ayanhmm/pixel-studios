package pixelstudios.videos;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/** The captioned version of a video. */
public final class Captions {
    // ------------------------------------------------------------ captioned version
    /** /reels/&lt;id&gt;/captions: POST {site} (waiting for it from that site) or {use}; POST …/captions/upload; DELETE. Under the lock. */
    public static Resp captionRoute(Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("captions")) return null;
        Map<String, Object> body = q.body();
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (q.method().equals("DELETE") && sub.size() == 1) {   // (code review 2026-12-02 #8) into Recently deleted
            if (U.truthy(cap, "file")) Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
            reel.remove("captioned");
            StoreSaves.saveReel(reel);
            return Resp.ok(Model.reelOut(reel));
        }
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) {
            String ext = FileTypes.ext(Path.of(q.filename()));
            if (q.upload() == null || !FileTypes.VIDEO_EXT.contains(ext)) return Resp.err(400, "Choose a video file.");
            attachCaptioned(reel, q.upload(), U.str(cap, "site"), ext);
            return Resp.ok(Model.reelOut(reel));
        }
        if (sub.size() != 1) return null;
        if (body.containsKey("use")) {
            if (!U.truthy(cap, "file")) return Resp.err(400, "There's no captioned version yet.");
            cap.put("use", U.truthy(body, "use"));
        } else {
            String site = U.str(body, "site");
            if (captionsOff(reel)) return Resp.err(400, "This video is set to no captions. Choose a caption site for it first.");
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

    /** The captioned video arrived (from the downloads watcher or an upload): keep it next to final.mp4. Under the lock. */
    public static void attachCaptioned(Map<String, Object> reel, Path src, String site, String ext) throws IOException {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        Path dst = VideoDao.dir(reel).resolve("captioned-" + U.hex(3) + ext);
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        if (U.truthy(cap, "file") && !U.str(cap, "file").equals(Store.udRel(dst)))   // the one it replaces: into Recently deleted (2026-12-02)
            Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
        cap.put("file", Store.udRel(dst));
        cap.put("site", site);
        cap.put("status", "ready");
        cap.put("use", true);
        cap.put("stale", false);
        cap.put("duration", Probe.duration(dst));
        cap.put("made", U.stamp());
        cap.put("from", captionSource(reel));   // (2026-12-08) which Final video it was made from: switching back to it makes it current again
        cap.remove("since");
        reel.put("captioned", cap);
        StoreSaves.saveReel(reel);
    }

    /** The Final video a captioned version is made from: its file and when it was built. */
    public static String captionSource(Map<String, Object> reel) { return U.str(reel, "final") + "|" + U.str(reel, "final_built"); }

    /** No captions for this video: its own choice (reel.captions = "none"), else its project's (caption_site = "none"). */
    static boolean captionsOff(Map<String, Object> reel) {
        String own = U.str(reel, "captions");
        return own.isEmpty() ? U.str(Records.project(reel), "caption_site").equals("none") : own.equals("none");
    }

    /** The file that's posted: the captioned version when it's there, chosen and current (and captions aren't off); otherwise final.mp4. */
    public static Path postFile(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (!captionsOff(reel) && U.truthy(cap, "use") && U.truthy(cap, "file") && !U.truthy(cap, "stale") && Files.isRegularFile(Config.UD.resolve(U.str(cap, "file"))))
            return Config.UD.resolve(U.str(cap, "file"));
        return Config.UD.resolve(U.str(reel, "final"));
    }
}
