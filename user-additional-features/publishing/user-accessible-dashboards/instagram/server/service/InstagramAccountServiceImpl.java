package pixelstudios.addons.publishing.instagram.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.addons.publishing.channel.PublishingHost;
import pixelstudios.addons.publishing.instagram.api.InstagramAccountService;
import pixelstudios.addons.publishing.instagram.validation.InstagramAccountValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.util.Map;

/** Saving an Instagram account; a new one is kept only once its ID and token work. */
public final class InstagramAccountServiceImpl implements InstagramAccountService {
    @Override public Resp save(String id, Map<String, Object> body) {
        String aid;
        Map<String, Object> newIg = null;
        synchronized (Store.LOCK) {
            Map<String, Object> ig = id == null ? null : Accounts.get(Keys.INSTAGRAM, id);
            if (id != null && ig == null) return Resp.err(404, "No such Instagram account.");
            boolean isNew = ig == null;
            if (isNew) ig = U.obj(Keys.ID, Accounts.newId("instagram"), Keys.NAME, U.str(body, Keys.NAME).strip(), Keys.CREATED, U.stamp());
            if (body.containsKey(Keys.IG_USER_ID)) {
                String uid = U.str(body, Keys.IG_USER_ID).strip();
                String bad = InstagramAccountValidator.userIdError(uid);
                if (bad != null) return Resp.err(400, bad);
                ig.put(Keys.IG_USER_ID, uid);
            }
            if (U.truthy(body, PublishingKeys.ACCESS_TOKEN)) {
                String tok = U.str(body, PublishingKeys.ACCESS_TOKEN).strip();
                if (!tok.equals(U.str(ig, PublishingKeys.ACCESS_TOKEN))) ig.put(PublishingKeys.TOKEN_SAVED, U.stamp());   // for the "expires soon" warning
                ig.put(PublishingKeys.ACCESS_TOKEN, tok);
            }
            if (body.containsKey(Keys.NAME)) ig.put(Keys.NAME, U.str(body, Keys.NAME).strip());
            String missing = InstagramAccountValidator.missingError(ig);
            if (missing != null) return Resp.err(400, missing);
            for (Map<String, Object> other : Accounts.list("instagram"))
                if (!U.str(other, Keys.ID).equals(U.str(ig, Keys.ID)) && U.str(other, Keys.IG_USER_ID).equals(U.str(ig, Keys.IG_USER_ID)))
                    return Resp.err(400, "That Instagram account is already here (" + U.str(Accounts.out("instagram", other), Keys.LABEL) + "). Edit it instead.");
            aid = U.str(ig, Keys.ID);
            if (isNew) newIg = ig;   // a new account is saved only once its ID and token work (below)
            else Accounts.save("instagram", ig);
        }
        if (newIg != null) return add(aid, newIg);
        Map<String, Object> me;
        try {
            me = Instagram.test(aid);
        } catch (Net.PubError e) {
            PublishingHost.signIns().problem("instagram", aid, e);
            return Resp.err(400, e.getMessage() + " (The account was saved; fix the token and press Save & test again.)");
        }
        return saved(aid, me);
    }

    /** Tests the new account with Instagram (outside the lock), then saves and links it. */
    private static Resp add(String aid, Map<String, Object> newIg) {
        Map<String, Object> me;
        try {
            me = Instagram.check(Instagram.base(), U.str(newIg, Keys.IG_USER_ID), U.str(newIg, PublishingKeys.ACCESS_TOKEN));
        } catch (Net.PubError e) {
            return Resp.err(400, e.getMessage() + " (Nothing was saved: fix it and press Add & test again.)");
        }
        synchronized (Store.LOCK) {
            newIg.put(Keys.USERNAME, U.str(me, Keys.USERNAME));
            newIg.put(PublishingKeys.CHECKED, U.stamp());
            Accounts.save("instagram", newIg);
            PublishingHost.accounts().linkToUnlinkedProjects("instagram", aid);
        }
        return saved(aid, me);
    }

    private static Resp saved(String aid, Map<String, Object> me) {
        return Resp.ok(U.obj(Keys.ACCOUNT, Accounts.out("instagram", Accounts.get(Keys.INSTAGRAM, aid)), Keys.USERNAME, me.get(Keys.USERNAME)));
    }
}
