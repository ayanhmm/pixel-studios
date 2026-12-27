package pixelstudios.addons.openapis.ambientcg.materials;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.web.ApiState;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** The ambientCG materials open API (2026-12-27): its routes. GET ambientcg/materials/search, POST ambientcg/materials/save. */
public final class AmbientCgMaterialsAddOn implements AddOns.Server, AddOns.OpenApi {
    @Override public Response ask(Request q) {
        if (q.is("GET", "ambientcg", "materials", "search")) return AmbientCgMaterials.search(q.query());
        if (q.is("POST", "ambientcg", "materials", "save")) return ApiState.withAlias(AmbientCgMaterials.save(q.body()), "image", Store.IMAGES, q.body());
        return null;
    }

    /** Not one of Generate's sources: a material is picked by hand, for the 3D player's Surface. */
    @Override public List<Map<String, Object>> searches() { return List.of(); }
    @Override public Response search(String via, Map<String, String> q) { return AmbientCgMaterials.search(q); }
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) { return AmbientCgMaterials.save(Map.of(Keys.ID, Util.str(x, Keys.ID))); }
    @Override public String server(String via) { return AmbientCgMaterials.api(); }
}
