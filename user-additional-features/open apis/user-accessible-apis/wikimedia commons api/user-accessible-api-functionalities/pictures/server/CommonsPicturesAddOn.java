package pixelstudios.addons.openapis.commons.pictures;

import pixelstudios.addons.openapis.commons.CommonsSettings;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** The Wikimedia Commons pictures open API: its routes, and what Generate fetches from it. */
public final class CommonsPicturesAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String PICTURES = "wikimedia-commons";

    @Override public Response ask(Request q) {
        if (q.is("GET", "commons", "search") && !"video".equals(q.query().get(Keys.TYPE))) return Commons.search(q.query());
        if (q.is("POST", "commons", "save")) return ApiState.withAlias(CommonsPictures.save(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "commons", "depicts")) return CommonsPictures.depicts(q.query());   // Wikidata items by name, for depicts=
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES;
    static {
        List<Object> lic = List.of(List.of("free", "Free to use (CC0, public domain, CC BY)"), List.of("nocredit", "No credit needed"), List.of("cc0", "CC0 only"), List.of("pd", "Public domain only"), List.of("by", "CC BY only"), List.of("all", "All free, with share-alike"));
        SEARCHES = List.of(
            Util.obj(Keys.ID, PICTURES, Keys.MEDIUM, "image", Keys.ORDER, 1, Keys.THINGS_ONLY, false, Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "type", Keys.LABEL, "Kind of file", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("any", "Any picture"), List.of("photo", "Photos (JPEG)"), List.of("png", "PNG pictures"), List.of("svg", "SVG drawings")), Keys.DEFAULT, "any"),
                    Util.obj(Keys.KEY, "shape", Keys.LABEL, "Shape", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("any", "Any shape"), List.of("tall", "Tall (for 9:16)"), List.of("wide", "Wide"), List.of("square", "Square-ish")), Keys.DEFAULT, "any"),
                    Util.obj(Keys.KEY, "license", Keys.LABEL, "Licence", Keys.TYPE, "select", Keys.CHOICES, lic, Keys.DEFAULT, "free"),
                    Util.obj(Keys.KEY, "quality", Keys.LABEL, "Quality", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("", "Any"), List.of("quality", "Quality images"), List.of("featured", "Featured pictures")), Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "minw", Keys.LABEL, "At least (width px)", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "minh", Keys.LABEL, "At least (height px)", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "plain", Keys.LABEL, "Leave out diagrams, maps, charts and logos", Keys.TYPE, "check", Keys.DEFAULT, false),
                    Util.obj(Keys.KEY, "transparent", Keys.LABEL, "Background-less only (for props)", Keys.TYPE, "check", Keys.DEFAULT, false))));
    }

    /** Generate may download from this API's own server (its stand-in or mirror too), as its own Save does. */
    @Override public String server(String via) { return Commons.api(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from addresses.json (commonsSite). */
    @Override public Map<String, Object> config() { return Map.of("commons_site", CommonsSettings.site()); }

    @Override public Map<String, String> starting(String via, String key) { return Map.of("type", key.equals("place") ? "photo" : "any", "shape", key.equals("place") ? "tall" : "any"); }

    @Override public Response search(String via, Map<String, String> q) { return Commons.search(q); }

    /** No tall photo (and none was asked for): any picture. */
    @Override public String wider(String via, String key, Map<String, Object> opts) { return key.equals("place") && !opts.containsKey(Keys.TYPE) && !opts.containsKey(Keys.SHAPE) ? "any" : null; }

    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return CommonsPictures.save(Util.obj(Keys.TITLE, Util.str(x, Keys.TITLE), Keys.ALLOW, true));
    }
}
