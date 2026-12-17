package pixelstudios.addons.voicestudio.web;

import pixelstudios.addons.voicestudio.api.SfxrService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/**
 * 📝 The routes of sounds written as sfxr text.
 *
 * <p>Routes (voice studio add-on): {@code GET /api/voice-studio/sfxr/presets} → {presets: [{id, name, about}], parameters: [{name,
 * min, max, neutral}]}; {@code POST /api/voice-studio/sfxr/make {preset, seed?}} → {params} (a random sound of that kind, as
 * sfxr's generators draw them); {@code POST /api/voice-studio/sfxr/render {params}} → {url, duration, params};
 * {@code POST /api/voice-studio/sfxr/save {params, name, tags?}} → {audio} (Catalog → Audios, kind "effect", tagged "sound effect"
 * and "sfxr", the parameters kept as {@code sfxr}).
 */
final class SfxrRoutes {
    private final SfxrService sounds;

    SfxrRoutes(SfxrService sounds) { this.sounds = sounds; }

    Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfxr")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("presets")) return sounds.presets();
            if (!q.method().equals("POST")) return null;
            return switch (p.get(2)) {
                case "make" -> sounds.make(q.body());
                case "render" -> sounds.preview(q.body());
                case "save" -> sounds.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IOException e) { return Response.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }
}
