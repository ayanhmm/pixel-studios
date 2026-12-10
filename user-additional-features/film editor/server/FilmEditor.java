package pixelstudios.addons.filmeditor;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.filmeditor.export.FilmExport;
import pixelstudios.addons.filmeditor.projects.FilmFiles;
import pixelstudios.addons.filmeditor.projects.FilmProjects;
import pixelstudios.addons.filmeditor.reel.FilmReelOpenSave;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 🎞 Film editor (2026-12-08, asked by Ayan; an add-on: Pixel Studios/user-additional-features/film editor). A video
 * editor with a timeline: video tracks above, sound tracks below. Each piece can be trimmed, split, moved (a voice can run
 * on past its scene's cut into the next), faded, sped up or slowed down, and turned up or down. Ayan's choices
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
public final class FilmEditor {
    private FilmEditor() {}

    public static final int MAX_TRACKS = 24, MAX_ITEMS = 400, MAX_MEDIA = 200;
    /** (2026-12-08, Ayan's track functions) a track's colour label and height */
    public static final List<String> COLORS = List.of("red", "orange", "yellow", "green", "teal", "blue", "purple", "pink"), SIZES = List.of("small", "big");
    public static final double MAX_SECONDS = 1800;
    public static final Set<String> IMAGE_EXT = Set.of(".png", ".jpg", ".jpeg", ".webp");
    public static final Map<String, Map<String, Object>> PROGRESS = new ConcurrentHashMap<>();
    /** What's exporting or saving now ("reel:<id>", "project:<id>"): taken with add (one at a time) and only removed by
     *  whoever took it (code review 2026-12-08 #13: opening the editor used to clear the guard, so two exports ran at once). */
    public static final Set<String> BUSY = ConcurrentHashMap.newKeySet();

    public static Path home() { return Config.UD.resolve("film-editor"); }
    public static Path space(String key) { return home().resolve(key); }   // a project's folder, or "video-<rid>" for a studio video's files
    public static Path reelDoc(Map<String, Object> reel) { return VideoDao.dir(reel).resolve("post-production.json"); }
    public static Path reelPieces(Map<String, Object> reel) { return VideoDao.dir(reel).resolve("post-production"); }
    public static String url(Path f) { return "user-data/" + UserData.relative(f); }

    // ------------------------------------------------------------ routes
    static Resp route(Req q) throws Exception {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("film-editor")) return null;
        String m = q.method();
        if (p.size() == 3 && p.get(1).equals("progress") && m.equals("GET")) return Resp.ok(PROGRESS.getOrDefault(p.get(2), U.obj(Keys.STATE, "idle")));
        if (p.size() >= 3 && p.get(1).equals("reel")) {
            String rid = p.get(2);
            if (p.size() == 3 && m.equals("GET")) return FilmReelOpenSave.openReel(rid);
            if (p.size() == 3 && m.equals("POST")) return FilmReelOpenSave.saveReel(rid, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return FilmReelOpenSave.forgetReel(rid);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return FilmExport.exportReel(rid);
            if (p.size() == 4 && p.get(3).equals("use") && m.equals("POST")) return FilmExport.use(rid, U.truthy(q.body(), Keys.EDITED));
            if (p.size() == 4 && p.get(3).equals("save") && m.equals("POST")) return FilmExport.saveVersion(rid, q.body());   // (2026-12-08) a saved version
            if (p.size() == 5 && p.get(3).equals("saves") && m.equals("DELETE")) return FilmExport.deleteVersion(rid, p.get(4));
            if (p.size() == 6 && p.get(3).equals("saves") && p.get(5).equals("reveal") && m.equals("POST")) return FilmExport.revealVersion(rid, p.get(4));
        }
        if (p.size() == 2 && p.get(1).equals("projects")) {
            if (m.equals("GET")) return Resp.ok(U.obj(Keys.PROJECTS, FilmProjects.projects()));
            if (m.equals("POST")) return FilmProjects.newProject(q.body());
        }
        if (p.size() >= 3 && p.get(1).equals("projects")) {
            String id = p.get(2);
            if (!id.matches("fp-[0-9a-f]{6}")) return Resp.err(404, "No such project.");
            if (p.size() == 3 && m.equals("GET")) return FilmProjects.openProject(id);
            if (p.size() == 3 && m.equals("POST")) return FilmProjects.saveProject(id, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return FilmProjects.deleteProject(id);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return FilmProjects.exportProject(id, q.body());
        }
        if (p.size() == 2 && p.get(1).equals("media") && m.equals("POST")) return FilmFiles.upload(q);
        if (p.size() == 2 && p.get(1).equals("frame") && m.equals("POST")) return FilmFiles.frame(q.body());
        return Resp.err(404, "Not found");
    }
}
