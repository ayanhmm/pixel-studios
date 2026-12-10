package pixelstudios.addons.openapis.commons.videos;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.commons.Commons;
import pixelstudios.addons.AddOns;
import pixelstudios.app.ApiState;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The Wikimedia Commons videos open API: its routes, and what Generate fetches from it. */
public final class CommonsVideosAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String VIDEOS = "wikimedia-commons-videos";

    @Override public Resp ask(Req q) {
        if (q.is("GET", "commons", "search") && "video".equals(q.query().get("type"))) return Commons.search(q.query());
        if (q.is("POST", "videos", "commons")) return ApiState.withAlias(CommonsVideos.save(q.body()), "video", Store.VIDEOS, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES;
    static {
        List<Object> lic = List.of(List.of("free", "Free to use (CC0, public domain, CC BY)"), List.of("nocredit", "No credit needed"), List.of("cc0", "CC0 only"), List.of("pd", "Public domain only"), List.of("by", "CC BY only"), List.of("all", "All free, with share-alike"));
        SEARCHES = List.of(
            U.obj("id", VIDEOS, "medium", "video", "order", 4, "options", List.of(
                    U.obj("key", "shape", "label", "Shape", "type", "select", "choices", List.of(List.of("any", "Any shape"), List.of("tall", "Tall (for 9:16)"), List.of("wide", "Wide")), "default", "any"),
                    U.obj("key", "license", "label", "Licence", "type", "select", "choices", lic, "default", "free"),
                    U.obj("key", "quality", "label", "Keep at", "type", "select", "choices", List.of(List.of("360", "360p"), List.of("480", "480p"), List.of("720", "720p"), List.of("1080", "1080p"), List.of("original", "Original")), "default", "480", "tip", "Its short side at most this: 360p or 480p is plenty for a blurred or darkened background."),
                    U.obj("key", "start", "label", "From (s)", "type", "number", "default", "0"),
                    U.obj("key", "length", "label", "Keep (s)", "type", "number", "default", "30", "tip", "Only this much is kept: a background loops anyway."))));
    }

    @Override public List<Map<String, Object>> searches() { return SEARCHES; }

    /** (code review 2026-12-08 #47) its website for the page's link, from settings.txt (commonsVideosSite). */
    @Override public Map<String, Object> config() { return Map.of("commons_videos_site", Config.get("commonsVideosSite")); }

    @Override public Map<String, String> starting(String via, String key) { return Map.of("type", "video"); }

    @Override public Map<String, String> fixed(String via) { return Map.of("type", "video"); }

    @Override public Resp search(String via, Map<String, String> q) { return Commons.search(q); }

    /** A video is looked at as its smallest copy. */
    @Override public AddOns.Found file(String via, Map<String, Object> x) throws IOException {
        Map<String, Object> page;
        try { page = CommonsVideos.videoPage(U.str(x, "title")); } catch (Net.PubError e) { throw new IOException("Wikimedia Commons: " + e.getMessage()); }
        Map<String, Object> info = page == null || U.maps(page.get("videoinfo")).isEmpty() ? U.obj() : U.maps(page.get("videoinfo")).get(0);
        return new AddOns.Found(CommonsVideos.pick(info, "360"), U.str(x, "name"), ".webm");
    }

    /** With the video search's quality, start and length. */
    @Override public Resp keep(String via, Map<String, Object> x, String prompt, Map<String, Object> o) {
        return CommonsVideos.save(U.obj("title", U.str(x, "title"), "quality", U.truthy(o, "quality") ? U.str(o, "quality") : "480",
                "start", U.truthy(o, "start") ? U.str(o, "start") : "0", "length", U.truthy(o, "length") ? U.str(o, "length") : "30", "q", prompt, "allow", true));
    }
}
