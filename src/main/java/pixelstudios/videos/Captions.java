package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        Path dst = VideoDao.dir(reel).resolve("captioned-" + Util.hex(3) + ext);
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        if (Util.truthy(cap, Keys.FILE) && !Util.str(cap, Keys.FILE).equals(UserData.relative(dst)))   // the one it replaces: into Recently deleted (2026-12-02)
            Bin.put(Keys.FILE, "Captioned version of “" + Util.str(reel, Keys.TITLE) + "”", List.of(Config.ud().resolve(Util.str(cap, Keys.FILE))), Util.obj(Keys.REEL, Util.str(reel, Keys.ID)));
        cap.put(Keys.FILE, UserData.relative(dst));
        cap.put(Keys.SITE, site);
        cap.put(Keys.STATUS, "ready");
        cap.put(Keys.USE, true);
        cap.put(Keys.STALE, false);
        cap.put(Keys.DURATION, Probe.duration(dst));
        cap.put(Keys.MADE, Util.stamp());
        cap.put(Keys.FROM, captionSource(reel));   // (2026-12-08) which Final video it was made from: switching back to it makes it current again
        cap.remove(Keys.SINCE);
        reel.put(Keys.CAPTIONED, cap);
        StoreSaves.saveReel(reel);
    }

    /** The Final video a captioned version is made from: its file and when it was built. */
    public static String captionSource(Map<String, Object> reel) { return Util.str(reel, Keys.FINAL) + "|" + Util.str(reel, Keys.FINAL_BUILT); }

    /** No captions for this video: its own choice (reel.captions = "none"), else its project's (caption_site = "none"). */
    public static boolean captionsOff(Map<String, Object> reel) {
        String own = Util.str(reel, Keys.CAPTIONS);
        return own.isEmpty() ? Util.str(Records.project(reel), Keys.CAPTION_SITE).equals("none") : own.equals("none");
    }

    /** The file that's posted: the captioned version when it's there, chosen and current (and captions aren't off); otherwise final.mp4. */
    public static Path postFile(Map<String, Object> reel) {
        Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));
        if (!captionsOff(reel) && Util.truthy(cap, Keys.USE) && Util.truthy(cap, Keys.FILE) && !Util.truthy(cap, Keys.STALE) && Files.isRegularFile(Config.ud().resolve(Util.str(cap, Keys.FILE))))
            return Config.ud().resolve(Util.str(cap, Keys.FILE));
        return Config.ud().resolve(Util.str(reel, Keys.FINAL));
    }
}
