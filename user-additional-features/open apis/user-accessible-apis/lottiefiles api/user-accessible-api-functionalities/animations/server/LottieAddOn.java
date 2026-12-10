package pixelstudios.addons.openapis.lottiefiles.animations;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.app.ApiState;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** The LottieFiles open API: its routes, and what Generate fetches from it (animations, for characters and things). */
public final class LottieAddOn implements AddOns.Server, AddOns.OpenApi {
    @Override public Resp ask(Req q) {
        if (q.is("GET", "lottie", "search")) return Lottie.search(q.query());
        if (q.is("POST", "lottie", "save")) return ApiState.withAlias(Lottie.save(q.body()), "image", Store.IMAGES, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            U.obj("id", "lottiefiles", "medium", "image", "order", 3, "things_only", true, "things_only_why", "LottieFiles animations are for characters and things", "options", List.of(
                    U.obj("key", "sort", "label", "Order", "type", "select", "choices", List.of(List.of("best", "Best match"), List.of("downloads", "Most downloaded"), List.of("likes", "Most liked")), "default", "best"),
                    U.obj("key", "maxkb", "label", "At most (KB)", "type", "number", "default", ""),
                    U.obj("key", "minfps", "label", "At least (frames a second)", "type", "number", "default", ""))));

    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from settings.txt (lottieSite). */
    @Override public Map<String, Object> config() { return Map.of("lottie_site", Config.get("lottieSite")); }

    @Override public Resp search(String via, Map<String, String> q) { return Lottie.search(q); }

    @Override public Resp keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return Lottie.save(U.obj("id", x.get("id"), "allow", true));
    }
}
