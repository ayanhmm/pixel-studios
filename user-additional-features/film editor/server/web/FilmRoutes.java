package pixelstudios.addons.filmeditor.web;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.ReelEditService;
import pixelstudios.addons.filmeditor.api.ReelExportService;
import pixelstudios.addons.filmeditor.api.FilmProjectService;
import pixelstudios.addons.filmeditor.api.FilmFileService;
import java.util.List;

/**
 * 🎞 Film editor (2026-12-08, asked by the owner; an add-on: Pixel Studios/user-additional-features/film editor). A video
 * editor with a timeline: video tracks above, sound tracks below. Each piece can be trimmed, split, moved (a voice can run
 * on past its scene's cut into the next), faded, sped up or slowed down, and turned up or down. The owner's choices
 * (2026-12-08): the timeline shows each scene's video (with its own sound, which can be detached) and separate tracks
 * for voices, sound effects and music. Post-production edits are a separate <b>edit list</b>, so the scenes themselves
 * never change. A scene rebuilt later keeps its place and trims where they still fit. Exporting makes the edited video
 * the <b>Final video</b>, and the compiled one is kept beside it so you can switch back. On its own (start.sh) it edits
 * any video, sound and picture files from the Mac. ffmpeg does every export on this Mac: no paid API, no outside library.
 *
 * <p>An edit list (the "doc"): {name, w, h, loudness?: "normal", end_fade: 0–5 s,
 * tracks: [{id, kind: video | audio, name, mute?, lock?, hide?, duck?, volume? (0–200 %, every sound on it), opacity? (0–100 %,
 * a video track), color? (a label), size? (small | big), sync? (sync lock)}] (top to bottom as shown, video ones first),
 * items: [{id, track, src: {scene: cid} | {audio: id} | {image: id} | {video: id} | {media: id} | {frame: name}, name?,
 * at (s on the timeline), in (s into the source), len (s on the timeline), speed: 0.25–4, volume: 0–200 %, fade_in,
 * fade_out (s), mute? (a video piece's own sound off), loop? (sound), fit?: fit | fill (pictures), group? (moved
 * together), role?, src_len? (the source's length when it was placed)}], media: [{id, file, name, kind, duration}]
 * (files brought in from the Mac)}.
 *
 * <ul>
 * <li>{@code GET film-editor/reel/<rid>} → {doc, scenes, saved, post}: its edit list (the saved one, else one laid out as
 *     Compile joins it), after making each scene's piece ready (cropped, watermarked, trimmed, its own sound). Progress
 *     at {@code GET film-editor/progress/reel:<rid>}.</li>
 * <li>{@code POST film-editor/reel/<rid> {doc}} saves it; {@code DELETE} forgets it (back to how Compile lays it out).</li>
 * <li>{@code POST film-editor/reel/<rid>/export} → the edited video becomes the video's Final video; the compiled one
 *     is kept ({@code final_compiled}). {@code POST film-editor/reel/<rid>/use {edited: bool}} switches between them.</li>
 * <li>{@code GET/POST film-editor/projects}, {@code GET/POST/DELETE film-editor/projects/<id>},
 *     {@code POST film-editor/projects/<id>/export}: projects of its own (any files).</li>
 * <li>{@code POST film-editor/media?reel=|project=} (a file, header X-Filename) → {media}; {@code POST film-editor/frame
 *     {reel?|project?, src, t}} → {frame, url}: a still of that moment (for a freeze frame).</li>
 * </ul>
 */
public final class FilmRoutes {
    private final ReelEditService edits;
    private final ReelExportService exports;
    private final FilmProjectService projects;
    private final FilmFileService files;

    public FilmRoutes(ReelEditService edits, ReelExportService exports, FilmProjectService projects, FilmFileService files) {
        this.edits = edits;
        this.exports = exports;
        this.projects = projects;
        this.files = files;
    }

    // ------------------------------------------------------------ routes
    public Response route(Request q) throws Exception {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("film-editor")) return null;
        String m = q.method();
        if (p.size() == 3 && p.get(1).equals("progress") && m.equals("GET")) return Response.ok(FilmProgress.PROGRESS.getOrDefault(p.get(2), Util.obj(Keys.STATE, "idle")));
        if (p.size() >= 3 && p.get(1).equals("reel")) {
            String rid = p.get(2);
            if (p.size() == 3 && m.equals("GET")) return edits.open(rid);
            if (p.size() == 3 && m.equals("POST")) return edits.save(rid, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return edits.forget(rid);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return exports.export(rid);
            if (p.size() == 4 && p.get(3).equals("use") && m.equals("POST")) return exports.use(rid, Util.truthy(q.body(), Keys.EDITED));
            if (p.size() == 4 && p.get(3).equals("save") && m.equals("POST")) return exports.saveVersion(rid, q.body());   // (2026-12-08) a saved version
            if (p.size() == 5 && p.get(3).equals("saves") && m.equals("DELETE")) return exports.deleteVersion(rid, p.get(4));
            if (p.size() == 6 && p.get(3).equals("saves") && p.get(5).equals("reveal") && m.equals("POST")) return exports.revealVersion(rid, p.get(4));
        }
        if (p.size() == 2 && p.get(1).equals("projects")) {
            if (m.equals("GET")) return Response.ok(Util.obj(Keys.PROJECTS, projects.projects()));
            if (m.equals("POST")) return projects.create(q.body());
        }
        if (p.size() >= 3 && p.get(1).equals("projects")) {
            String id = p.get(2);
            if (!id.matches("fp-" + Util.ID_TAIL)) return Response.err(404, "No such project.");
            if (p.size() == 3 && m.equals("GET")) return projects.open(id);
            if (p.size() == 3 && m.equals("POST")) return projects.save(id, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return projects.delete(id);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return projects.export(id, q.body());
        }
        if (p.size() == 2 && p.get(1).equals("media") && m.equals("POST")) return files.upload(q);
        if (p.size() == 2 && p.get(1).equals("frame") && m.equals("POST")) return files.frame(q.body());
        return Response.err(404, "Not found");
    }
}
