package pixelstudios.addons.publishing.instagram.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.channel.PublishingHost;
import pixelstudios.addons.publishing.instagram.api.InstagramAccountService;
import pixelstudios.addons.publishing.instagram.validation.InstagramAccountValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.Map;

/** Saving an Instagram account; a new one is kept only once its ID and token work. */
public final class InstagramAccountServiceImpl implements InstagramAccountService {
    @Override public Response save(String id, Map<String, Object> body) {
        String aid;
        Map<String, Object> newIg = null;
        synchronized (Store.LOCK) {
            Map<String, Object> ig = id == null ? null : Accounts.get(Keys.INSTAGRAM, id);
            if (id != null && ig == null) return Response.err(404, "No such Instagram account.");
            boolean isNew = ig == null;
            if (isNew) ig = Util.obj(Keys.ID, Accounts.newId("instagram"), Keys.NAME, Util.str(body, Keys.NAME).strip(), Keys.CREATED, Util.stamp());
            if (body.containsKey(Keys.IG_USER_ID)) {
                String uid = Util.str(body, Keys.IG_USER_ID).strip();
                String bad = InstagramAccountValidator.userIdError(uid);
                if (bad != null) return Response.err(400, bad);
                ig.put(Keys.IG_USER_ID, uid);
            }
            if (Util.truthy(body, PublishingKeys.ACCESS_TOKEN)) {
                String tok = Util.str(body, PublishingKeys.ACCESS_TOKEN).strip();
                if (!tok.equals(Util.str(ig, PublishingKeys.ACCESS_TOKEN))) ig.put(PublishingKeys.TOKEN_SAVED, Util.stamp());   // for the "expires soon" warning
                ig.put(PublishingKeys.ACCESS_TOKEN, tok);
            }
            if (body.containsKey(Keys.NAME)) ig.put(Keys.NAME, Util.str(body, Keys.NAME).strip());
            String missing = InstagramAccountValidator.missingError(ig);
            if (missing != null) return Response.err(400, missing);
            for (Map<String, Object> other : Accounts.list("instagram"))
                if (!Util.str(other, Keys.ID).equals(Util.str(ig, Keys.ID)) && Util.str(other, Keys.IG_USER_ID).equals(Util.str(ig, Keys.IG_USER_ID)))
                    return Response.err(400, "That Instagram account is already here (" + Util.str(Accounts.out("instagram", other), Keys.LABEL) + "). Edit it instead.");
            aid = Util.str(ig, Keys.ID);
            if (isNew) newIg = ig;   // a new account is saved only once its ID and token work (below)
            else Accounts.save("instagram", ig);
        }
        if (newIg != null) return add(aid, newIg);
        Map<String, Object> me;
        try {
            me = Instagram.test(aid);
        } catch (Net.PubError e) {
            PublishingHost.signIns().problem("instagram", aid, e);
            return Response.err(400, e.getMessage() + " (The account was saved; fix the token and press Save & test again.)");
        }
        return saved(aid, me);
    }

    /** Tests the new account with Instagram (outside the lock), then saves and links it. */
    private static Response add(String aid, Map<String, Object> newIg) {
        Map<String, Object> me;
        try {
            me = Instagram.check(Instagram.base(), Util.str(newIg, Keys.IG_USER_ID), Util.str(newIg, PublishingKeys.ACCESS_TOKEN));
        } catch (Net.PubError e) {
            return Response.err(400, e.getMessage() + " (Nothing was saved: fix it and press Add & test again.)");
        }
        synchronized (Store.LOCK) {
            newIg.put(Keys.USERNAME, Util.str(me, Keys.USERNAME));
            newIg.put(PublishingKeys.CHECKED, Util.stamp());
            Accounts.save("instagram", newIg);
            PublishingHost.accounts().linkToUnlinkedProjects("instagram", aid);
        }
        return saved(aid, me);
    }

    private static Response saved(String aid, Map<String, Object> me) {
        return Response.ok(Util.obj(Keys.ACCOUNT, Accounts.out("instagram", Accounts.get(Keys.INSTAGRAM, aid)), Keys.USERNAME, me.get(Keys.USERNAME)));
    }
}
