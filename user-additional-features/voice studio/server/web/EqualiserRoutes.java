package pixelstudios.addons.voicestudio.web;

import pixelstudios.addons.voicestudio.api.EqualiserService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/**
 * 🎚 The equaliser's routes (2026-12-18).
 *
 * <p>Routes (in the voice studio add-on): {@code GET /api/voice-studio/eq} → {equalisers, types, limits};
 * {@code POST /api/voice-studio/eq/presets {id?, name, bands, gain}} → {equaliser, equalisers} (one of the owner's);
 * {@code DELETE /api/voice-studio/eq/presets/<id>} → {equalisers};
 * {@code POST /api/voice-studio/eq/render {audio | piece, eq, from?, length?}} → {url, duration, filters} (a preview);
 * {@code POST /api/voice-studio/eq/suggest {video | audio}} → {suggested, name, about, tried, before} (compared on its own voices; changes nothing);
 * {@code POST /api/voice-studio/eq/save {audio, eq, name, tags?}} → {audio} (a new Catalog audio of the same kind,
 * tagged "equalised", with {@code equalised: {from, eq, id?}} kept to make it again). An eq is a ready-made
 * equaliser's id, one of the owner's ids, or {bands, gain}.
 */
final class EqualiserRoutes {
    private final EqualiserService eq;

    EqualiserRoutes(EqualiserService eq) { this.eq = eq; }

    Response route(Request q) {
        List<String> p = q.parts();
        String m = q.method();
        try {
            if (p.size() == 2 && m.equals("GET")) return eq.list();
            if (p.size() == 4 && m.equals("DELETE") && p.get(2).equals("presets")) return eq.remove(p.get(3));
            if (p.size() != 3 || !m.equals("POST")) return null;
            return switch (p.get(2)) {
                case "presets" -> eq.keep(q.body());
                case "render" -> eq.preview(q.body());
                case "suggest" -> eq.suggest(q.body());
                case "save" -> eq.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IOException e) { return Response.err(502, "The equaliser couldn't do it: " + e.getMessage()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }
}
