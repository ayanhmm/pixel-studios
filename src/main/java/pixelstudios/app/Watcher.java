package pixelstudios.app;

import pixelstudios.util.Computer;
import pixelstudios.util.Log;
import pixelstudios.store.StudioSettings;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.SiteData;
import pixelstudios.util.FileTypes;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Story;
import pixelstudios.ai.Cutout;
import pixelstudios.connections.Sites;
import pixelstudios.store.Store;
import pixelstudios.videos.Captions;
import pixelstudios.videos.Media;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every 2 s, while a clip is waiting, takes new videos from the watched folders and gives each to the
 *  waiting clip of the site it was downloaded from (by the macOS "where from" tag). */
final class Watcher {
    private Watcher() {}

    record Waiting(Map<String, Object> reel, Map<String, Object> clip) {}

    record Hit(Map<String, Object> reel, Map<String, Object> clip, String siteId) {}

    static void start() { Util.daemon(Watcher::loop); }

    /** The inbox user-data/downloads/ plus any folders listed in settings. */
    static List<Path> watchedFolders() {
        List<Path> folders = new ArrayList<>(List.of(VideoDao.downloads(null)));
        for (Object f : StudioSettings.load().watchFolders()) {
            String s = String.valueOf(f);
            if (s.startsWith("~")) s = System.getProperty("user.home") + s.substring(1);
            Path p = Path.of(s);
            if (!Files.isDirectory(p)) continue;
            boolean seen = false;
            for (Path x : folders) {
                try { if (Files.isSameFile(x, p)) seen = true; } catch (IOException ignored) { /* not the same */ }
            }
            if (!seen) folders.add(p);
        }
        return folders;
    }

