package pixelstudios.addons.publishing.instagram.validation;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** Whether an Instagram account's details can be used. */
public final class InstagramAccountValidator {
    private InstagramAccountValidator() {}

    public static final String WHERE_ID = " Use the Instagram account's own ID: in Graph API Explorer run "
            + "me/accounts?fields=instagram_business_account{id,username} and copy instagram_business_account → id "
            + "(it usually starts with 1784). The Facebook Page's ID or your Facebook user ID won't work.";

    /** Why this can't be an Instagram user ID, or null. (2026-12-02 #31) digits only: it goes into the Graph API's address. */
    public static String userIdError(String uid) {
        return uid.matches("\\d{1,30}") ? null : "An Instagram user ID is a number (it usually starts with 1784)." + WHERE_ID;
    }

    /** Why the account can't be saved as it stands (something missing), or null. */
    public static String missingError(Map<String, Object> account) {
        if (!Util.truthy(account, Keys.IG_USER_ID) || !Util.truthy(account, PublishingKeys.ACCESS_TOKEN))
            return "An Instagram account needs its user ID (a number) and an access token.";
        return null;
    }
}
