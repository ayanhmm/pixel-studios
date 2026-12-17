package pixelstudios.addons.publishing.api;

import pixelstudios.http.Response;
import java.util.List;

/** Fetching the numbers of posted videos, per account. */
public interface StatsService {
    /** Fetch stats for posted videos: one account (or all accounts when accountId is null), optionally only some videos.
     *  Network calls happen outside the lock. */
    Response refresh(String platform, String accountId, List<String> reelIds);
}
