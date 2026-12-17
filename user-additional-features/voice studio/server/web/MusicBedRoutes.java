package pixelstudios.addons.voicestudio.web;

import pixelstudios.addons.voicestudio.api.MusicBedService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/**
 * 🎼 The music beds' routes.
 *
 * <p>Routes (in the voice studio add-on): {@code GET /api/voice-studio/music/moods} → {moods, keys, instruments, limits};
 * {@code POST /api/voice-studio/music/render {settings}} → {url, duration, settings, rms_db, peak_db} (a preview);
 * {@code POST /api/voice-studio/music/save {settings, name, tags?}} → {audio} (Catalog → Audios, kind "music", tagged
 * "music bed", with its {@code music} settings kept to make it again).
 */
final class MusicBedRoutes {
    private final MusicBedService beds;

    MusicBedRoutes(MusicBedService beds) { this.beds = beds; }

    Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("music")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("moods")) return beds.moods();
            if (!q.method().equals("POST")) return null;
            return switch (p.get(2)) {
                case "abc" -> beds.readTune(q.body());   // (2026-12-09) read a tune's ABC text and say what is in it
                case "render" -> beds.preview(q.body());
                case "save" -> beds.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IOException e) { return Response.err(502, "The music bed couldn't be made: " + e.getMessage()); }
    }
}
