package pixelstudios.addons.publishing.instagram.web;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.instagram.api.InstagramAccountService;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Instagram's own routes: its accounts and the Connect Instagram guide. */
public final class InstagramRoutes {
    private static final String GUIDE = "docs/CONNECT-INSTAGRAM.md";

    private final InstagramAccountService accounts;

    public InstagramRoutes(InstagramAccountService accounts) { this.accounts = accounts; }

    public Response route(Request q) throws IOException {
        if (q.is("GET", "docs", "instagram")) return guide();
        List<String> p = q.parts();
        // add an Instagram account, or change one's user ID / token (then test it)
        if (q.method().equals("POST") && p.size() >= 2 && p.size() <= 3 && p.get(0).equals("accounts") && p.get(1).equals("instagram")
                && (p.size() == 2 || q.body().containsKey(Keys.IG_USER_ID) || Util.truthy(q.body(), PublishingKeys.ACCESS_TOKEN)))
            return accounts.save(p.size() > 2 ? p.get(2) : null, q.body());
        return null;
    }

    private static Response guide() throws IOException {
        Path f = AddOns.folder("publishing-instagram").resolve(GUIDE);
        boolean exists = Files.exists(f);
        return Response.ok(Util.obj(Keys.NAME, GUIDE, Keys.TEXT, exists ? Files.readString(f) : "",
                Keys.UPDATED, exists ? Util.stamp(Files.getLastModifiedTime(f).toMillis()) : Util.stamp()));
    }
}
