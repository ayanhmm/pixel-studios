package pixelstudios.scenes;

import pixelstudios.catalog.Deliveries;
import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.store.StoreFiles;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.CameraMoves;
import pixelstudios.templates.TemplateScene;
import pixelstudios.templates.Templates;
import pixelstudios.voices.Voice;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
 * {@code on_screen_text}, {@code caption_text} (captions of its own instead of the narration; CaptionWords), {@code camera} (e.g. "slow push-in"), {@code length} (a hint in seconds; else the narration's
 * length) and {@code maker}: {@code render} (a template), {@code custom} (Claude writes the scene's code), {@code site}
 * (the project's video site, as now) or {@code site:<id>} (another site from Connections).
 *
 * <p><b>Each video and each project</b> may have: {@code language} (en | hi | hinglish), {@code voice}, {@code subtitles}
 * (words drawn on the video by the renderer; not a caption site), {@code template}, {@code music_mood}, and the
 * scene defaults {@code maker} and {@code camera}. A video's own value wins, else its project's, else the studio's
 * default; a scene's maker and camera win over the video's. Suggestions for the text ones are in
 * src/main/resources/configs/options/render-options.json (any text is allowed, so new voices and templates need no code change).
 */
public final class Scenes {
    private Scenes() {}

    /** What a scene has besides its idea (prompt). */
    public static final List<String> SCENE_KEYS = List.of("narration", "on_screen_text", "caption_text", "camera", "length", "maker", "emotion", "intensity", "speed", "pause_after", "lines", "emotions", "video_style", "video_style_settings", "direction", "emotion_sample", "time_marks");   // emotion…emotions: an expressive voice (see Voice; emotions: its own versions of dialogue deliveries); video_style…: the scene's own video style (2026-12-27); direction: how to say it, for voice models that act (2026-12-29); time_marks: named lists of times an add-on wrote (TimeMarks, 2026-12-30)
    public static final List<String> LANGUAGES = List.of("en", "hi", "hinglish");
    static final List<String> MAKERS = List.of("site", "render", "custom");

    private static Map<String, Object> options;

    /** Suggestions shown in the page (voices, templates, music moods, camera moves, languages). */
    public static synchronized Map<String, Object> options() {
        if (options == null) {
            options = StoreFiles.readJson(Config.options().resolve("render-options.json"), new LinkedHashMap<>());
            options.remove(Keys._NOTE);
        }
        return options;
    }

    /** Why a maker can't be used, or null: site, render, custom, or site:&lt;a generation or clipping site&gt;. */
    static String makerError(Object v) {
        String s = String.valueOf(v);
        if (MAKERS.contains(s)) return null;
        if (s.startsWith("site:")) {
            Map<String, Object> site = SiteData.allSites().get(s.substring(5));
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

    /** (2026-12-27) A video style (a project's, video's, scene's or template's): "" (the level above's), "none" (no style, even if the level above has one) or a style's
     *  id. Any id is kept, so a style that isn't installed (or comes later) keeps its place; the add-on draws it. */
    public static String styleError(Object v) {
        return v instanceof String s && (s.isEmpty() || s.matches("[a-z0-9][a-z0-9-]{0,59}")) ? null : "video_style must be none or a video style's id (small letters, digits and -)";
    }
    /** (2026-12-27) A video style's own settings: {name: text, number or true/false}, at most 40. */
    public static String styleSettingsError(Object v) {
        if (!(v instanceof Map<?, ?> m)) return "video_style_settings must be an object: {setting: value}";
        if (m.size() > 40) return "video_style_settings has at most 40 settings";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (!(e.getKey() instanceof String k) || !k.matches("[a-z0-9_]{1,40}")) return "video_style_settings: a setting's name is small letters, digits and _";
            Object x = e.getValue();
            if (!(x instanceof Number || x instanceof Boolean || x instanceof String s && s.length() <= 200)) return "video_style_settings." + k + " must be text (at most 200 characters), a number or true/false";
        }
        return null;
    }

    /** Checks a video's or project's settings (null = the level above's); the problem, or null. */
    public static String videoError(Map<String, Object> body) {
        for (String k : Records.VIDEO_KEYS) {
            if (!body.containsKey(k) || body.get(k) == null) continue;
            Object v = body.get(k);
            String bad = switch (k) {
                case "language" -> LANGUAGES.contains(String.valueOf(v)) || "".equals(v) ? null : "language must be en, hi or hinglish";
                case "subtitles" -> v instanceof Boolean ? null : "subtitles must be true or false";
                case "voice_style" -> "".equals(v) || Voice.STYLES.contains(String.valueOf(v)) ? null : "voice_style must be plain or expressive";
                case "maker" -> "".equals(v) ? null : makerError(v);
                case "template" -> "".equals(v) || TemplateNeeds.resolve(v) != null ? null : "No template called “" + v + "” (Catalog → Templates)";
                case "voice_volume" -> v instanceof Number n && n.doubleValue() >= 50 && n.doubleValue() <= 300 ? null : "voice_volume must be 50 to 300 (%)";
                case "loudness" -> List.of("off", "normal").contains(String.valueOf(v)) || "".equals(v) ? null : "loudness must be off or normal";
                case "equaliser" -> "".equals(v) || v instanceof String s && s.matches("[A-Za-z0-9_-]{1,80}") ? null : "equaliser must be off or an equaliser's id (the voice studio's equalisers)";
                case "video_checks" -> List.of("off", "on").contains(String.valueOf(v)) || "".equals(v) ? null : "video_checks must be off or on";
                case "auto_ducking" -> List.of("off", "on").contains(String.valueOf(v)) || "".equals(v) ? null : "auto_ducking must be off or on";
                case "video_style" -> styleError(v);
                case "video_style_settings" -> styleSettingsError(v);
                default -> text(body, k, 80);
            };
            if (bad != null) return bad;
        }
        return null;
    }

    /* Checks a scene's fields; the problem, or null. */
    /** A scene's name, prompt (its idea, also sent as visual) and description: at most this many characters. */
    public static final int MAX_NAME = 60, MAX_PROMPT = 2000, MAX_DESCRIPTION = 500, MAX_CAPTIONS = 1000;

    public static String sceneError(Map<String, Object> body) {
        String bad = text(body, "prompt", MAX_PROMPT);
        if (bad == null) bad = text(body, "visual", MAX_PROMPT);
        if (bad == null) bad = text(body, "description", MAX_DESCRIPTION);
        if (bad == null) bad = text(body, "narration", 3000);
        if (bad == null) bad = text(body, "on_screen_text", 300);
        if (bad == null) bad = text(body, "caption_text", MAX_CAPTIONS);
        if (bad == null) bad = text(body, "camera", 80);
        if (bad == null && body.get(Keys.LENGTH) != null) {
            if (!(body.get(Keys.LENGTH) instanceof Number) || Util.num(body, Keys.LENGTH) < 0.5 || Util.num(body, Keys.LENGTH) > 600) bad = "length must be 0.5 to 600 seconds";
        }
        if (bad == null && body.get(Keys.MAKER) != null && !"".equals(body.get(Keys.MAKER))) bad = makerError(body.get(Keys.MAKER));
        if (bad == null && body.get(Keys.VIDEO_STYLE) != null) bad = styleError(body.get(Keys.VIDEO_STYLE));
        if (bad == null && body.get(Keys.VIDEO_STYLE_SETTINGS) != null) bad = styleSettingsError(body.get(Keys.VIDEO_STYLE_SETTINGS));
        if (bad == null && body.containsKey(Keys.TIME_MARKS)) bad = TimeMarks.error(body.get(Keys.TIME_MARKS));
        if (bad == null) bad = Voice.sceneError(body);   // emotion, intensity, speed, pause_after, lines (an expressive voice)
        if (bad == null) bad = TemplateScene.sceneError(body);   // its template and the parts it changes
        return bad;
    }

    /** Puts a video's settings (or a project's) from body into target; null or "" takes the setting away. */
    public static void applyVideo(Map<String, Object> target, Map<String, Object> body) {
        for (String k : Records.VIDEO_KEYS) {
            if (!body.containsKey(k)) continue;
            Object v = body.get(k);
            if (v == null || (v instanceof String s && s.isBlank())) target.remove(k);
            else if (k.equals("template")) target.put(k, TemplateNeeds.resolve(v));   // a name is kept as the template's id
            else target.put(k, v instanceof String s ? s.strip() : v);
        }
    }

    /** Puts a scene's fields from body onto a clip; null or "" takes one away. */
    public static void applyScene(Map<String, Object> clip, Map<String, Object> body) {
        for (String k : SCENE_KEYS) {
            if (!body.containsKey(k)) continue;
            Object v = body.get(k);
            if (k.equals("length") && !(v instanceof Number n && clip.get(Keys.LENGTH) instanceof Number was && Math.abs(n.doubleValue() - was.doubleValue()) < 0.05))
                clip.remove(Keys.LENGTH_AUTO);   // changed by hand: making the voice again won't change it
            if (v == null || (v instanceof String s && s.isBlank())) clip.remove(k);
            else if (k.equals(Keys.EMOTIONS)) Deliveries.applyScene(clip, Util.map(v));
            else if (k.equals(Keys.TIME_MARKS)) { Map<String, Object> m = TimeMarks.clean(v); if (m == null) clip.remove(k); else clip.put(k, m); }
            else clip.put(k, v instanceof String s ? s.strip() : v);
        }
        TemplateScene.applyScene(clip, body);
    }


    /** A scene's maker and camera: its own, else the video's (which falls back to the project's). */
    public static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> v = Records.effective(Records.project(reel), reel);
        out.put(Keys.MAKER_EFFECTIVE, clip.get(Keys.MAKER) != null ? clip.get(Keys.MAKER) : v.get(Keys.MAKER));
        out.put(Keys.CAMERA_EFFECTIVE, clip.get(Keys.CAMERA) != null ? clip.get(Keys.CAMERA) : CameraMoves.isMove(v.get(Keys.CAMERA)) ? "" : v.get(Keys.CAMERA));   // (2026-12-27) the extra words: a default that is a move was given to the scene when it was made
        TemplateScene.addEffective(out, reel, clip, v);   // its template, the sound, and what the template still needs
    }

    /** A scene from a script or an API call: a line of text (the idea), or {visual|prompt, narration, characters,
     *  places, things, on_screen_text, camera, length, maker}. Returns the clip; names are in clip["_names"]
     *  ([{kind, name}]) until they're matched to story items. */
    public static Map<String, Object> clipFrom(Object o) {
        if (!(o instanceof Map<?, ?> mm)) return newClip(o == null ? "" : String.valueOf(o).strip());
        Map<String, Object> m = Util.map(mm);
        String idea = Util.str(m, Keys.VISUAL).isBlank() ? Util.str(m, Keys.PROMPT) : Util.str(m, Keys.VISUAL);
        Map<String, Object> clip = newClip(idea.strip());
        applyScene(clip, m);
        List<Object> names = new ArrayList<>();
        for (String[] kv : new String[][] {{"characters", "character"}, {"places", "place"}, {"things", "thing"}})
            for (Object n : namesOf(m.get(kv[0]))) names.add(Util.obj(Keys.KIND, kv[1], Keys.NAME, n));
        if (!names.isEmpty()) clip.put(Keys._NAMES, names);
        return clip;
    }

    public static List<Object> namesOf(Object v) {
        List<Object> out = new ArrayList<>();
        if (v instanceof String s) { for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip()); }
        else for (Object x : Util.list(v)) if (x != null && !String.valueOf(x).isBlank()) out.add(String.valueOf(x).strip());
        return out;
    }

    /** Checks the scenes in a list (strings or objects) and the story items of a new video; the problem, or null. */
    public static String scenesError(List<Object> prompts, Object storyItems) {
        if (prompts.size() > MAX_SCENES) return "A video has at most " + MAX_SCENES + " scenes.";   // (2026-12-02 #20h)
        int n = 0;
        for (Object o : prompts) {
            n++;
            if (o instanceof Map<?, ?> m) {
                String bad = sceneError(Util.map(m));
                if (bad != null) return "Scene " + n + ": " + bad;
            } else if (o != null && String.valueOf(o).length() > MAX_PROMPT) return "Scene " + n + ": prompt is at most " + MAX_PROMPT + " characters";
        }
        if (storyItems != null && !(storyItems instanceof List)) return "images must be a list of {kind, name, notes} (characters, places and things)";
        for (Object o : Util.list(storyItems)) {
            Map<String, Object> x = Util.map(o);
            if (Util.str(x, Keys.NAME).isBlank() || Util.str(x, Keys.NAME).length() > 60) return "Each image (a character, place or thing) needs a name of at most 60 characters";
            if (x.get(Keys.KIND) != null && !Story.KINDS.contains(Util.str(x, Keys.KIND))) return "An image's kind must be one of " + Story.KINDS;
            if (Util.str(x, Keys.NOTES).length() > 1000) return "An image's notes are at most 1000 characters";
        }
        return null;
    }

    /** A new video's story: its own items from story_items, and each scene's names matched to them, or to the
     *  project's common ones, or added as new items. The video becomes a story when it has any. */
    public static void linkStory(Map<String, Object> reel, Object storyItems) {
        List<Object> items = new ArrayList<>(Util.list(reel.get(Keys.IMAGES)));
        for (Object o : Util.list(storyItems)) {
            Map<String, Object> x = Util.map(o);
            if (find(items, Util.str(x, Keys.NAME)) != null || items.size() >= Story.MAX) continue;
            items.add(Util.obj(Keys.ID, Util.newId("s"), Keys.CREATED, Util.stamp(), Keys.IMAGE, "", Keys.KIND, Story.KINDS.contains(Util.str(x, Keys.KIND)) ? Util.str(x, Keys.KIND) : "character",
                    Keys.NAME, Util.str(x, Keys.NAME).strip(), Keys.NOTES, Util.str(x, Keys.NOTES).strip()));
        }
        List<Object> common = Util.list(Records.project(reel).get(Keys.IMAGES));
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            List<Object> refs = new ArrayList<>(Util.list(c.get(Keys.IMAGE_REFS)));
            for (Object n : Util.list(c.remove(Keys._NAMES))) {
                Map<String, Object> want = Util.map(n);
                Map<String, Object> hit = find(items, Util.str(want, Keys.NAME));
                if (hit == null) hit = find(common, Util.str(want, Keys.NAME));
                if (hit == null && items.size() < Story.MAX) {
                    hit = Util.obj(Keys.ID, Util.newId("s"), Keys.CREATED, Util.stamp(), Keys.IMAGE, "", Keys.KIND, Util.str(want, Keys.KIND), Keys.NAME, Util.str(want, Keys.NAME), Keys.NOTES, "");
                    items.add(hit);
                }
                if (hit != null && !refs.contains(Util.str(hit, Keys.ID))) refs.add(Util.str(hit, Keys.ID));
            }
            if (!refs.isEmpty()) c.put(Keys.IMAGE_REFS, refs);
        }
        if (!items.isEmpty()) reel.put(Keys.IMAGES, items);
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) Story.refsToImages(reel, c);   // the names become each scene's own pictures (its Images tab)
    }

    private static Map<String, Object> find(List<Object> items, String name) {
        String want = name.strip().toLowerCase(Locale.ROOT);
        for (Object o : items) if (Util.str(Util.map(o), Keys.NAME).strip().toLowerCase(Locale.ROOT).equals(want)) return Util.map(o);
        return null;
    }

    /** A scene in a script file, cleaned: a plain idea stays a line of text; anything more is an object. */
    public static Object cleanScene(Object o) {
        if (!(o instanceof Map<?, ?> mm)) { String p = o == null ? "" : String.valueOf(o).strip(); return p.isEmpty() ? null : p; }
        Map<String, Object> m = Util.map(mm), out = new LinkedHashMap<>();
        String idea = Util.str(m, Keys.VISUAL).isBlank() ? Util.str(m, Keys.PROMPT) : Util.str(m, Keys.VISUAL);
        out.put(Keys.VISUAL, idea.strip());
        for (String k : List.of("narration", "on_screen_text", "camera", "maker")) if (!Util.str(m, k).isBlank()) out.put(k, Util.str(m, k).strip());
        if (m.get(Keys.LENGTH) instanceof Number) out.put(Keys.LENGTH, m.get(Keys.LENGTH));
        for (String k : List.of("characters", "places", "things")) { List<Object> ns = namesOf(m.get(k)); if (!ns.isEmpty()) out.put(k, ns); }
        String tpl = TemplateNeeds.resolve(m.get(Keys.TEMPLATE));   // a template it names (unknown ones are left out)
        if (tpl != null) out.put(Keys.TEMPLATE, tpl);
        Map<String, Object> ov = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Util.map(m.get(Keys.OVERRIDES)).entrySet()) {
            String b = Templates.SLOTS.contains(e.getKey()) ? TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) : null;
            if (b != null) ov.put(e.getKey(), b);
        }
        if (!ov.isEmpty()) out.put(Keys.OVERRIDES, ov);
        if (out.size() == 1) return idea.isBlank() ? null : idea.strip();
        return out;
    }

    public static final int MAX_SCENES = 200;
    public static Map<String, Object> newClip(String prompt) {
        return Util.obj(Keys.ID, Util.newId("c"), Keys.PROMPT, prompt, Keys.STATUS, "new", Keys.ORIGINAL, "", Keys.ERROR, "");
    }
}
