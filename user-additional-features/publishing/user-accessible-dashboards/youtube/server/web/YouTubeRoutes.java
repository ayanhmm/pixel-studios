package pixelstudios.addons.publishing.youtube.web;

import pixelstudios.addons.publishing.youtube.api.YouTubeAccountService;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.List;

/** YouTube's own routes: the Google app, and signing channels in. */
public final class YouTubeRoutes {
    private final YouTubeAccountService accounts;

    public YouTubeRoutes(YouTubeAccountService accounts) { this.accounts = accounts; }

    public Response route(Request q) {
        List<String> p = q.parts();
        if (q.is("POST", "youtube", "client")) { synchronized (Store.LOCK) { return accounts.saveClient(q.body()); } }
        // add a YouTube channel (or sign an existing one in again): returns Google's sign-in address
        if (q.is("POST", "accounts", "youtube") || (q.method().equals("POST") && p.size() == 4
                && p.get(0).equals("accounts") && p.get(1).equals("youtube") && p.get(3).equals("signin"))) {
            String id = p.size() == 4 ? p.get(2) : null;
            synchronized (Store.LOCK) {
                if (id != null && Accounts.get(Keys.YOUTUBE, id) == null) return Response.err(404, "No such YouTube channel.");
                return accounts.signIn(id, Util.str(q.body(), Keys.NAME).strip());
            }
        }
        return null;
    }
}
