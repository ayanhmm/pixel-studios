package pixelstudios.addons.publishing.youtube.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.youtube.api.YouTubeAccountService;
import pixelstudios.addons.publishing.youtube.validation.YouTubeClientValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.store.Accounts;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.util.LinkedHashMap;
import java.util.Map;

/** The Google app all channels share, and starting a channel's sign-in. */
public final class YouTubeAccountServiceImpl implements YouTubeAccountService {
    @Override public Resp saveClient(Map<String, Object> body) {
        String cid = U.str(body, Keys.CLIENT_ID).strip(), secret = U.str(body, Keys.CLIENT_SECRET).strip();
        String badId = YouTubeClientValidator.idError(cid);
        if (badId != null) return Resp.err(400, badId);
        Map<String, Object> c = YouTubeSignIn.client();
        boolean changed = !U.str(c, Keys.CLIENT_ID).equals(cid);
        if (changed) c = new LinkedHashMap<>();
        c.put(Keys.CLIENT_ID, cid);
        if (!secret.isEmpty()) c.put(Keys.CLIENT_SECRET, secret);
        if (!U.truthy(c, Keys.CLIENT_SECRET)) return Resp.err(400, "Paste the app's client secret too.");
        YouTubeSignIn.saveClient(c);
        return Resp.ok(U.obj(Keys.OK, true, Keys.CHANGED, changed && !Accounts.list("youtube").isEmpty()));
    }

    @Override public Resp signIn(String accountId, String name) {
        try { return Resp.ok(U.obj(PublishingKeys.AUTH_URL, YouTubeSignIn.authUrl(accountId, name))); }
        catch (Net.PubError e) { return Resp.err(400, e.getMessage()); }
    }
}
