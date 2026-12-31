package pixelstudios.imports;

import pixelstudios.store.Records;
import pixelstudios.scenes.Scenes;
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
            "background_music", "audio", "scenes_silent", "images", "videos", "elements", "voices", "emotions", "scenes");
    static final List<String> SETUP = new ArrayList<>(Records.VIDEO_KEYS);
    static { SETUP.add("sound"); }
    static final List<String> SCENE = new ArrayList<>(List.of("id", "name", "prompt", "description", "template", "overrides", "template_settings",
            "image_refs", "images", "bg", "edit", "crop", "brand", "voice_pick", "cast", "sfx", "elements", "voice_more"));
    static { SCENE.addAll(Scenes.SCENE_KEYS); }
    /** Other names a scene's fields may come under (an agent's script, the editor's words). */
    static final Map<String, String> SCENE_ALIASES = Map.of("visual", "prompt", "idea", "prompt", "note", "description", "in_scene", "image_refs",
            "pictures", "images", "story_refs", "image_refs");
}
