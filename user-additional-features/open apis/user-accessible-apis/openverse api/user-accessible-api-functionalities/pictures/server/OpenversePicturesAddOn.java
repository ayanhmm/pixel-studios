package pixelstudios.addons.openapis.openverse.pictures;

import pixelstudios.addons.openapis.openverse.OpenverseSettings;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.openverse.Openverse;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The Openverse pictures open API: its routes, and what Generate fetches from it. */
public final class OpenversePicturesAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String PICTURES = "openverse-images";

    @Override public Response ask(Request q) {
        if (q.is("GET", "openverse", "images", "search")) return OpenversePictures.imageSearch(q.query());
        if (q.is("POST", "openverse", "images", "save")) return ApiState.withAlias(OpenversePictures.imageSave(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "openverse", "related") && "images".equals(q.query().get(Keys.KIND))) return Openverse.related("images", q.query(), OpenversePictures::imageOut);
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            Util.obj(Keys.ID, PICTURES, Keys.MEDIUM, "image", Keys.ORDER, 2, Keys.THINGS_ONLY, false, Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "category", Keys.LABEL, "Kind", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("", "Any"), List.of("photograph", "Photographs"), List.of("illustration", "Illustrations"), List.of("digitized_artwork", "Digitised artwork")), Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "aspect_ratio", Keys.LABEL, "Shape", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("", "Any shape"), List.of("tall", "Tall"), List.of("wide", "Wide"), List.of("square", "Square")), Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "size", Keys.LABEL, "Size", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("", "Any size"), List.of("small", "Small"), List.of("medium", "Medium"), List.of("large", "Large")), Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "transparent", Keys.LABEL, "Background-less only (for props)", Keys.TYPE, "check", Keys.DEFAULT, false),
                    Util.obj(Keys.KEY, "all", Keys.LABEL, "Other licences too (not only CC0, public domain, CC BY)", Keys.TYPE, "check", Keys.DEFAULT, false))));

    /** Generate may download from this API's own server (its stand-in or mirror too), as its own Save does. */
    @Override public String server(String via) { return Openverse.api(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from addresses.json (openverseSite). */
    @Override public Map<String, Object> config() { return Map.of("openverse_site", OpenverseSettings.site()); }

    @Override public Response search(String via, Map<String, String> q) { return OpenversePictures.imageSearch(q); }

    @Override public AddOns.Found file(String via, Map<String, Object> x) throws IOException {
        AddOns.Found f = AddOns.OpenApi.super.file(via, x);
        return new AddOns.Found(f.url(), Util.str(x, Keys.TITLE), f.ext());
    }

    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return OpenversePictures.imageSave(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.ALLOW, true));
    }
}
