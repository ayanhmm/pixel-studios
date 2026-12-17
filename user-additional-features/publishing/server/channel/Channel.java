package pixelstudios.addons.publishing.channel;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.Map;
import java.util.function.Consumer;

/** A platform's side of publishing (its add-on in user-accessible-dashboards/): what the studio needs of it
 *  ({@link AddOns.Platform}) and what posting there takes. */
public interface Channel extends AddOns.Platform {
    /** That platform's side, or null when its add-on isn't installed. */
    static Channel of(String platform) { return AddOns.platform(platform) instanceof Channel c ? c : null; }

    /** Whether this account has what it needs to post. */
    boolean connected(Map<String, Object> account);
    Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status)
            throws Net.PubError;
    /** What goes after the video is up (a thumbnail): returns why it didn't, or "". */
    default String afterUpload(String accountId, Map<String, Object> result, Object prepared) { return ""; }
    /** Read before the upload starts, for {@link #afterUpload} (the thumbnail's file). Call outside the lock. */
    default Object prepare(Map<String, Object> reel) { return null; }
    Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) throws Net.PubError;
    /** A record's key for the post's id there. */
    String idKey();
    /** Asks the platform whether the sign-in works (the Test button and the health checks). */
    Map<String, Object> test(String accountId) throws Net.PubError;
    /** Before an account is removed here (best effort). */
    default void beforeRemove(String accountId) {}
    /** What to do about an expired sign-in. */
    String advice();
    /** Why a change to a record's settings can't be taken, or null. */
    default String recordError(Map<String, Object> body) { return null; }
    /** The schedule mode in which the platform itself publishes at the time (the video is uploaded now), or null. */
    default String publishAtMode() { return null; }
    /** Why such a schedule can't be cancelled here once the video is up. */
    default String cantCancel() { return ""; }

    @Override default void account(Map<String, Object> account, Map<String, Object> out) {
        out.put(PublishingKeys.CONNECTED, connected(account));
        out.put(PublishingKeys.CHECKED, Util.str(account, PublishingKeys.CHECKED));
        out.put(Keys.PROBLEM, account.get(Keys.PROBLEM));
    }
}
