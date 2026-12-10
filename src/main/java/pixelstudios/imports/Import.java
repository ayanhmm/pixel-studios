package pixelstudios.imports;

import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.scenes.Scenes;
import pixelstudios.videos.Model;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A whole video as one JSON document (the video editor's ⤓ Import and ⤒ Export; the format is described, field by
 * field, in static/video-format.json): its title, script, setup, templates, background music and audio, captions,
 * crop and watermark, its images (characters, places and things) and every scene with all it has.
 *
 * <p>{@code GET /reels/<rid>/export} gives the document. {@code POST /reels/<rid>/import {doc, apply?, choices?, mode?,
 * remove_extra?}} checks it and, with {@code apply: true}, puts it into the video. Nothing in the document is trusted:
 * every part is checked with the same checks the editor uses, and what can't be used becomes an <b>issue</b> with a
 * default fix (leave it out, add an image without its picture, use the nearest name…) and other choices; the same
 * {@code choices: {issue id: choice}} on the apply call picks them. Names are matched to your images, audio, templates
 * and blocks (exactly, then ignoring case, then by the start of the name); an image a scene uses is added to the
 * video's images when it isn't one of the video's or project's yet, so the editor offers it.
 *
 * <p>Fields left out stay as they are; {@code null} clears one. {@code mode: "update"} (the default) puts each scene into
 * the scene with its {@code id}, else into the next scene in order, and adds the rest; {@code "append"} adds them all
 * after the video's scenes. {@code remove_extra: true} removes the video's scenes the document doesn't have (they go to
 * Recently deleted).
 */
public final class Import {
    private Import() {}

    static final String FORMAT = "pixel-studios-video";
    public static final int VERSION = 1, MAX_CHARS = 2_000_000;
    static final List<String> TOP = List.of("format", "version", "exported", "title", "script", "setup", "templates", "captions", "crop", "brand",
            "background_music", "audio", "images", "videos", "elements", "voices", "scenes");
    static final List<String> SETUP = new ArrayList<>(Records.VIDEO_KEYS);
    static { SETUP.add("sound"); }
    static final List<String> SCENE = new ArrayList<>(List.of("id", "name", "prompt", "description", "template", "overrides", "template_settings",
            "image_refs", "images", "bg", "edit", "crop", "brand", "voice_pick", "cast", "sfx", "elements", "voice_more"));
    static { SCENE.addAll(Scenes.SCENE_KEYS); }
    /** Other names a scene's fields may come under (an agent's script, the editor's words). */
    static final Map<String, String> SCENE_ALIASES = Map.of("visual", "prompt", "idea", "prompt", "note", "description", "in_scene", "image_refs",
            "pictures", "images", "story_refs", "image_refs");

    /** A video document as sent: the object (doc), or what's wrong with it (error). */
    record Pasted(Map<String, Object> doc, Resp error) {}

    /** body.doc, which is the document itself or its text as pasted. */
    static Pasted pasted(Object doc) {
        if (doc instanceof String s) {   // the text as pasted
            if (s.length() > MAX_CHARS) return new Pasted(null, Resp.err(400, "That's too long to be a video (over 2 MB)."));
            try { doc = Json.parse(s); } catch (RuntimeException e) { return new Pasted(null, Resp.err(400, "That isn't JSON: " + e.getMessage())); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return new Pasted(null, Resp.err(400, "doc must be a JSON object: a video (see the format: /video-format.json)"));
        return new Pasted(U.map(dm), null);
    }

    public static Resp route(Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.equals(List.of("export")) && q.method().equals("GET")) return Resp.ok(ImportExport.export(reel));
        if (!sub.equals(List.of("import")) || !q.method().equals("POST")) return null;
        Map<String, Object> body = q.body();
        Pasted pasted = pasted(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        String mode = U.truthy(body, "mode") ? U.str(body, "mode") : "update";
        if (!List.of("update", "append").contains(mode)) return Resp.err(400, "mode must be update or append");
        ImportRun.Run run = new ImportRun.Run(reel, pasted.doc(), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply")), mode, Boolean.TRUE.equals(body.get("remove_extra")));
        run.go();
        Map<String, Object> out = U.obj("ok", true, "applied", run.apply, "summary", run.summary, "issues", run.issues);
        if (run.apply) out.put("reel", Model.reelOut(reel));
        return Resp.ok(out);
    }
}
