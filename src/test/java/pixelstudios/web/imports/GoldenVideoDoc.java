package pixelstudios.web.imports;

import testsupport.helpers.JsonValue;

/** golden_f2: the video document, with every kind of mistake in it. */
final class GoldenVideoDoc {
    private GoldenVideoDoc() {}

    private static JsonValue o(Object... pairs) { return JsonValue.obj(pairs); }
    private static JsonValue a(Object... items) { return JsonValue.arr(items); }

    /** thirdClip is the id of the target video's third scene. */
    static JsonValue make(GoldenF2Tests.Made m, String thirdClip) {
        String sky = m.sky().str("id"), hero = m.hero().str("id"), tune = m.tune().str("id");
        JsonValue tracks = a(o("track", "Gf2 Pop", "volume", 80), o("track", "No such sound"));
        for (int i = 0; i < 8; i++) tracks.add(o("id", tune));
        JsonValue doc = o("format", "something-else", "version", 9, "title", "Gf2 Imported", "script", "Hello there.", "stage", "script", "project", "x", "wat", 1, "voice", "hf_beta",
                "setup", o("language", "hinglish", "subtitles", "on", "template", "Story crd", "colour", "red", "sound", "No such block", "music_mood", 7),
                "templates", a("Talking character", "Story card", "Storry card", "Zzqx nothing", "talking-character"),
                "videos", a(o("name", "Gf2 Sky card", "notes", "the sky", "video", "Gf2 Sky", "gen", o("prompt", "x", "via", "kling")),
                        o("name", "Gf2 Gen card", "gen", o("prompt", "clouds", "via", "wikimedia-commons-videos"), "id", "v-doc1"),
                        o("name", "Gf2 Lost card", "video", "No such clip"), o("video", "Gf2 Sky"),
                        "Gf2 Sky", "No such clip", sky),
                "captions", "loud", "crop", o("top", 95), "brand", o("mark", "nope"),
                "background_music", o("track", "Gf2 Tun", "volume", 10),
                "audio", o("clip_volume", 50, "tracks", tracks));
        doc.put("images", images(hero));
        doc.put("scenes", scenes(m, thirdClip));
        return doc;
    }

    private static JsonValue images(String hero) {
        return a(
                o("name", "Mira", "kind", "character", "notes", "red scarf", "picture", "gf2 hero"),
                o("name", "Ghost", "kind", "ghost", "picture", "Nothing like it"),
                o("name", "Twins", "kind", "thing", "picture", "Gf2 Twin"),
                o("name", "Skip me", "picture", "Zzqx nothing"),
                "Just a name", 7, o("name", "  "), o("name", "L".repeat(70), "kind", "place", "notes", "n".repeat(1100)),
                o("id", "s-docplace", "name", "Doc place", "kind", "place", "picture", "Gf2 Scape", "gen", o("prompt", "a hill", "via", "wikimedia-commons")),
                o("name", "Bad gen", "kind", "thing", "gen", o("prompt", "x", "via", "kling")),
                o("name", "Gf2 Common", "kind", "character", "picture", hero));
    }

    private static JsonValue scenes(GoldenF2Tests.Made m, String thirdClip) {
        JsonValue things = a("Gf2 Prop", "Gf2 Twin", "Missing pic");
        for (int i = 0; i < 29; i++) things.add("Gf2 Prop");
        return a(
                o("id", thirdClip, "visual", "third, changed", "narration", "Namaste", "in_scene", a("Mira", "Stranger", "Gf2 Common"), "length", 9999,
                        "name", "N".repeat(200), "description", 5, "sparkle", true, "template", "Talkng character", "overrides", o("nope-slot", "nope-block"),
                        "template_settings", o("zz", 1), "edit", o("start", 5, "end", 1), "crop", "x", "brand", o("mark", "nope"),
                        "cast", o("characters", "x"), "sfx", a(o("audio", "Gf2 Pop", "when", "start"), o("audio", "No such fx", "when", "end")),
                        "voice_pick", "Kid", "emotion", "sad", "intensity", 9),
                o("id", "c-nothere", "prompt", "x".repeat(5000), "images", o("place", "Doc place", "characters", a("Mira", "s-docplace", "Gf2 Hero"), "things", things,
                                "thing_sizes", a(10, 300, "x", 100), "morphs", o("place", o("blur", 99)), "layers", o("sky", o()), "sparkles", 1),
                        "bg", o("video", "Gf2 Gen card", "start", 1), "voice_pick", "same", "sfx", "x", "cast", null, "characters", a("Gf2 Common"), "places", "Doc place"),
                o("images", o("place", m.hero().get("id"), "characters", "Mira", "layers", o("characters.0", o("x", 20, "rotate", -8)),
                                "morphs", o("place", o("brightness", -35, "blur", 3))),
                        "bg", o("video", "No such clip", "start", 2), "voice_pick", "Nobody", "overrides", "x", "template", "story-card", "edit", o("start", 0.5), "crop", o("top", 3),
                        "brand", o("off", true), "sfx", null, "prompt", null, "lines", "x"),
                o("images", "x", "bg", "x", "pictures", null, "voice_pick", null, "story_refs", "Mira", "idea", "an idea", "note", "a note"),
                o("bg", o("video", "Gf2 Sky card"), "images", o("place", "Gf2 Scape", "things", "Gf2 Prop")),
                "a new scene, just its idea",
                7,
                o("bg", null, "images", null, "template", "", "name", "Short"));
    }
}
