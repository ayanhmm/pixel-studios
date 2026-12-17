package pixelstudios.addons.openapis.openverse.sounds;

import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.openverse.Openverse;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import java.util.List;
import java.util.Map;

/** The Openverse sounds open API: its routes (it gives Generate nothing: Generate makes pictures and videos). */
public final class OpenverseSoundsAddOn implements AddOns.Server, AddOns.OpenApi {
    @Override public List<Map<String, Object>> searches() { return List.of(); }
    @Override public Response search(String via, Map<String, String> q) { return OpenverseSounds.search(q); }
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) { return Response.err(400, "not a search"); }

    @Override public Response ask(Request q) {
        if (q.is("GET", "openverse", "search")) return OpenverseSounds.search(q.query());
        if (q.is("POST", "openverse", "save")) return ApiState.withAlias(OpenverseSounds.save(q.body()), "audio", Store.AUDIO, q.body());
        if (q.is("GET", "openverse", "related") && !"images".equals(q.query().get(Keys.KIND))) return Openverse.related("audio", q.query(), OpenverseSounds::out);
        return null;
    }
}
