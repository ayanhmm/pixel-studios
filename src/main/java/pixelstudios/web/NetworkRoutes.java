package pixelstudios.web;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;

/** The routes that go over the network, in the order they are asked: outside the lock. */
public final class NetworkRoutes {
    private NetworkRoutes() {}

    static Resp network(Req q) {
        Resp r = LocalModelRoutes.pickFolder(q);
        if (r != null) return r;
        r = SceneRoutes.route(q);
        if (r != null) return r;
        try {   // (2026-12-03) the add-ons' routes (the voice studio: voice-studio/…), when they're installed
            Resp ar = AddOns.route(q);
            if (ar != null) return ar;
        } catch (Exception e) { return Resp.err(500, "An add-on failed: " + e.getMessage()); }
        if (q.parts().size() >= 1 && q.parts().get(0).equals("voice-studio") && !AddOns.has("voice-studio"))
            return Resp.err(404, "The voice studio isn't installed. Contact the app administrator to get it.");
        return LocalModelRoutes.action(q);   // starting, stopping and testing local models
    }
}
