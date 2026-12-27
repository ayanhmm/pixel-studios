package pixelstudios.addons.openapis.nasa.videos;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.addons.openapis.nasa.Nasa;
import pixelstudios.addons.openapis.nasa.NasaSettings;
import pixelstudios.catalog.Videos;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import pixelstudios.web.ApiState;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The NASA videos open API: its routes, and what Generate fetches from it. */
public final class NasaVideosAddOn implements AddOns.Server, AddOns.OpenApi {
    static final String VIDEOS = "nasa-videos";

    @Override public Response ask(Request q) {
        if (q.is("GET", "nasa", "videos", "search")) return search(VIDEOS, q.query());
        if (q.is("GET", "nasa", "videos", "sizes")) return NasaVideoFiles.sizes(q.query().get(Keys.ID), Videos.QUALITIES);
        if (q.is("POST", "nasa", "videos", "save")) return ApiState.withAlias(NasaVideos.save(q.body()), "video", Store.VIDEOS, q.body());
        return null;
    }

    private static final List<Map<String, Object>> SEARCHES = List.of(
            Util.obj(Keys.ID, VIDEOS, Keys.MEDIUM, "video", Keys.ORDER, 6, Keys.OPTIONS, List.of(
                    Util.obj(Keys.KEY, "from", Keys.LABEL, "From year", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "to", Keys.LABEL, "To year", Keys.TYPE, "number", Keys.DEFAULT, ""),
                    Util.obj(Keys.KEY, "quality", Keys.LABEL, "Keep at", Keys.TYPE, "select", Keys.CHOICES, List.of(List.of("360", "360p"), List.of("480", "480p"), List.of("720", "720p"), List.of("1080", "1080p")), Keys.DEFAULT, "360", OpenApiKeys.TIP, "Its short side at most this. 360p downloads NASA's small copy; 480p and 720p its medium one."),
                    Util.obj(Keys.KEY, "start", Keys.LABEL, "From (s)", Keys.TYPE, "number", Keys.DEFAULT, "0"),
                    Util.obj(Keys.KEY, "length", Keys.LABEL, "Keep (s)", Keys.TYPE, "number", Keys.DEFAULT, "30", OpenApiKeys.TIP, "Only this much is kept: a background loops anyway."))));

    /** Generate may download from NASA's file server (its stand-in too), as its own Save does. */
    @Override public String server(String via) { return NasaSettings.files(); }
    @Override public List<Map<String, Object>> searches() { return SEARCHES; }
    @Override public Map<String, Object> config() { return Map.of("nasa_site", NasaSettings.site()); }
    @Override public Response search(String via, Map<String, String> q) { return Nasa.search(q, "video", (item, out) -> { }); }

    /** A video is looked at as its smallest copy. */
    @Override public AddOns.Found file(String via, Map<String, Object> x) throws IOException {
        try {
            Map<String, String> files = NasaVideoFiles.of(Nasa.id(x.get(Keys.ID)));
            return new AddOns.Found(files.getOrDefault("mobile", files.getOrDefault(NasaVideoFiles.pick(files, "360"), "")), Util.str(x, Keys.NAME), ".mp4");
        } catch (Net.PubError e) { throw new IOException("NASA's library: " + e.getMessage()); }
    }

    /** With the search's quality, start and length. What someone else owns is never fetched: Generate has nobody to ask. */
    @Override public Response keep(String via, Map<String, Object> x, String prompt, Map<String, Object> o) {
        return NasaVideos.save(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.QUALITY, Util.truthy(o, Keys.QUALITY) ? Util.str(o, Keys.QUALITY) : "360",
                Keys.START, Util.truthy(o, Keys.START) ? Util.str(o, Keys.START) : "0", Keys.LENGTH, Util.truthy(o, Keys.LENGTH) ? Util.str(o, Keys.LENGTH) : "30", Keys.Q, prompt));
    }
}
