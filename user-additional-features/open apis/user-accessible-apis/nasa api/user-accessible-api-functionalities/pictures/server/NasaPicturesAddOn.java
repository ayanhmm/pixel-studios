package pixelstudios.addons.openapis.nasa.pictures;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.openapis.nasa.Nasa;
import pixelstudios.addons.openapis.nasa.NasaSettings;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.web.ApiState;
import java.util.List;
import java.util.Map;

/** The NASA pictures open API: its routes, and what Generate fetches from it. */
public final class NasaPicturesAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String PICTURES = "nasa-pictures";

    @Override public Response ask(Request q) {
        if (q.is("GET", "nasa", "pictures", "search")) return search(PICTURES, q.query());
        if (q.is("POST", "nasa", "pictures", "save")) return ApiState.withAlias(NasaPictures.save(q.body()), "image", Store.IMAGES, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            Util.obj(Keys.ID, PICTURES, Keys.MEDIUM, "image", Keys.ORDER, 5, Keys.THINGS_ONLY, false, Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "shape", Keys.LABEL, "Shape", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("any", "Any shape"), List.of("tall", "Tall (for 9:16)"), List.of("wide", "Wide"), List.of("square", "Square-ish")), Keys.DEFAULT, "any"),
                    Util.obj(Keys.KEY, "from", Keys.LABEL, "From year", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "to", Keys.LABEL, "To year", Keys.TYPE, "number", Keys.DEFAULT, ""))));

    /** Generate may download from NASA's file server (its stand-in too), as its own Save does. */
    @Override public String server(String via) { return NasaSettings.files(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }
    @Override public Map<String, Object> config() { return Map.of("nasa_site", NasaSettings.site()); }
    @Override public Response search(String via, Map<String, String> q) { return Nasa.search(q, "image", NasaPictures::best); }

    /** What someone else owns is never fetched: Generate has nobody to ask. */
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return NasaPictures.save(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.Q, prompt));
    }
}
