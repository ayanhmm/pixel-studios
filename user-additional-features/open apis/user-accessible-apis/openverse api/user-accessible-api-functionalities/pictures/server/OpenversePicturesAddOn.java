package pixelstudios.addons.openapis.openverse.pictures;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.openverse.Openverse;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The Openverse pictures open API: its routes, and what Generate fetches from it. */
public final class OpenversePicturesAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String PICTURES = "openverse-images";

    @Override public Resp ask(Req q) {
        if (q.is("GET", "openverse", "images", "search")) return OpenversePictures.imageSearch(q.query());
        if (q.is("POST", "openverse", "images", "save")) return ApiState.withAlias(OpenversePictures.imageSave(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "openverse", "related") && "images".equals(q.query().get("kind"))) return Openverse.related("images", q.query(), OpenversePictures::imageOut);
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            U.obj("id", PICTURES, "medium", "image", "order", 2, "things_only", false, "options", List.of(
                    U.obj("key", "category", "label", "Kind", "type", "select", "choices", List.of(List.of("", "Any"), List.of("photograph", "Photographs"), List.of("illustration", "Illustrations"), List.of("digitized_artwork", "Digitised artwork")), "default", ""),
                    U.obj("key", "aspect_ratio", "label", "Shape", "type", "select", "choices", List.of(List.of("", "Any shape"), List.of("tall", "Tall"), List.of("wide", "Wide"), List.of("square", "Square")), "default", ""),
                    U.obj("key", "size", "label", "Size", "type", "select", "choices", List.of(List.of("", "Any size"), List.of("small", "Small"), List.of("medium", "Medium"), List.of("large", "Large")), "default", ""),
                    U.obj("key", "transparent", "label", "Background-less only (for props)", "type", "check", "default", false),
                    U.obj("key", "all", "label", "Other licences too (not only CC0, public domain, CC BY)", "type", "check", "default", false))));

    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from settings.txt (openverseSite). */
    @Override public Map<String, Object> config() { return Map.of("openverse_site", Config.get("openverseSite")); }

    @Override public Resp search(String via, Map<String, String> q) { return OpenversePictures.imageSearch(q); }

    @Override public AddOns.Found file(String via, Map<String, Object> x) throws IOException {
        AddOns.Found f = AddOns.OpenApi.super.file(via, x);
        return new AddOns.Found(f.url(), U.str(x, "title"), f.ext());
    }

    @Override public Resp keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return OpenversePictures.imageSave(U.obj("id", U.str(x, "id"), "allow", true));
    }
}
