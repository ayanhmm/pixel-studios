package pixelstudios.ai;

import java.util.List;

/**
 * The roles a locally hosted model can have (2026-12-13, the owner: "only common code to access any model via addon should be
 * in core"). A role is what the studio asks of a model, never which model it is: each one's address on the model's host
 * and the Connections section it is shown in. The locally hosted models add-on keeps the models; the studio reaches one
 * by its role through {@link Models}.
 *
 * <p>A new role is one more line here (its id, its address, its section); the add-on and the page take it from there.
 */
public enum ModelRole {
    /** POST /speak {text, language?, voice?, speed?} → audio (wav or mp3). */
    VOICE("voice", "/speak", "audio"),
    /** POST /timings, the audio as the body, header X-Language → {words: [{word, start, end}], text}. */
    TIMING("timing", "/timings", "captions"),
    /** POST /render {html, width, height, fps, duration, files?} → video/mp4. */
    RENDER("render", "/render", "render"),
    /** POST /generate {prompt, width, height} → a PNG, or {images: [base64]}. */
    IMAGE("image", "/generate", "images"),
    /** POST /music {prompt, seconds?, instrumental?} → audio (2027-01-01: asked from an online model's card, Make). */
    MUSIC("music", "/music", "audio"),
    /** POST /score {kind, title, description, text, file, mime} → {score, scale?} or text with a number. */
    SCORE("score", "/score", "scoring"),
    /** POST /cutout, the picture as the body → a PNG on a see-through background (422: no subject). */
    CUTOUT("cutout", "/cutout", "background-removal"),
    /** POST /embed {texts: ["…"]} → {vectors: [[…], …]}, one per text, all one length (2026-12-13: the semantic search
     *  add-on asks it through {@link Embedders}; shown in AI agents → Semantic index, offered as no site). */
    EMBEDDER("embedder", "/embed", "semantic-index"),
    /** POST /make-video {prompt, image?, seconds?, resolution?, aspect?} → video/mp4 (2027-01-01: a video generator; asked from its
     *  card's Make, since a generated clip is a new video, not a scene the studio draws). */
    VIDEO_MAKER("video-maker", "/make-video", "video"),
    /** POST /clips {video_url, language?} → {clips: [{url, title, seconds, score?}]} (2027-01-01: cuts a long video into short
     *  ones; asked from its card). */
    CLIPPER("clipper", "/clips", "clipping"),
    /** Anything else (shown in Video, offered nowhere). */
    OTHER("other", "", "video");

    /** Its name in an entry's "role" and in the API. */
    public final String id;
    /** Where its host answers it (POST), or "" when the studio asks it nothing. */
    public final String path;
    /** The Connections section (site kind) it is shown in. */
    public final String section;

    ModelRole(String id, String path, String section) {
        this.id = id;
        this.path = path;
        this.section = section;
    }

    /** The role with this id, or null. */
    public static ModelRole of(String id) {
        for (ModelRole r : values()) if (r.id.equals(id)) return r;
        return null;
    }

    /** Every role's id, in order. */
    public static List<String> ids() {
        return java.util.Arrays.stream(values()).map(r -> r.id).toList();
    }

    /** The Connections section an entry of this role is shown in (Video for an unknown role). */
    public static String sectionOf(String id) {
        ModelRole r = of(id);
        return r == null ? OTHER.section : r.section;
    }
}
