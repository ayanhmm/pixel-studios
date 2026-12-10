package pixelstudios.imports;

import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.videos.Model;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.videos.AudioMix;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One import: the video's own settings, voices, cards, looks and music. */
final class ImportVideoSteps {
    // ---- the video's own settings: one request with every part that passed its check

    static void video(ImportRun.Run imp) {
        Map<String, Object> b = new LinkedHashMap<>();
        List<String> changed = new ArrayList<>();
        videoText(imp, b, changed);
        videoSetup(imp, b, changed);
        videoTemplates(imp, b, changed);
        videoCardsList(imp, b, changed);
        videoElements(imp, b, changed);
        videoVoices(imp, b, changed);
        videoLooks(imp, b, changed);
        backgroundMusic(imp, b, changed);
        videoAudio(imp, b, changed);
        imp.summary.put("settings", changed);
        if (imp.apply && !b.isEmpty()) imp.call("POST", b, "reels", imp.rid);
        if (!imp.apply && !b.isEmpty()) { imp.view = Json.copy(imp.reel); Scenes.applyVideo(imp.view, b); SceneElementFields.applyLists(imp.view, b, true); }
    }

    /** Its title and script. */
    static void videoText(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (imp.doc.containsKey("title")) {
            String bad = ProjectValidator.reelTextError(U.obj("title", imp.doc.get("title")), false);
            if (bad != null) imp.note("title", "title", bad + ": the video keeps its own.");
            else { b.put("title", U.str(imp.doc, "title").strip()); changed.add("title"); }
        }
        if (imp.doc.containsKey("script")) {
            String bad = ProjectValidator.reelTextError(U.obj("script", imp.doc.get("script")), false);
            if (bad != null) imp.note("script", "script", bad + ": left out.");
            else { b.put("script", imp.doc.get("script")); changed.add("script"); }
        }
    }

