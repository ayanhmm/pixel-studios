package pixelstudios.addons.publishing.channel;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.SignInHealthService;

/** What publishing offers the platform folders inside it: they report sign-ins and link a new account through this. */
public final class PublishingHost {
    private PublishingHost() {}

    private static SignInHealthService signIns;
    private static AccountService accounts;

    /** The publishing add-on calls this when it is made. */
    public static void use(SignInHealthService health, AccountService linking) {
        signIns = health;
        accounts = linking;
    }

    public static SignInHealthService signIns() { return signIns; }

    public static AccountService accounts() { return accounts; }
}
