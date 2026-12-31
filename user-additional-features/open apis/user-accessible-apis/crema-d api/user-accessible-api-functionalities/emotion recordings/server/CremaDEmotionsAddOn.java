package pixelstudios.addons.openapis.cremad.emotions;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.web.ApiState;
import java.util.List;
import java.util.Map;

/** The CREMA-D open API: its routes (it gives Generate nothing: Generate makes pictures and videos). */
public final class CremaDEmotionsAddOn implements AddOns.Server, AddOns.OpenApi {
    @Override public List<Map<String, Object>> searches() { return List.of(); }
    @Override public Response search(String via, Map<String, String> q) { return CremaDEmotions.search(q); }
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) { return Response.err(400, "not a search"); }

    @Override public Response ask(Request q) {
        if (q.is("GET", "crema-d", "search")) return CremaDEmotions.search(q.query());
        if (q.is("POST", "crema-d", "save")) return ApiState.withAlias(CremaDEmotions.save(q.body()), "audio", Store.AUDIO, q.body());
        return null;
    }
}
