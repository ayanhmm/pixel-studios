package pixelstudios.addons.publishing.youtube.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.youtube.api.YouTubeAccountService;
import pixelstudios.addons.publishing.youtube.validation.YouTubeClientValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.Map;

/** The Google app all channels share, and starting a channel's sign-in. */
public final class YouTubeAccountServiceImpl implements YouTubeAccountService {
    @Override public Response saveClient(Map<String, Object> body) {
        String cid = Util.str(body, Keys.CLIENT_ID).strip(), secret = Util.str(body, Keys.CLIENT_SECRET).strip();
        String badId = YouTubeClientValidator.idError(cid);
        if (badId != null) return Response.err(400, badId);
        Map<String, Object> c = YouTubeSignIn.client();
        boolean changed = !Util.str(c, Keys.CLIENT_ID).equals(cid);
        if (changed) c = new LinkedHashMap<>();
        c.put(Keys.CLIENT_ID, cid);
        if (!secret.isEmpty()) c.put(Keys.CLIENT_SECRET, secret);
        if (!Util.truthy(c, Keys.CLIENT_SECRET)) return Response.err(400, "Paste the app's client secret too.");
        YouTubeSignIn.saveClient(c);
        return Response.ok(Util.obj(Keys.OK, true, Keys.CHANGED, changed && !Accounts.list("youtube").isEmpty()));
    }

    @Override public Response signIn(String accountId, String name) {
        try { return Response.ok(Util.obj(PublishingKeys.AUTH_URL, YouTubeSignIn.authUrl(accountId, name))); }
        catch (Net.PubError e) { return Response.err(400, e.getMessage()); }
    }
}
