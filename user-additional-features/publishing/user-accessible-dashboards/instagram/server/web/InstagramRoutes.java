package pixelstudios.addons.publishing.instagram.web;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.instagram.api.InstagramAccountService;
import pixelstudios.util.Keys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Instagram's own routes: its accounts and the Connect Instagram guide. */
public final class InstagramRoutes {
    private static final String GUIDE = "docs/CONNECT-INSTAGRAM.md";

    private final InstagramAccountService accounts;

    public InstagramRoutes(InstagramAccountService accounts) { this.accounts = accounts; }

    public Resp route(Req q) throws IOException {
        if (q.is("GET", "docs", "instagram")) return guide();
        List<String> p = q.parts();
        // add an Instagram account, or change one's user ID / token (then test it)
        if (q.method().equals("POST") && p.size() >= 2 && p.size() <= 3 && p.get(0).equals("accounts") && p.get(1).equals("instagram")
                && (p.size() == 2 || q.body().containsKey(Keys.IG_USER_ID) || U.truthy(q.body(), PublishingKeys.ACCESS_TOKEN)))
            return accounts.save(p.size() > 2 ? p.get(2) : null, q.body());
        return null;
    }

    private static Resp guide() throws IOException {
        Path f = AddOns.folder("publishing-instagram").resolve(GUIDE);
        boolean exists = Files.exists(f);
        return Resp.ok(U.obj(Keys.NAME, GUIDE, Keys.TEXT, exists ? Files.readString(f) : "",
                Keys.UPDATED, exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
    }
}
