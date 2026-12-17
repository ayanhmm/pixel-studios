package pixelstudios.addons.openapis.lottiefiles.animations;

import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** The LottieFiles open API: its routes, and what Generate fetches from it (animations, for characters and things). */
public final class LottieAddOn implements AddOns.Server, AddOns.OpenApi {
    @Override public Response ask(Request q) {
        if (q.is("GET", "lottie", "search")) return Lottie.search(q.query());
        if (q.is("POST", "lottie", "save")) return ApiState.withAlias(Lottie.save(q.body()), "image", Store.IMAGES, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            Util.obj(Keys.ID, "lottiefiles", Keys.MEDIUM, "image", Keys.ORDER, 3, Keys.THINGS_ONLY, true, Keys.THINGS_ONLY_WHY, "LottieFiles animations are for characters and things", Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "sort", Keys.LABEL, "Order", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("best", "Best match"), List.of("downloads", "Most downloaded"), List.of("likes", "Most liked")), Keys.DEFAULT, "best"),
                    Util.obj(Keys.KEY, "maxkb", Keys.LABEL, "At most (KB)", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "minfps", Keys.LABEL, "At least (frames a second)", Keys.TYPE, "number", Keys.DEFAULT, ""))));

    /** Generate may download from this API's own server (its stand-in or mirror too), as its own Save does. */
    @Override public String server(String via) { return Lottie.api(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from addresses.json (lottieSite). */
    @Override public Map<String, Object> config() { return Map.of("lottie_site", LottieSettings.site()); }

    @Override public Response search(String via, Map<String, String> q) { return Lottie.search(q); }

    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return Lottie.save(Util.obj(Keys.ID, x.get(Keys.ID), Keys.ALLOW, true));
    }
}
