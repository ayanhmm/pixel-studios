package pixelstudios.addons.openapis.commons.pictures;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.addons.AddOns;
import pixelstudios.app.ApiState;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** The Wikimedia Commons pictures open API: its routes, and what Generate fetches from it. */
public final class CommonsPicturesAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String PICTURES = "wikimedia-commons";

    @Override public Resp ask(Req q) {
        if (q.is("GET", "commons", "search") && !"video".equals(q.query().get("type"))) return Commons.search(q.query());
        if (q.is("POST", "commons", "save")) return ApiState.withAlias(CommonsPictures.save(q.body()), "image", Store.IMAGES, q.body());
        if (q.is("GET", "commons", "depicts")) return CommonsPictures.depicts(q.query());   // Wikidata items by name, for depicts=
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES;
    static {
        List<Object> lic = List.of(List.of("free", "Free to use (CC0, public domain, CC BY)"), List.of("nocredit", "No credit needed"), List.of("cc0", "CC0 only"), List.of("pd", "Public domain only"), List.of("by", "CC BY only"), List.of("all", "All free, with share-alike"));
        SEARCHES = List.of(
            U.obj("id", PICTURES, "medium", "image", "order", 1, "things_only", false, "options", List.of(
                    U.obj("key", "type", "label", "Kind of file", "type", "select", "choices", List.of(List.of("any", "Any picture"), List.of("photo", "Photos (JPEG)"), List.of("png", "PNG pictures"), List.of("svg", "SVG drawings")), "default", "any"),
                    U.obj("key", "shape", "label", "Shape", "type", "select", "choices", List.of(List.of("any", "Any shape"), List.of("tall", "Tall (for 9:16)"), List.of("wide", "Wide"), List.of("square", "Square-ish")), "default", "any"),
                    U.obj("key", "license", "label", "Licence", "type", "select", "choices", lic, "default", "free"),
                    U.obj("key", "quality", "label", "Quality", "type", "select", "choices", List.of(List.of("", "Any"), List.of("quality", "Quality images"), List.of("featured", "Featured pictures")), "default", ""),
                    U.obj("key", "minw", "label", "At least (width px)", "type", "number", "default", ""),
                    U.obj("key", "minh", "label", "At least (height px)", "type", "number", "default", ""),
                    U.obj("key", "plain", "label", "Leave out diagrams, maps, charts and logos", "type", "check", "default", false),
                    U.obj("key", "transparent", "label", "Background-less only (for props)", "type", "check", "default", false))));
    }

    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from settings.txt (commonsSite). */
    @Override public Map<String, Object> config() { return Map.of("commons_site", Config.get("commonsSite")); }

    @Override public Map<String, String> starting(String via, String key) { return Map.of("type", key.equals("place") ? "photo" : "any", "shape", key.equals("place") ? "tall" : "any"); }

    @Override public Resp search(String via, Map<String, String> q) { return Commons.search(q); }

    /** No tall photo (and none was asked for): any picture. */
    @Override public String wider(String via, String key, Map<String, Object> opts) { return key.equals("place") && !opts.containsKey("type") && !opts.containsKey("shape") ? "any" : null; }

    @Override public Resp keep(String via, Map<String, Object> x, String prompt, Map<String, Object> opts) {
        return CommonsPictures.save(U.obj("title", U.str(x, "title"), "allow", true));
    }
}
