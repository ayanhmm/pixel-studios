package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.AudioService;
import pixelstudios.catalog.api.ImageDetailsService;
import pixelstudios.catalog.api.ImageDrawingService;
import pixelstudios.catalog.api.ImageService;
import pixelstudios.catalog.api.LibraryTabsService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/** The /api/audio and /api/images routes. */
public final class MediaRoutes {
    private static LibraryTabsService tabs;
    private static AudioService audio;
    private static ImageService images;
    private static ImageDetailsService imageDetails;
    private static ImageDrawingService drawings;

    /** app.Main calls this before anything runs. */
    public static void use(LibraryTabsService tabs, AudioService audio, ImageService images, ImageDetailsService imageDetails, ImageDrawingService drawings) {
        MediaRoutes.tabs = tabs;
        MediaRoutes.audio = audio;
        MediaRoutes.images = images;
        MediaRoutes.imageDetails = imageDetails;
        MediaRoutes.drawings = drawings;
    }

    // ------------------------------------------------------------ /api/audio, /api/images
    public static Response route(Request q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty()) return null;
        if (parts.size() == 2 && parts.get(1).equals("tabs") && q.method().equals("POST") && tabs.hasTabs(parts.get(0)))   // the owner's tabs beside "All …"
            return tabs.save(parts.get(0), q.body().get(Keys.TABS));
        if (parts.get(0).equals("audio")) return audioRoute(q);
        if (parts.get(0).equals("images")) return imageRoute(q);
        return null;
    }

    private static Response audioRoute(Request q) throws IOException {
        List<String> parts = q.parts();
        if (q.is("POST", "audio", "upload")) return audio.upload(q.upload(), q.filename(), q.query());   // raw file, header X-Filename; ?name=&kind=music|voice
        if (q.is("POST", "audio", "suggest")) return audio.suggest(q.body());   // (2026-12-11) sound effects at a scene's spoken words
        if (parts.size() != 2) return null;
        String id = parts.get(1);
        if (q.method().equals("POST")) return audio.edit(id, q.body());
        if (q.method().equals("DELETE")) return audio.delete(id, "1".equals(q.query().get(pixelstudios.util.Keys.FORCE)));
        return audio.unanswered(id);
    }

    private static Response imageRoute(Request q) throws IOException {
        List<String> parts = q.parts();
        if (q.is("POST", "images", "upload")) return images.upload(q.upload(), q.filename(), q.query());
        if (q.is("POST", "images", "code")) return images.addCode(q.body());   // SVG drawn in code, pasted: {name, svg, tags?}
        if (parts.size() == 3 && parts.get(2).equals("svg") && q.method().equals("POST")) return drawings.changeSvg(parts.get(1), q.body());   // its drawing changed (the drawing desk, 2026-12-01)
        if (parts.size() == 3 && parts.get(2).equals("crop") && q.method().equals("POST")) return drawings.crop(parts.get(1), q.body());   // cut a see-through picture's empty margins (2026-12-01)
        if (parts.size() != 2) return null;
        String id = parts.get(1);
        if (q.method().equals("POST")) return imageDetails.edit(id, q.body());
        if (q.method().equals("DELETE")) return images.delete(id, "1".equals(q.query().get(pixelstudios.util.Keys.FORCE)));
        return images.unanswered(id);
    }
}
