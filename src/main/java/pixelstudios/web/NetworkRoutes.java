package pixelstudios.web;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;

/** The routes that go over the network, in the order they are asked: outside the lock. */
public final class NetworkRoutes {
    private NetworkRoutes() {}

    static Response network(Request q) {
        Response r = SceneRoutes.route(q);
        if (r != null) return r;
        try {   // (2026-12-03) the add-ons' routes (the voice studio: voice-studio/…), when they're installed
            Response ar = AddOns.route(q);
            if (ar != null) return ar;
        } catch (Exception e) { return Response.err(500, "An add-on failed: " + e.getMessage()); }
        if (q.parts().size() >= 1 && q.parts().get(0).equals("voice-studio") && !AddOns.has("voice-studio"))
            return Response.err(404, "The voice studio isn't installed. Contact the app administrator to get it.");
        return null;
    }
}