    /** The addresses the browser recorded for a download (file address, then the page it came from). Empty if missing.
     *  macOS keeps them in its "where from" tag; elsewhere (Linux, where the tests also run) browsers write them as
     *  user.xdg.origin.url and user.xdg.referrer.url, read when macOS's xattr tool isn't there. Windows keeps them beside
     *  the file, in its Zone.Identifier (2026-12-24). */
    static List<String> whereFrom(Path p) {
        if (Computer.WINDOWS) return zoneWhereFrom(p);
        if (!MAC_TAGS) return xdgWhereFrom(p);
        Util.Run hex = Util.run("xattr", "-px", "com.apple.metadata:kMDItemWhereFroms", p.toString());
        if (hex.code() != 0) return List.of();
        try {
            byte[] plist = HexFormat.of().parseHex(new String(hex.out(), java.nio.charset.StandardCharsets.UTF_8).replaceAll("\\s+", ""));
            Util.Run json = Util.run(List.of("plutil", "-convert", "json", "-o", "-", "-"), plist);
            if (json.code() != 0) return List.of();
            List<String> out = new ArrayList<>();
            for (Object u : Util.list(Json.parse(json.outText()))) if (u instanceof String s && !s.isEmpty()) out.add(s);
            return out;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static final boolean MAC_TAGS = Files.isExecutable(Path.of("/usr/bin/xattr")) && Files.isExecutable(Path.of("/usr/bin/plutil"));

    /** Windows' "Zone.Identifier" of a download: HostUrl= is the file's address, ReferrerUrl= the page it came from. */
    private static List<String> zoneWhereFrom(Path p) {
        try (java.io.InputStream in = new java.io.FileInputStream(p + ":Zone.Identifier")) {
            return zoneAddresses(new String(in.readNBytes(1 << 16), java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException none) {   // not a download, or a disk that keeps no such notes
            return List.of();
        }
    }

    static List<String> zoneAddresses(String zone) {
        String host = "", page = "";
        for (String line : zone.lines().map(String::strip).toList()) {
            if (line.startsWith("HostUrl=")) host = line.substring(8).strip();
            else if (line.startsWith("ReferrerUrl=")) page = line.substring(12).strip();
        }
        List<String> out = new ArrayList<>();
        for (String u : List.of(host, page)) if (u.startsWith("http://") || u.startsWith("https://")) out.add(u);   // Edge writes about:internet for some
        return out;
    }

    private static List<String> xdgWhereFrom(Path p) {
        List<String> out = new ArrayList<>();
        try {
            java.nio.file.attribute.UserDefinedFileAttributeView v = Files.getFileAttributeView(p, java.nio.file.attribute.UserDefinedFileAttributeView.class);
            if (v == null) return out;
            List<String> names = v.list();
            for (String name : List.of("xdg.origin.url", "xdg.referrer.url")) {
                if (!names.contains(name)) continue;
                java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(v.size(name));
                v.read(name, b);
                String u = new String(b.array(), 0, b.position(), java.nio.charset.StandardCharsets.UTF_8).strip();
                if (!u.isEmpty()) out.add(u);
            }
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
        return out;
    }

    static Set<String> urlDomains(List<String> urls) {
        Set<String> out = new LinkedHashSet<>();
        for (String u : urls) {
            if (u.startsWith("blob:")) u = u.substring(5);
            String host = null;
            try { host = URI.create(u).getHost(); } catch (IllegalArgumentException ignored) { /* not an address */ }
            String d = Util.baseDomain(host);
            if (!d.isEmpty()) out.add(d);
        }
        return out;
    }

    /** Known source: the oldest waiting clip whose site matches. Unknown source (no tag): the oldest waiting clip,
     *  if the settings allow it. Null when the download belongs to none of them. */
    static Hit match(List<String> urls, List<Waiting> waiting) {
        Set<String> domains = urlDomains(urls);
        Map<String, Map<String, Object>> sites = SiteData.allSites();
        if (!domains.isEmpty()) {
            for (Waiting w : waiting) {
                Map<String, Object> site = sites.get(Store.reelSiteId(w.reel()));
                if (site == null) continue;
                Set<String> both = new HashSet<>(Config.siteDomains(site));
                both.retainAll(domains);
                if (!both.isEmpty()) return new Hit(w.reel(), w.clip(), Util.str(site, Keys.ID));
            }
            return null;
        }
        boolean accept = StudioSettings.load().acceptUnknownSource();
        if (accept && !waiting.isEmpty()) return new Hit(waiting.get(0).reel(), waiting.get(0).clip(), "");
        return null;
    }

    /** (code review 2026-12-02 #37) How many scans have finished since the start: a test waits for scans, not seconds. */
    static final java.util.concurrent.atomic.AtomicLong SCANS = new java.util.concurrent.atomic.AtomicLong();

    private static void loop() {
        Map<Path, Long> sizes = new HashMap<>();
        Set<String> skipped = new HashSet<>();
        Map<Path, Integer> stable = new HashMap<>();   // how many looks in a row a file has kept the same size
        while (true) {
            Util.sleep(2);
            try {
                tick(sizes, skipped, stable);   // takes the lock itself, only for what it reads and changes
            } catch (Exception e) {
                Log.warn("watcher: " + e);
            } finally {
                SCANS.incrementAndGet();
            }
        }
    }

    /** What is waited for right now (read under the lock). */
    record Waits(List<Waiting> waiting, List<Map<String, Object>> capWait, List<PicWait> picWait, double oldest) {
        boolean none() { return waiting.isEmpty() && capWait.isEmpty() && picWait.isEmpty(); }
    }

    /* (code review 2026-12-02 #7) Three steps, so the studio isn't held while the disk is scanned and each download's
     *  "where from" is read (xattr and plutil): what's waited for (under the lock), the download folders (outside it),
     *  then each finished download matched and attached (under the lock again, with what's waited for read afresh). */
    /** (review 2026-12-23) How many looks in a row a file must keep the same size before it counts as finished. One look
     *  meant a download that paused for a moment was taken as done, and a half-written file was cropped and filed. */
    private static final int STILL = 2;

    private static void tick(Map<Path, Long> sizes, Set<String> skipped, Map<Path, Integer> stable) throws IOException {
        Waits w0;
        synchronized (Store.LOCK) { w0 = waits(); }
        if (w0.none()) { sizes.clear(); stable.clear(); return; }
        double oldest = w0.oldest();
        boolean anyPic = !w0.picWait().isEmpty();
        List<Path> ready = new ArrayList<>();
        Map<Path, Long> mtimes = new HashMap<>();
        for (Path folder : watchedFolders()) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(folder)) {
                for (Path f : ds) {
                    String n = f.getFileName().toString();
                    boolean pic = anyPic && FileTypes.IMAGE_EXT.contains(FileTypes.ext(f));
                    if (!Files.isRegularFile(f) || n.startsWith(".") || (!FileTypes.VIDEO_EXT.contains(FileTypes.ext(f)) && !pic)) continue;
                    long mtime = Files.getLastModifiedTime(f).toMillis(), size = Files.size(f);
                    if (mtime / 1000.0 < oldest - 1 || skipped.contains(f + "@" + mtime)) continue;
                    // (review 2026-12-23) two ticks of the same size, not one: a download that paused for a moment was
                    // taken as finished, and a half-written file was cropped and filed. Chrome's .crdownload and Safari's
                    // .download already hide most partials; this covers a slow copy from a disk or a share.
                    Long was = sizes.get(f);
                    int held = was != null && was == size && size > 0 ? stable.merge(f, 1, Integer::sum) : 0;
                    if (held == 0) stable.remove(f);
                    if (held >= STILL) {   // held its size for two looks in a row: the download has finished
                        ready.add(f);
                        mtimes.put(f, mtime);
                    }
                    sizes.put(f, size);
                }
            }
        }
        if (ready.isEmpty()) return;
        ready.sort(Comparator.comparingLong(mtimes::get));
        Map<Path, List<String>> from = new HashMap<>();
        for (Path f : ready) from.put(f, whereFrom(f));
        synchronized (Store.LOCK) { attach(ready, mtimes, from, waits(), sizes, skipped, stable); }
    }

    private static Waits waits() {
        List<Waiting> waiting = new ArrayList<>();
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS)))
                if (Util.str(c, Keys.STATUS).equals("waiting")) waiting.add(new Waiting(r, c));
        List<Map<String, Object>> capWait = new ArrayList<>();   // videos waiting for their captioned version from a caption site
        for (Map<String, Object> r : Store.REELS.values())
            if (Util.str(Util.map(r.get(Keys.CAPTIONED)), Keys.STATUS).equals("waiting")) capWait.add(r);
        // pictures waited for from an image site: a story's character or place, or a watermark being made
        List<PicWait> picWait = new ArrayList<>();
        for (Map<String, Object> r : Store.REELS.values())
            for (Map<String, Object> x : Util.maps(r.get(Keys.IMAGES)))
                if (x.get(Keys.WAITING) instanceof Map) picWait.add(new PicWait(new Story.Owner(r, null), x, null));
        for (Map<String, Object> p : Store.PROJECTS.values())   // a project's common characters and places
            for (Map<String, Object> x : Util.maps(p.get(Keys.IMAGES)))
                if (x.get(Keys.WAITING) instanceof Map) picWait.add(new PicWait(new Story.Owner(null, p), x, null));
        if (AddOns.watermarks() != null)   // without the add-on a watermark waiting for a picture stays waiting
            for (Map<String, Object> w : Store.WATERMARKS.values()) if (w.get(Keys.WAITING) instanceof Map) picWait.add(new PicWait(null, null, w));
        for (Map<String, Object> im : Store.IMAGES.values()) if (im.get(Keys.CUTOUT_WAIT) instanceof Map) picWait.add(new PicWait(null, im, null, true));   // Remove background on a website
        picWait.sort(Comparator.comparingDouble(PicWait::since));
        waiting.sort(Comparator.comparingDouble(w -> Util.num(w.clip(), Keys.WAITING_SINCE)));
        double oldest = waiting.isEmpty() ? Double.MAX_VALUE : Util.num(waiting.get(0).clip(), Keys.WAITING_SINCE);
        for (Map<String, Object> r : capWait) oldest = Math.min(oldest, Util.num(Util.map(r.get(Keys.CAPTIONED)), Keys.SINCE));
        if (!picWait.isEmpty()) oldest = Math.min(oldest, picWait.get(0).since());
        return new Waits(waiting, capWait, picWait, oldest);
    }

