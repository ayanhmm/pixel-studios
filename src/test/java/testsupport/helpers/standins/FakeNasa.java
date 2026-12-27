package testsupport.helpers.standins;

import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A stand-in for NASA's Image and Video Library: its search, a video's list of files, and the files. As the real one does,
 * it writes file addresses with http, another host and spaces in them, and says whose an item is only in its description.
 */
public final class FakeNasa extends StandIn {
    /** Every request, as "METHOD address". */
    public static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());
    /** What a HEAD says each copy of a video weighs, in bytes. */
    public static final Map<String, Long> BYTES = Map.of("mobile", 1_500_000L, "small", 7_400_000L, "medium", 15_400_000L, "large", 20_700_000L, "orig", 4_362_488_290L);
    public static final String LAUNCH = "Launch Day #2", COMET = "PIA18154", NEBULA = "PIA14417", TIFF = "GSFC_big";

    private static JsonValue picture(String id, String title, String about, String who, JsonValue... links) {
        return JsonValue.obj("href", "https://images-assets.nasa.gov/image/" + id + "/collection.json",
                "data", JsonValue.arr(JsonValue.obj("nasa_id", id, "title", title, "description", about, "secondary_creator", who, "media_type", "image", "date_created", "2011-08-10T21:00:09Z")),
                "links", JsonValue.arr((Object[]) links));
    }

    private static JsonValue link(String id, String file, String rel, int w, int h, long size) {
        return JsonValue.obj("href", "http://somewhere-else.example/image/" + id + "/" + id + file, "rel", rel, "render", "image", "width", w, "height", h, "size", size);
    }

    private static List<JsonValue> pictures() {
        return List.of(
                picture(NEBULA, "The Dumbbell Nebula", "Seen by the <b>Spitzer</b> telescope.", "NASA/JPL-Caltech", link(NEBULA, "~thumb.jpg", "preview", 640, 320, 54_000),
                        link(NEBULA, "~large.jpg", "alternate", 1920, 960, 300_000), link(NEBULA, "~orig.jpg", "canonical", 5600, 2800, 9_000_000)),
                picture(COMET, "A comet from its lander", "The first view. Copyright: ESA/Rosetta/Philae/CIVA", "", link(COMET, "~thumb.jpg", "preview", 640, 320, 54_000)),
                picture(TIFF, "A tall tower", "Not copyrighted. Photo courtesy of NASA.", "Ana Painter", link(TIFF, "~thumb.jpg", "preview", 320, 640, 40_000),
                        link(TIFF, "~medium.jpg", "alternate", 640, 1280, 90_000), JsonValue.obj("href", "https://images-assets.nasa.gov/image/x/x~orig.tif", "rel", "canonical", "render", "image")));
    }

    private static JsonValue video() {
        return JsonValue.obj("data", JsonValue.arr(JsonValue.obj("nasa_id", LAUNCH, "title", "Launch day", "description", "A rocket leaves.\nMusic courtesy of Universal Production Music", "photographer", "N/A", "media_type", "video", "date_created", "2023-05-07T00:00:00Z")),
                "links", JsonValue.arr(JsonValue.obj("href", "https://images-assets.nasa.gov/video/" + LAUNCH + "/" + LAUNCH + "~thumb.jpg", "rel", "preview", "render", "image", "width", 300, "height", 168),
                        JsonValue.obj("href", "https://images-assets.nasa.gov/video/x.srt", "rel", "captions")));
    }

    private static JsonValue answer(List<JsonValue> items) {
        return JsonValue.obj("collection", JsonValue.obj("items", items, "metadata", JsonValue.obj("total_hits", items.size())));
    }

    @Override public void handle(Request r) {
        SEEN.add(r.method() + " " + r.full());
        Map<String, String> q = r.query();
        String p = Text.unquote(r.path());
        if (p.equals("/api/search")) {
            if (q.containsKey("nasa_id")) {
                List<JsonValue> all = new ArrayList<>(pictures());
                all.add(video());
                r.send(answer(all.stream().filter(i -> i.get("data").get(0).str("nasa_id").equals(q.get("nasa_id"))).toList()));
            } else if (q.get("q").equals("refused")) r.send(JsonValue.obj("reason", "Maximum number of search results have been displayed."), 400);
            else if (q.get("q").equals("zzz")) r.send(answer(List.of()));
            else r.send(answer(q.get("media_type").equals("video") ? List.of(video()) : pictures()));
        } else if (p.equals("/api/asset/" + LAUNCH)) {
            List<JsonValue> files = new ArrayList<>();
            for (String c : List.of("~orig.mp4", "~large.mp4", "~medium.mp4", "~mobile.mp4", "~preview.mp4", "~small.mp4", ".srt", "~thumb.jpg"))
                files.add(JsonValue.obj("href", "http://images-assets.nasa.gov/video/" + LAUNCH + "/" + LAUNCH + c));
            files.add(JsonValue.obj("href", "http://images-assets.nasa.gov/video/" + LAUNCH + "/metadata.json"));
            r.send(JsonValue.obj("collection", JsonValue.obj("items", files)));
        } else if (p.endsWith("/metadata.json")) r.send(JsonValue.obj("QuickTime:Duration", "0:00:30", "QuickTime:ImageWidth", 1920, "QuickTime:ImageHeight", 1080));
        else if (p.startsWith("/video/") && p.endsWith(".mp4")) {
            long size = BYTES.get(p.substring(p.lastIndexOf('~') + 1, p.length() - 4));
            if (r.method().equals("HEAD")) r.size(size);
            else if (size > 1_000_000_000L) r.size(size);   // the original: only its size is told, nobody should read on
            else r.bytes(FakeCommons.VIDEO, "video/mp4");
        } else if (p.startsWith("/image/")) r.bytes(FakeCommons.PNG, "image/jpeg");
        else r.send(JsonValue.obj("reason", "No AssetDB records"), 404);
    }
}
