package pixelstudios.connections;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.store.Accounts;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the studio keeps about posting with or without the publishing add-on: a video's record per account, uploads cut
 * off by a quit, and the clock for scheduled posts.
 *
 * <p>A post record may hold {@code schedule: {at, mode}}. mode "studio": the post is due at that time (the studio must be
 * running then). The publishing add-on sends it; without it, or without that platform, the record is marked failed with
 * {@link AddOns#NO_PUBLISH} when its time comes, so a schedule made earlier is never silently dropped. mode "youtube":
 * the video was uploaded with YouTube's own publishAt, so there's nothing to do here.
 */
public final class Posts {
    private Posts() {}

    /** Tests only (PIXEL_STUDIOS_FAST_SCHEDULE=1): times may be 2 s ahead, and the clock is checked every second. */
    public static final boolean FAST = "1".equals(System.getenv("PIXEL_STUDIOS_FAST_SCHEDULE"));

    /** What posting writes into a record (the rest of it are the video's own settings for that account). */
    private static final List<String> WRITTEN = List.of("status", "error", "posted_at", "manual", "permalink", "url", "schedule",
            "stats", "sent", "thumbnail_error", "media_id", "video_id", "kind");

    /** The video's record for one account (created empty if there's none yet). */
    public static Map<String, Object> rec(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> pub = Util.map(reel.get(Keys.PUBLISH));
        Map<String, Object> byAcc = Util.map(pub.get(platform));
        pub.put(platform, byAcc);
        reel.put(Keys.PUBLISH, pub);
        Map<String, Object> r = Util.map(byAcc.get(accountId));
        byAcc.put(accountId, r);
        return r;
    }

    /** A record back to the video's own settings for that account: what the platform says they are, or without its
     *  add-on whatever posting didn't write. */
    public static void keepSettings(Map<String, Object> rec, String platform) {
        AddOns.Platform p = AddOns.platform(platform);
        if (p != null) rec.keySet().removeIf(k -> !p.recordFields().contains(k));
        else rec.keySet().removeIf(WRITTEN::contains);
    }

    /** Videos left half-uploaded when the studio was closed: mark them so the user checks before retrying. */
    public static void markInterrupted() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> reel : Store.REELS.values())
                for (String p : Store.PLATFORMS)
                    for (var e : Util.map(Util.map(reel.get(Keys.PUBLISH)).get(p)).entrySet()) {
                        Map<String, Object> rec = Util.map(e.getValue());
                        if (Records.isUploading(Util.str(rec, Keys.STATUS))) {
                            rec.put(Keys.STATUS, "error");
                            rec.put(Keys.ERROR, "Pixel Studios was closed while uploading. Check " + Accounts.label(p, e.getKey()) + " before trying again.");
                            StoreSaves.savePublish(reel, p, e.getKey());
                        }
                    }
        }
    }

    public static OffsetDateTime parseAt(String at) {
        try { return OffsetDateTime.parse(at); } catch (DateTimeParseException e) { return null; }
    }

    /** Every 20 seconds: the studio-scheduled posts that are due. */
    public static void startClock() {
        Util.daemon(() -> {
            while (true) {
                Util.sleep(FAST ? 1 : 20);
                try { tick(); } catch (RuntimeException e) { Log.warn("scheduler: " + e.getMessage()); }
            }
        });
    }

    private static void tick() {
        synchronized (Store.LOCK) {
            double now = Util.now();
            for (Map<String, Object> reel : new ArrayList<>(Store.REELS.values()))
                for (String p : Store.PLATFORMS)
                    for (var e : new ArrayList<>(Util.map(Util.map(reel.get(Keys.PUBLISH)).get(p)).entrySet())) {
                        Map<String, Object> rec = Util.map(e.getValue());
                        Map<String, Object> s = Util.map(rec.get(Keys.SCHEDULE));
                        if (!Util.str(s, Keys.MODE).equals("studio")) continue;
                        OffsetDateTime at = parseAt(Util.str(s, Keys.AT));
                        if (at == null || at.toEpochSecond() > now) continue;
                        rec.remove(Keys.SCHEDULE);
                        AddOns.Scheduler publishing = AddOns.platform(p) == null ? null : AddOns.as("publishing", AddOns.Scheduler.class);
                        if (publishing != null) publishing.postDue(reel, p, e.getKey(), at, now);
                        else {
                            rec.put(Keys.STATUS, "error");
                            rec.put(Keys.ERROR, "Scheduled for " + when(at) + ", but nothing was posted. " + AddOns.NO_PUBLISH);
                        }
                        StoreSaves.savePublish(reel, p, e.getKey());
                    }
        }
    }

    /** A scheduled time as the records' messages write it. */
    public static String when(OffsetDateTime at) { return at.toString().replace('T', ' '); }
}