    private static void attach(List<Path> ready, Map<Path, Long> mtimes, Map<Path, List<String>> from, Waits now,
                               Map<Path, Long> sizes, Set<String> skipped, Map<Path, Integer> stable) throws IOException {
        List<Waiting> waiting = now.waiting();
        List<Map<String, Object>> capWait = now.capWait();
        List<PicWait> picWait = now.picWait();
        for (Path f : ready) {
            if (!Files.isRegularFile(f)) continue;   // moved away meanwhile
            List<String> urls = from.get(f);
            if (FileTypes.IMAGE_EXT.contains(FileTypes.ext(f))) {   // a picture: for the oldest picture wait whose site it came from
                PicWait pw = matchPicture(urls, picWait);
                sizes.remove(f);
                stable.remove(f);
                if (pw == null) { skipped.add(f + "@" + mtimes.get(f)); continue; }
                picWait.remove(pw);
                try {
                    String site = pw.site();
                    if (pw.cutout()) Cutout.keep(pw.item(), f, f.getFileName().toString(), site);
                    else if (pw.item() != null) Story.setPicture(pw.owner(), pw.item(), f, f.getFileName().toString());
                    else AddOns.watermarks().attachPicture(pw.mark(), f);
                    Sites.record(site, 1);
                    Files.deleteIfExists(f);   // kept as a copy in the studio
                } catch (IOException | IllegalArgumentException e) {
                    skipped.add(f + "@" + mtimes.get(f));
                    Log.warn("watcher: picture " + f.getFileName() + ": " + e.getMessage());
                }
                continue;
            }
            Map<String, Object> capReel = null;   // from the caption site a video is waiting on?
            Set<String> fromDomains = urlDomains(urls);
            for (Map<String, Object> r : capWait) {
                Map<String, Object> site = SiteData.allSites().get(Util.str(Util.map(r.get(Keys.CAPTIONED)), Keys.SITE));
                if (site == null) continue;
                Set<String> both = new HashSet<>(Config.siteDomains(site));
                both.retainAll(fromDomains);
                if (!both.isEmpty()) { capReel = r; break; }
            }
            if (capReel != null) {
                capWait.remove(capReel);
                sizes.remove(f);
                stable.remove(f);
                Sites.record(Util.str(Util.map(capReel.get(Keys.CAPTIONED)), Keys.SITE), 1);
                Captions.attachCaptioned(capReel, f, Util.str(Util.map(capReel.get(Keys.CAPTIONED)), Keys.SITE), FileTypes.ext(f));
                continue;
            }
            if (waiting.isEmpty()) { skipped.add(f + "@" + mtimes.get(f)); continue; }
            Hit hit = match(urls, waiting);
            if (hit == null) {   // from a site no waiting clip uses: leave the file alone
                skipped.add(f + "@" + mtimes.get(f));
                continue;
            }
            waiting.removeIf(w -> w.clip() == hit.clip());
            sizes.remove(f);
                stable.remove(f);
            Map<String, Object> clip = hit.clip();
            clip.put(Keys.SOURCE_NAME, f.getFileName().toString());
            clip.put(Keys.SOURCE_SITE, hit.siteId());
            clip.put(Keys.SOURCE_MANUAL, false);
            clip.put(Keys.SOURCE_URL, urls.isEmpty() ? "" : urls.get(0));
            clip.put(Keys.SOURCE_PAGE, urls.size() > 1 ? urls.get(1) : "");
            Sites.record(hit.siteId(), 1);   // counts towards the site's limit
            Media.attachFile(hit.reel(), clip, f, true);
        }
    }

