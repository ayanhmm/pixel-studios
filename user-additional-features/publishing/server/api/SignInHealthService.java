package pixelstudios.addons.publishing.api;

import pixelstudios.util.Net;
import java.util.Map;

/**
 * Keeps an eye on every platform sign-in so an expired one is noticed before an upload, not during it.
 *
 * <p>A sign-in problem is stored in the account's file as {@code problem: {kind, message, detail, at}} and shown in the page
 * until the user reconnects (any successful call clears it). Sign-ins are checked 20 s after start and every 6 hours,
 * on demand (POST /api/connections/check), and every failed upload or stats fetch is looked at too.
 */
public interface SignInHealthService {
    /** Record that the sign-in failed (only for sign-in errors; network trouble and rejected videos aren't the sign-in's fault). */
    void problem(String platform, String accountId, Net.PubError e);

    /** The sign-in works (a test, an upload or a stats fetch succeeded): forget any recorded problem. */
    void ok(String platform, String accountId);

    /** The recorded problem, or null. */
    Map<String, Object> problemOf(String platform, String accountId);

    /** Check every connected account now (network; call outside the lock). Returns account id -> "ok" | "expired" | "unreachable: …". */
    Map<String, Object> checkAll();

    /** Checks 20 s from now and every 6 hours, in the background. */
    void startHealthChecks();
}
