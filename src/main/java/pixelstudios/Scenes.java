package pixelstudios;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a video needs to be <b>made by the studio</b> (voice, word timings and a rendered scene) as well as on a video site.
 *
 * <p><b>Each scene</b> (a clip) may have: {@code narration} (the words spoken in it: Hindi, English or Hinglish),
 * its {@code prompt} (what's shown, the "visual"), {@code story_refs} (its characters, places and things),
 * {@code on_screen_text}, {@code camera} (e.g. "slow push-in"), {@code length} (a hint in seconds; else the narration's
 * length) and {@code maker}: {@code render} (a template), {@code custom} (Claude writes the scene's code), {@code site}
 * (the project's video site, as now) or {@code site:<id>} (another site from Connections).
 *
 * <p><b>Each video and each project</b> may have: {@code language} (en | hi | hinglish), {@code voice}, {@code subtitles}
 * (words drawn on the video by the renderer; not a caption site), {@code template}, {@code music_mood}, and the
 * scene defaults {@code maker} and {@code camera}. A video's own value wins, else its project's, else the studio's
 * default; a scene's maker and camera win over the video's. Suggestions for the text ones are in
 * defaults/render-options.json (any text is allowed, so new voices and templates need no code change).
 */
final class Scenes {
    private Scenes() {}

    /** Settings a video has, each defaulting to its project's. */
    /** (2026-12-02, asked by the script session for Ayan: the narrator came out at about -27 dB) voice_volume: how loud the
     *  scenes' voices are mixed, 50–300 %; loudness: "off" or "normal" (the finished sound levelled to about -16 LUFS). */
    static final List<String> VIDEO_KEYS = List.of("language", "voice", "subtitles", "template", "music_mood", "maker", "camera", "voice_style", "voice_model", "voice_volume", "loudness");
    /** What a scene has besides its idea (prompt). */
    static final List<String> SCENE_KEYS = List.of("narration", "on_screen_text", "camera", "length", "maker", "emotion", "intensity", "speed", "pause_after", "lines");   // the last five: an expressive voice (see Voice)
    static final List<String> LANGUAGES = List.of("en", "hi", "hinglish");
    static final List<String> MAKERS = List.of("site", "render", "custom");
    static final Map<String, Object> DEFAULTS = U.obj("language", "", "voice", "", "subtitles", null, "template", "", "music_mood", "", "maker", "site", "camera", "", "voice_style", "plain", "voice_model", "", "voice_volume", 100.0, "loudness", "off");

    private static Map<String, Object> options;

    /** Suggestions shown in the page (voices, templates, music moods, camera moves, languages). */
    static synchronized Map<String, Object> options() {
        if (options == null) {
            Map<String, Object> m = null;
            try { m = Json.parse(Files.readString(Config.DEFAULTS.resolve("render-options.json"))) instanceof Map<?, ?> x ? U.map(x) : null; }
            catch (java.io.IOException | RuntimeException ignored) { /* none */ }
            options = m == null ? new LinkedHashMap<>() : m;
            options.remove("_note");
        }
        return options;
    }

    /** Why a maker can't be used, or null: site, render, custom, or site:&lt;a generation or clipping site&gt;. */
    static String makerError(Object v) {
        String s = String.valueOf(v);
        if (MAKERS.contains(s)) return null;
        if (s.startsWith("site:")) {
            Map<String, Object> site = Config.allSites().get(s.substring(5));
            if (site != null && List.of("video", "clipping", "render").contains(Config.siteKind(site))) return null;
            return "maker '" + s + "': no such video site in Connections";
        }
        return "maker must be render, custom, site, or site:<site id>";
    }

    private static String text(Map<String, Object> body, String k, int max) {
        Object v = body.get(k);
        if (v == null) return null;
        if (!(v instanceof String s)) return k + " must be text";
        return s.length() > max ? k + " is at most " + max + " characters" : null;
    }

    /** Checks a video's or project's settings (null = the level above's); the problem, or null. */
    static String videoError(Map<String, Object> body) {
        for (String k : VIDEO_KEYS) {
            if (!body.containsKey(k) || body.get(k) == null) continue;
            Object v = body.get(k);
            String bad = switch (k) {
                case "language" -> LANGUAGES.contains(String.valueOf(v)) || "".equals(v) ? null : "language must be en, hi or hinglish";
                case "subtitles" -> v instanceof Boolean ? null : "subtitles must be true or false";
                case "voice_style" -> "".equals(v) || Voice.STYLES.contains(String.valueOf(v)) ? null : "voice_style must be plain or expressive";
                case "maker" -> "".equals(v) ? null : makerError(v);
                case "template" -> "".equals(v) || Templates.resolve(v) != null ? null : "No template called “" + v + "” (Catalog → Templates)";
                case "voice_volume" -> v instanceof Number n && n.doubleValue() >= 50 && n.doubleValue() <= 300 ? null : "voice_volume must be 50 to 300 (%)";
                case "loudness" -> List.of("off", "normal").contains(String.valueOf(v)) || "".equals(v) ? null : "loudness must be off or normal";
                default -> text(body, k, 80);
            };
            if (bad != null) return bad;
        }
        return null;
    }

    /** Checks a scene's fields; the problem, or null. */
    /** A scene's name, prompt (its idea, also sent as visual) and description: at most this many characters. */
    static final int MAX_NAME = 60, MAX_PROMPT = 2000, MAX_DESCRIPTION = 500;

    static String sceneError(Map<String, Object> body) {
        String bad = text(body, "prompt", MAX_PROMPT);
        if (bad == null) bad = text(body, "visual", MAX_PROMPT);
        if (bad == null) bad = text(body, "description", MAX_DESCRIPTION);
        if (bad == null) bad = text(body, "narration", 3000);
        if (bad == null) bad = text(body, "on_screen_text", 300);
        if (bad == null) bad = text(body, "camera", 80);
        if (bad == null && body.get("length") != null) {
            if (!(body.get("length") instanceof Number) || U.num(body, "length") < 0.5 || U.num(body, "length") > 600) bad = "length must be 0.5 to 600 seconds";
        }
        if (bad == null && body.get("maker") != null && !"".equals(body.get("maker"))) bad = makerError(body.get("maker"));
        if (bad == null) bad = Voice.sceneError(body);   // emotion, intensity, speed, pause_after, lines (an expressive voice)
        if (bad == null) bad = Templates.sceneError(body);   // its template and the parts it changes
        return bad;
    }

    /** Puts a video's settings (or a project's) from body into target; null or "" takes the setting away. */
    static void applyVideo(Map<String, Object> target, Map<String, Object> body) {
        for (String k : VIDEO_KEYS) {
            if (!body.containsKey(k)) continue;
            Object v = body.get(k);
            if (v == null || (v instanceof String s && s.isBlank())) target.remove(k);
            else if (k.equals("template")) target.put(k, Templates.resolve(v));   // a name is kept as the template's id
            else target.put(k, v instanceof String s ? s.strip() : v);
        }
    }

    /** Puts a scene's fields from body onto a clip; null or "" takes one away. */
    static void applyScene(Map<String, Object> clip, Map<String, Object> body) {
        for (String k : SCENE_KEYS) {
            if (!body.containsKey(k)) continue;
            Object v = body.get(k);
            if (k.equals("length") && !(v instanceof Number n && clip.get("length") instanceof Number was && Math.abs(n.doubleValue() - was.doubleValue()) < 0.05))
                clip.remove("length_auto");   // changed by hand: making the voice again won't change it
            if (v == null || (v instanceof String s && s.isBlank())) clip.remove(k);
            else clip.put(k, v instanceof String s ? s.strip() : v);
        }
        Templates.applyScene(clip, body);
    }

    /** What applies to a video: its own settings, else its project's, else the studio's defaults. */
    static Map<String, Object> effective(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : VIDEO_KEYS) {
            Object v = reel != null && reel.get(k) != null ? reel.get(k) : project != null && project.get(k) != null ? project.get(k) : DEFAULTS.get(k);
            out.put(k, v);
        }
        return out;
    }

    /** A scene's maker and camera: its own, else the video's (which falls back to the project's). */
    static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> v = effective(Model.project(reel), reel);
        out.put("maker_effective", clip.get("maker") != null ? clip.get("maker") : v.get("maker"));
        out.put("camera_effective", clip.get("camera") != null ? clip.get("camera") : v.get("camera"));
        Templates.addEffective(out, reel, clip, v);   // its template, the sound, and what the template still needs
    }

    /** A scene from a script or an API call: a line of text (the idea), or {visual|prompt, narration, characters,
     *  places, things, on_screen_text, camera, length, maker}. Returns the clip; names are in clip["_names"]
     *  ([{kind, name}]) until they're matched to story items. */
    static Map<String, Object> clipFrom(Object o) {
        if (!(o instanceof Map<?, ?> mm)) return Api.newClip(o == null ? "" : String.valueOf(o).strip());
        Map<String, Object> m = U.map(mm);
        String idea = U.str(m, "visual").isBlank() ? U.str(m, "prompt") : U.str(m, "visual");
        Map<String, Object> clip = Api.newClip(idea.strip());
        applyScene(clip, m);
        List<Object> names = new ArrayList<>();
        for (String[] kv : new String[][] {{"characters", "character"}, {"places", "place"}, {"things", "thing"}})
            for (Object n : namesOf(m.get(kv[0]))) names.add(U.obj("kind", kv[1], "name", n));
        if (!names.isEmpty()) clip.put("_names", names);
        return clip;
    }

    static List<Object> namesOf(Object v) {
        List<Object> out = new ArrayList<>();
        if (v instanceof String s) { for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip()); }
        else for (Object x : U.list(v)) if (x != null && !String.valueOf(x).isBlank()) out.add(String.valueOf(x).strip());
        return out;
    }

    /** Checks the scenes in a list (strings or objects) and the story items of a new video; the problem, or null. */
    static String scenesError(List<Object> prompts, Object storyItems) {
        if (prompts.size() > Import.MAX_SCENES) return "A video has at most " + Import.MAX_SCENES + " scenes.";   // (2026-12-02 #20h)
        int n = 0;
        for (Object o : prompts) {
            n++;
            if (o instanceof Map<?, ?> m) {
                String bad = sceneError(U.map(m));
                if (bad != null) return "Scene " + n + ": " + bad;
            } else if (o != null && String.valueOf(o).length() > MAX_PROMPT) return "Scene " + n + ": prompt is at most " + MAX_PROMPT + " characters";
        }
        if (storyItems != null && !(storyItems instanceof List)) return "images must be a list of {kind, name, notes} (characters, places and things)";
        for (Object o : U.list(storyItems)) {
            Map<String, Object> x = U.map(o);
            if (U.str(x, "name").isBlank() || U.str(x, "name").length() > 60) return "Each image (a character, place or thing) needs a name of at most 60 characters";
            if (x.get("kind") != null && !Story.KINDS.contains(U.str(x, "kind"))) return "An image's kind must be one of " + Story.KINDS;
            if (U.str(x, "notes").length() > 1000) return "An image's notes are at most 1000 characters";
        }
        return null;
    }

    /** A new video's story: its own items from story_items, and each scene's names matched to them, or to the
     *  project's common ones, or added as new items. The video becomes a story when it has any. */
    static void linkStory(Map<String, Object> reel, Object storyItems) {
        List<Object> items = new ArrayList<>(U.list(reel.get("images")));
        for (Object o : U.list(storyItems)) {
            Map<String, Object> x = U.map(o);
            if (find(items, U.str(x, "name")) != null || items.size() >= Story.MAX) continue;
            items.add(U.obj("id", U.newId("s"), "created", U.stamp(), "image", "", "kind", Story.KINDS.contains(U.str(x, "kind")) ? U.str(x, "kind") : "character",
                    "name", U.str(x, "name").strip(), "notes", U.str(x, "notes").strip()));
        }
        List<Object> common = U.list(Model.project(reel).get("images"));
        for (Map<String, Object> c : U.maps(reel.get("clips"))) {
            List<Object> refs = new ArrayList<>(U.list(c.get("image_refs")));
            for (Object n : U.list(c.remove("_names"))) {
                Map<String, Object> want = U.map(n);
                Map<String, Object> hit = find(items, U.str(want, "name"));
                if (hit == null) hit = find(common, U.str(want, "name"));
                if (hit == null && items.size() < Story.MAX) {
                    hit = U.obj("id", U.newId("s"), "created", U.stamp(), "image", "", "kind", U.str(want, "kind"), "name", U.str(want, "name"), "notes", "");
                    items.add(hit);
                }
                if (hit != null && !refs.contains(U.str(hit, "id"))) refs.add(U.str(hit, "id"));
            }
            if (!refs.isEmpty()) c.put("image_refs", refs);
        }
        if (!items.isEmpty()) reel.put("images", items);
        for (Map<String, Object> c : U.maps(reel.get("clips"))) Story.refsToImages(reel, c);   // the names become each scene's own pictures (its Images tab)
    }

    private static Map<String, Object> find(List<Object> items, String name) {
        String want = name.strip().toLowerCase(Locale.ROOT);
        for (Object o : items) if (U.str(U.map(o), "name").strip().toLowerCase(Locale.ROOT).equals(want)) return U.map(o);
        return null;
    }

    /** A scene in a script file, cleaned: a plain idea stays a line of text; anything more is an object. */
    static Object cleanScene(Object o) {
        if (!(o instanceof Map<?, ?> mm)) { String p = o == null ? "" : String.valueOf(o).strip(); return p.isEmpty() ? null : p; }
        Map<String, Object> m = U.map(mm), out = new LinkedHashMap<>();
        String idea = U.str(m, "visual").isBlank() ? U.str(m, "prompt") : U.str(m, "visual");
        out.put("visual", idea.strip());
        for (String k : List.of("narration", "on_screen_text", "camera", "maker")) if (!U.str(m, k).isBlank()) out.put(k, U.str(m, k).strip());
        if (m.get("length") instanceof Number) out.put("length", m.get("length"));
        for (String k : List.of("characters", "places", "things")) { List<Object> ns = namesOf(m.get(k)); if (!ns.isEmpty()) out.put(k, ns); }
        String tpl = Templates.resolve(m.get("template"));   // a template it names (unknown ones are left out)
        if (tpl != null) out.put("template", tpl);
        Map<String, Object> ov = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : U.map(m.get("overrides")).entrySet()) {
            String b = Templates.SLOTS.contains(e.getKey()) ? Templates.resolveBlock(e.getKey(), e.getValue()) : null;
            if (b != null) ov.put(e.getKey(), b);
        }
        if (!ov.isEmpty()) out.put("overrides", ov);
        if (out.size() == 1) return idea.isBlank() ? null : idea.strip();
        return out;
    }
}