    /** Something waiting for a picture: a story item (its video or project + item) or a watermark (mark). */
    record PicWait(Story.Owner owner, Map<String, Object> item, Map<String, Object> mark, boolean cutout) {
        PicWait(Story.Owner owner, Map<String, Object> item, Map<String, Object> mark) { this(owner, item, mark, false); }
        private Map<String, Object> w() { return Util.map((item != null ? item : mark).get(cutout ? "cutout_wait" : "waiting")); }
        double since() { return Util.num(w(), Keys.SINCE); }
        String site() { return Util.str(w(), Keys.SITE); }
    }

    /** The oldest wait whose site the picture came from; with no source recorded, the oldest wait (if allowed). */
    static PicWait matchPicture(List<String> urls, List<PicWait> waits) {
        Set<String> domains = urlDomains(urls);
        if (!domains.isEmpty()) {
            for (PicWait w : waits) {
                Map<String, Object> site = SiteData.allSites().get(w.site());
                if (site == null) continue;
                Set<String> both = new HashSet<>(Config.siteDomains(site));
                both.retainAll(domains);
                if (!both.isEmpty()) return w;
            }
            return null;
        }
        boolean accept = StudioSettings.load().acceptUnknownSource();
        return accept && !waits.isEmpty() ? waits.get(0) : null;
    }
}
