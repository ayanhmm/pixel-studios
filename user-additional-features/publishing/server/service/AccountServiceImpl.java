package pixelstudios.addons.publishing.service;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Testing, removing, renaming and linking accounts. */
public final class AccountServiceImpl implements AccountService {
    private final SignInHealthService signIns;

    public AccountServiceImpl(SignInHealthService signIns) { this.signIns = signIns; }

    @Override public Response test(String platform, String id) {
        Channel channel = Channel.of(platform);
        try {
            if (Accounts.get(platform, id) == null) return Response.err(404, "No such account.");
            Map<String, Object> r = channel.test(id);
            return Response.ok(Util.obj(Keys.ACCOUNT, Accounts.out(platform, Accounts.get(platform, id)), Keys.RESULT, r));
        } catch (Net.PubError e) {
            signIns.problem(platform, id, e);
            return Response.err(400, e.getMessage());
        }
    }

    @Override public Response remove(String platform, String id) {
        Channel channel = Channel.of(platform);
        if (Accounts.get(platform, id) == null) return Response.err(404, "No such account.");
        channel.beforeRemove(id);
        synchronized (Store.LOCK) {
            unlinkEverywhere(platform, id);
            Accounts.delete(platform, id);
        }
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response rename(String platform, String id, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> a = Accounts.get(platform, id);
            if (a == null) return Response.err(404, "No such account.");
            if (body.containsKey(Keys.NAME)) a.put(Keys.NAME, Util.str(body, Keys.NAME).strip());
            Accounts.save(platform, a);
            return Response.ok(Util.obj(Keys.ACCOUNT, Accounts.out(platform, a)));
        }
    }

    // ------------------------------------------------------------ which projects an account is linked to
    @Override public void linkToUnlinkedProjects(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = Util.map(p.get(Keys.ACCOUNTS));
            if (Util.list(links.get(platform)).isEmpty()) {
                List<Object> l = new ArrayList<>(List.of(id));
                links.put(platform, l);
                p.put(Keys.ACCOUNTS, links);
                StoreSaves.saveProject(p);
            }
        }
    }

    @Override public void unlinkEverywhere(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = Util.map(p.get(Keys.ACCOUNTS));
            List<Object> l = Util.list(links.get(platform));
            if (l.remove(id)) {
                p.put(Keys.ACCOUNTS, links);
                StoreSaves.saveProject(p);
            }
        }
    }
}
