package pixelstudios.addons.publishing.channel;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.SignInHealthService;

/** What publishing offers the platform folders inside it: they report sign-ins and link a new account through this. */
public final class PublishingHost {
    private PublishingHost() {}

    /** Both set by the publishing add-on when it is made. */
    public static SignInHealthService signIns;
    public static AccountService accounts;
}