    /** Its setup (language, voice, subtitles, template…), from "setup" or the top of the document. */
    static void videoSetup(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : Import.SETUP) if (imp.doc.containsKey(k)) setup.put(k, imp.doc.get(k));   // also accepted at the top (an agent's script)
        if (imp.doc.get("setup") != null) {
            if (!(imp.doc.get("setup") instanceof Map)) imp.note("setup", "setup", "setup must be an object: left out.");
            else for (var e : U.map(imp.doc.get("setup")).entrySet()) {
                if (!Import.SETUP.contains(e.getKey())) imp.note("setup." + e.getKey(), "setup → " + e.getKey(), "Not a setting of a video (" + String.join(", ", Import.SETUP) + "): left out.");
                else setup.put(e.getKey(), e.getValue());
            }
        }
        for (var e : setup.entrySet()) {
            String k = e.getKey(), bad = k.equals("sound") ? SceneListsValidator.error(U.obj("sound", e.getValue()), true) : Scenes.videoError(U.obj(k, e.getValue()));
            Object v = e.getValue();
            if (bad != null && k.equals("subtitles") && v instanceof String s && List.of("on", "off", "true", "false").contains(s.toLowerCase(Locale.ROOT))) {
                v = s.equalsIgnoreCase("on") || s.equalsIgnoreCase("true"); bad = null;
            }
            if (bad != null && k.equals("template")) {
                String c = imp.templateIssue("setup.template", "setup → template", bad + ".", String.valueOf(v), "Leave it out (the project's template)");
                if (c.startsWith("use:")) { b.put("template", c.substring(4)); changed.add("template"); }
                continue;
            }
            if (bad != null) { imp.note("setup." + k, "setup → " + k, bad + ": left out."); continue; }
            b.put(k, v);
            changed.add(k);
        }
    }

    /** The templates it uses, by name (a near name to choose when one isn't a template). */
    static void videoTemplates(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("templates")) return;
        if (imp.doc.get("templates") != null && !(imp.doc.get("templates") instanceof List)) { imp.note("templates", "templates", "templates must be a list of template names: left out."); return; }
        b.put("templates", imp.templateIds(imp.doc.get("templates"), "templates", "templates → "));
        changed.add("templates");
    }

    /** Components → Elements: the video's own ready background elements, each with a name (its scenes pick from them). */
    static void videoElements(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("elements")) return;
        if (imp.doc.get("elements") == null) { b.put("elements", null); changed.add("elements"); return; }
        List<String> bad = new ArrayList<>();
        List<Object> els = ImportRefs.elementsIn(imp.doc.get("elements"), true, SceneElementFields.MAX_COMPONENT_ELEMENTS, bad);
        for (String x : bad) imp.note("elements", "elements", x + ".");
        if (els == null) return;
        b.put("elements", els);
        changed.add("elements");
    }

    /** (2026-12-02) Setup → Voice: the video's own voice cards (name, model, voice, style, speed, language, default, note,
     *  effects: the voice studio's settings put on each voice made with it). Its scenes' voice_pick may name them. */
    static void videoVoices(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("voices")) return;
        if (imp.doc.get("voices") == null) { b.put("voices", List.of()); changed.add("voices"); return; }
        String bad = ProjectVoices.voicesError(imp.doc.get("voices"));
        if (bad != null) { imp.note("voices", "voices", "Voices: " + bad + ": left out."); return; }
        b.put("voices", docVoices(imp));
        changed.add("voices");
    }
    static List<Object> docVoices(ImportRun.Run imp) {
        if (imp.docVoicesKept == null) imp.docVoicesKept = imp.doc.get("voices") instanceof List && ProjectVoices.voicesError(imp.doc.get("voices")) == null ? ProjectVoices.cleanVoices(imp.doc.get("voices")) : null;
        return imp.docVoicesKept;
    }

    /** Components → Videos: video cards, or videos from Catalog → Videos by name or id. */
    static void videoCardsList(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("videos")) return;
        if (imp.doc.get("videos") != null && !(imp.doc.get("videos") instanceof List)) { imp.note("videos", "videos", "videos must be a list of names from Catalog → Videos: left out."); return; }
        List<Object> ids = new ArrayList<>();
        int i = 0;
        for (Object o : U.list(imp.doc.get("videos"))) {
            if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) the rest would make the whole settings save fail
                imp.note("videos.max", "videos", "A video has at most " + Cards.MAX_VIDEOS + " video cards: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                break;
            }
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> card = videoCard(imp, U.map(m), i);
                if (card != null) ids.add(card);
                i++;
                continue;
            }
            String id = ImportRefs.videoId(o);
            if (id == null) imp.note("videos[" + i + "]", "videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
            else if (!ids.contains(id)) ids.add(id);
            i++;
        }
        b.put("videos", ids);
        changed.add("videos");
    }

    /** A video card {name, notes?, video?: a Catalog video's name or id, gen?}: as saved, or null (with a note) when it has no name. */
    static Map<String, Object> videoCard(ImportRun.Run imp, Map<String, Object> x, int i) {
        Map<String, Object> card = U.obj("name", U.str(x, "name"), "notes", U.str(x, "notes"), "video", "");
        for (Map<String, Object> h : Cards.videos(imp.reel)) if (U.str(h, "name").equalsIgnoreCase(U.str(x, "name").strip())) card.put("id", U.str(h, "id"));   // the same card again
        if (x.get("gen") != null) {   // got from a prompt at Compile (Generate)
            String bad = Generate.specError(x.get("gen"), "video", "");
            if (bad != null) imp.note("videos[" + i + "].gen", "videos → " + U.str(x, "name"), bad + ": kept without it.");
            else card.put("gen", x.get("gen"));
        }
        if (U.truthy(x, "video")) {
            String id = ImportRefs.videoId(x.get("video"));
            if (id == null) imp.note("videos[" + i + "].video", "videos → " + U.str(x, "name"), "No video called “" + x.get("video") + "” in Catalog → Videos: the card is kept without one (generate it, or link one later).");
            else card.put("video", id);
        }
        if (!U.truthy(card, "name") && U.truthy(card, "video")) card.put("name", U.str(Store.VIDEOS.get(U.str(card, "video")), "name"));   // no name and no video: left out below (was a 500)
        // (code review 2026-12-02 #20d) the same name twice in one file would give two cards one id: the second is left out
        if (U.truthy(card, "name") && !imp.videoCardNames.add(U.str(card, "name").strip().toLowerCase(java.util.Locale.ROOT))) {
            imp.note("videos[" + i + "]", "videos → " + U.str(card, "name"), "A second video card called “" + U.str(card, "name") + "”: left out (give it another name).");
            return null;
        }
        if (U.str(card, "name").length() > 60 || U.str(card, "notes").length() > 1000) {
            imp.note("videos[" + i + "]", "videos → " + U.cut(U.str(card, "name"), 40), "A video card's name is at most 60 characters and its notes 1,000: cut to fit.");
            card.put("name", U.head(U.str(card, "name"), 60).strip());
            card.put("notes", U.head(U.str(card, "notes"), 1000));
        }
        if (U.truthy(card, "name")) return card;
        imp.note("videos[" + i + "]", "videos", "A video card needs a name: left out.");
        return null;
    }

    /** Its captions, crop and watermark. */
    static void videoLooks(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (imp.doc.containsKey("captions")) {
            Object c = imp.doc.get("captions");
            if (c != null && !List.of("none", "site").contains(String.valueOf(c))) imp.note("captions", "captions", "captions must be \"none\", \"site\" or null: left out.");
            else { b.put("captions", c); changed.add("captions"); }
        }
        if (imp.doc.containsKey("crop")) {
            String bad = imp.doc.get("crop") == null ? null : imp.doc.get("crop") instanceof Map ? Model.cropError(U.map(imp.doc.get("crop"))) : "crop must be an object";
            if (bad != null) imp.note("crop", "crop", "Crop: " + bad + ": left out (the project's crop)."); else { b.put("crop", imp.doc.get("crop")); changed.add("crop"); }
        }
        if (imp.doc.containsKey("brand")) {
            String bad = Brand.error(imp.doc.get("brand"));
            if (bad != null) imp.note("brand", "brand", "Watermark: " + bad + ": left out (the project's watermark)."); else { b.put("brand", imp.doc.get("brand")); changed.add("watermark"); }
        }
    }

    /** Its background music: a track from your audio by name or id, with its volume and fades. */
    static void backgroundMusic(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("background_music")) return;
        Object o = imp.doc.get("background_music");
        if (o == null) { b.put("background_music", null); changed.add("background music"); }
        else if (!(o instanceof Map)) imp.note("background_music", "background_music", "background_music must be {track, volume, fade_in, fade_out}: left out.");
        else {
            Map<String, Object> m = new LinkedHashMap<>(U.map(o));
            String id = ImportFileSteps.audio(imp, String.valueOf(m.containsKey("track") ? m.get("track") : m.get("id")), "background_music", "background music", "music");
            if (id != null) {
                m.remove("track"); m.put("id", id);
                String bad = AudioMix.backgroundError(m);
                if (bad != null) imp.note("background_music.check", "background_music", "Background music: " + bad + ": left out.");
                else { b.put("background_music", m); changed.add("background music"); }
            }
        }
    }

    /** Its audio: the clips' volume and up to 8 sounds from your audio. */
    static void videoAudio(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey("audio")) return;
        Object o = imp.doc.get("audio");
        if (o == null) { b.put("audio", null); changed.add("audio"); }
        else if (!(o instanceof Map)) imp.note("audio", "audio", "audio must be {clip_volume, tracks}: left out.");
        else {
            Map<String, Object> m = new LinkedHashMap<>(U.map(o));
            List<Object> ts = new ArrayList<>();
            int i = 0;
            for (Map<String, Object> t : U.maps(m.get("tracks"))) {
                if (ts.size() >= 8) { imp.note("audio.tracks.max", "audio → tracks", "A video has at most 8 sounds: the ones after the 8th are left out."); break; }
                Map<String, Object> x = new LinkedHashMap<>(t);
                String id = ImportFileSteps.audio(imp, String.valueOf(x.containsKey("track") ? x.get("track") : x.get("id")), "audio.tracks[" + i + "]", "audio → sound " + (i + 1), "");
                i++;
                if (id == null) continue;
                x.remove("track"); x.put("id", id);
                ts.add(x);
            }
            m.put("tracks", ts);
            String bad = AudioMix.audioError(m);
            if (bad != null) imp.note("audio.check", "audio", "Audio: " + bad + ": left out.");
            else { b.put("audio", m); changed.add("audio"); }
        }
    }
}
