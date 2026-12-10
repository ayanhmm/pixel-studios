package pixelstudios.videos;

import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.store.Bin;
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
    /** The captioned video arrived (from the downloads watcher or an upload): keep it next to final.mp4. Under the lock. */
    public static void attachCaptioned(Map<String, Object> reel, Path src, String site, String ext) throws IOException {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        Path dst = VideoDao.dir(reel).resolve("captioned-" + U.hex(3) + ext);
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        if (U.truthy(cap, "file") && !U.str(cap, "file").equals(UserData.relative(dst)))   // the one it replaces: into Recently deleted (2026-12-02)
            Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
        cap.put("file", UserData.relative(dst));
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
    public static boolean captionsOff(Map<String, Object> reel) {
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
