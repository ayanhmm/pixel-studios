package pixelstudios.addons.voicestudio.web;

import pixelstudios.addons.voicestudio.api.SoundRecipeService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/**
 * 🔊 The routes of sound effects from recipes.
 *
 * Routes (in the voice studio add-on): {@code GET /api/voice-studio/sfx/starters} → {starters: [{id, name, about, recipe}],
 * sources, filters, limits}; {@code POST /api/voice-studio/sfx/render {recipe}} → {url, duration, recipe} (a preview);
 * {@code POST /api/voice-studio/sfx/save {recipe, name, tags?}} → {audio} (Catalog → Audios, kind "effect", tagged "sound
 * effect", the recipe kept as {@code recipe} to change it later).
 */
final class SoundRecipeRoutes {
    private final SoundRecipeService recipes;

    SoundRecipeRoutes(SoundRecipeService recipes) { this.recipes = recipes; }

    Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("sfx")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("starters")) return recipes.starters();
            if (!q.method().equals("POST")) return null;
            return switch (p.get(2)) {
                case "render" -> recipes.preview(q.body());
                case "save" -> recipes.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IOException e) { return Response.err(502, "The sound couldn't be made: " + e.getMessage()); }
    }
}
