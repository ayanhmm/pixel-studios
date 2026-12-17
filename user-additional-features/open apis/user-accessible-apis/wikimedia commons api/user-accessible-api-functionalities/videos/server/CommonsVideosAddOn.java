package pixelstudios.addons.openapis.commons.videos;

import pixelstudios.addons.openapis.commons.CommonsSettings;
import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.addons.AddOns;
import pixelstudios.web.ApiState;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The Wikimedia Commons videos open API: its routes, and what Generate fetches from it. */
public final class CommonsVideosAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String VIDEOS = "wikimedia-commons-videos";

    @Override public Response ask(Request q) {
        if (q.is("GET", "commons", "search") && "video".equals(q.query().get(Keys.TYPE))) return Commons.search(q.query());
        if (q.is("POST", "videos", "commons")) return ApiState.withAlias(CommonsVideos.save(q.body()), "video", Store.VIDEOS, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES;
    static {
        List<Object> lic = List.of(List.of("free", "Free to use (CC0, public domain, CC BY)"), List.of("nocredit", "No credit needed"), List.of("cc0", "CC0 only"), List.of("pd", "Public domain only"), List.of("by", "CC BY only"), List.of("all", "All free, with share-alike"));
        SEARCHES = List.of(
            Util.obj(Keys.ID, VIDEOS, Keys.MEDIUM, "video", Keys.ORDER, 4, Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "shape", Keys.LABEL, "Shape", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("any", "Any shape"), List.of("tall", "Tall (for 9:16)"), List.of("wide", "Wide")), Keys.DEFAULT, "any"),
                    Util.obj(Keys.KEY, "license", Keys.LABEL, "Licence", Keys.TYPE, "select", Keys.CHOICES, lic, Keys.DEFAULT, "free"),
                    Util.obj(Keys.KEY, "quality", Keys.LABEL, "Keep at", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("360", "360p"), List.of("480", "480p"), List.of("720", "720p"), List.of("1080", "1080p"), List.of("original", "Original")), Keys.DEFAULT, "480", OpenApiKeys.TIP, "Its short side at most this: 360p or 480p is plenty for a blurred or darkened background."),
                    Util.obj(Keys.KEY, "start", Keys.LABEL, "From (s)", Keys.TYPE, "number", Keys.DEFAULT, "0"),
                    Util.obj(Keys.KEY, "length", Keys.LABEL, "Keep (s)", Keys.TYPE, "number", Keys.DEFAULT, "30", OpenApiKeys.TIP, "Only this much is kept: a background loops anyway."))));
    }

    /** Generate may download from this API's own server (its stand-in or mirror too), as its own Save does. */
    @Override public String server(String via) { return Commons.api(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from addresses.json (commonsVideosSite). */
    @Override public Map<String, Object> config() { return Map.of("commons_videos_site", CommonsSettings.videosSite()); }

    @Override public Map<String, String> starting(String via, String key) { return Map.of("type", "video"); }

    @Override public Map<String, String> fixed(String via) { return Map.of("type", "video"); }

    @Override public Response search(String via, Map<String, String> q) { return Commons.search(q); }

    /** A video is looked at as its smallest copy. */
    @Override public AddOns.Found file(String via, Map<String, Object> x) throws IOException {
        Map<String, Object> page;
        try { page = CommonsVideos.videoPage(Util.str(x, Keys.TITLE)); } catch (Net.PubError e) { throw new IOException("Wikimedia Commons: " + e.getMessage()); }
        Map<String, Object> info = page == null || Util.maps(page.get(OpenApiKeys.VIDEOINFO)).isEmpty() ? Util.obj() : Util.maps(page.get(OpenApiKeys.VIDEOINFO)).get(0);
        return new AddOns.Found(CommonsVideos.pick(info, "360"), Util.str(x, Keys.NAME), ".webm");
    }

    /** With the video search's quality, start and length. */
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> o) {
        return CommonsVideos.save(Util.obj(Keys.TITLE, Util.str(x, Keys.TITLE), Keys.QUALITY, Util.truthy(o, Keys.QUALITY) ? Util.str(o, Keys.QUALITY) : "480",
                Keys.START, Util.truthy(o, Keys.START) ? Util.str(o, Keys.START) : "0", Keys.LENGTH, Util.truthy(o, Keys.LENGTH) ? Util.str(o, Keys.LENGTH) : "30", Keys.Q, prompt, Keys.ALLOW, true));
    }
}
