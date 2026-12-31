package pixelstudios.imports;

import pixelstudios.catalog.Deliveries;
import pixelstudios.videos.validation.VideoTextValidator;
import pixelstudios.util.Keys;
import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.videos.Model;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
        videoDeliveries(imp, b, changed);
        videoVoices(imp, b, changed);
        videoLooks(imp, b, changed);
        backgroundMusic(imp, b, changed);
        videoAudio(imp, b, changed);
        imp.summary.put(Keys.SETTINGS, changed);
        if (imp.apply && !b.isEmpty()) imp.call("POST", b, "reels", imp.rid);
        if (!imp.apply && !b.isEmpty()) { imp.view = Json.copy(imp.reel); Scenes.applyVideo(imp.view, b); SceneElementFields.applyLists(imp.view, b, true); }
    }

    /** Its title and script. */
    static void videoText(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (imp.doc.containsKey(Keys.TITLE)) {
            String bad = VideoTextValidator.reelTextError(Util.obj(Keys.TITLE, imp.doc.get(Keys.TITLE)), false);
            if (bad != null) imp.note("title", "title", bad + ": the video keeps its own.");
            else { b.put(Keys.TITLE, Util.str(imp.doc, Keys.TITLE).strip()); changed.add("title"); }
        }
        if (imp.doc.containsKey(Keys.SCRIPT)) {
            String bad = VideoTextValidator.reelTextError(Util.obj(Keys.SCRIPT, imp.doc.get(Keys.SCRIPT)), false);
            if (bad != null) imp.note("script", "script", bad + ": left out.");
            else { b.put(Keys.SCRIPT, imp.doc.get(Keys.SCRIPT)); changed.add("script"); }
        }
    }

    /** Its setup (language, voice, subtitles, template…), from "setup" or the top of the document. */
    static void videoSetup(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : Import.SETUP) if (imp.doc.containsKey(k)) setup.put(k, imp.doc.get(k));   // also accepted at the top (an agent's script)
        if (imp.doc.get(Keys.SETUP) != null) {
            if (!(imp.doc.get(Keys.SETUP) instanceof Map)) imp.note("setup", "setup", "setup must be an object: left out.");
            else for (var e : Util.map(imp.doc.get(Keys.SETUP)).entrySet()) {
                if (!Import.SETUP.contains(e.getKey())) imp.note("setup." + e.getKey(), "setup → " + e.getKey(), "Not a setting of a video (" + String.join(", ", Import.SETUP) + "): left out.");
                else setup.put(e.getKey(), e.getValue());
            }
        }
        for (var e : setup.entrySet()) {
            String k = e.getKey(), bad = k.equals("sound") ? SceneListsValidator.error(Util.obj(Keys.SOUND, e.getValue()), true) : Scenes.videoError(Util.obj(k, e.getValue()));
            Object v = e.getValue();
            if (bad != null && k.equals("subtitles") && v instanceof String s && List.of("on", "off", "true", "false").contains(s.toLowerCase(Locale.ROOT))) {
                v = s.equalsIgnoreCase("on") || s.equalsIgnoreCase("true"); bad = null;
            }
            if (bad != null && k.equals("template")) {
                String c = imp.templateIssue("setup.template", "setup → template", bad + ".", String.valueOf(v), "Leave it out (the project's template)");
                if (c.startsWith("use:")) { b.put(Keys.TEMPLATE, c.substring(4)); changed.add("template"); }
                continue;
            }
            if (bad != null) { imp.note("setup." + k, "setup → " + k, bad + ": left out."); continue; }
            b.put(k, v);
            changed.add(k);
        }
    }

    /** The templates it uses, by name (a near name to choose when one isn't a template). */
    static void videoTemplates(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.TEMPLATES)) return;
        if (imp.doc.get(Keys.TEMPLATES) != null && !(imp.doc.get(Keys.TEMPLATES) instanceof List)) { imp.note("templates", "templates", "templates must be a list of template names: left out."); return; }
        b.put(Keys.TEMPLATES, imp.templateIds(imp.doc.get(Keys.TEMPLATES), "templates", "templates → "));
        changed.add("templates");
    }

    /** The video's own versions of dialogue deliveries, {name: {…}} ({} = the Catalog's as it is). */
    static void videoDeliveries(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.EMOTIONS)) return;
        String bad = Deliveries.chosenError(imp.doc.get(Keys.EMOTIONS));
        if (bad != null) { imp.note("emotions", "emotions", bad + ": left out."); return; }
        b.put(Keys.EMOTIONS, imp.doc.get(Keys.EMOTIONS));
        changed.add("emotions");
    }

    /** Components → Elements: the video's own ready background elements, each with a name (its scenes pick from them). */
    static void videoElements(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.ELEMENTS)) return;
        if (imp.doc.get(Keys.ELEMENTS) == null) { b.put(Keys.ELEMENTS, null); changed.add("elements"); return; }
        List<String> bad = new ArrayList<>();
        List<Object> els = ImportRefs.elementsIn(imp.doc.get(Keys.ELEMENTS), true, SceneElementFields.MAX_COMPONENT_ELEMENTS, bad);
        for (String x : bad) imp.note("elements", "elements", x + ".");
        if (els == null) return;
        b.put(Keys.ELEMENTS, els);
        changed.add("elements");
    }

    /** (2026-12-02) Setup → Voice: the video's own voice cards (name, model, voice, style, speed, language, default, note,
     *  effects: the voice studio's settings put on each voice made with it). Its scenes' voice_pick may name them. */
    static void videoVoices(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.VOICES)) return;
        if (imp.doc.get(Keys.VOICES) == null) { b.put(Keys.VOICES, List.of()); changed.add("voices"); return; }
        String bad = ProjectVoices.voicesError(imp.doc.get(Keys.VOICES));
        if (bad != null) { imp.note("voices", "voices", "Voices: " + bad + ": left out."); return; }
        b.put(Keys.VOICES, docVoices(imp));
        changed.add("voices");
    }
    static List<Object> docVoices(ImportRun.Run imp) {
        if (imp.docVoicesKept == null) imp.docVoicesKept = imp.doc.get(Keys.VOICES) instanceof List && ProjectVoices.voicesError(imp.doc.get(Keys.VOICES)) == null ? ProjectVoices.cleanVoices(imp.doc.get(Keys.VOICES), imp.reel.get(Keys.VOICES)) : null;
        return imp.docVoicesKept;
    }

    /** Components → Videos: video cards, or videos from Catalog → Videos by name or id. */
    static void videoCardsList(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.VIDEOS)) return;
        if (imp.doc.get(Keys.VIDEOS) != null && !(imp.doc.get(Keys.VIDEOS) instanceof List)) { imp.note("videos", "videos", "videos must be a list of names from Catalog → Videos: left out."); return; }
        List<Object> ids = new ArrayList<>();
        int i = 0;
        for (Object o : Util.list(imp.doc.get(Keys.VIDEOS))) {
            if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) the rest would make the whole settings save fail
                imp.note("videos.max", "videos", "A video has at most " + Cards.MAX_VIDEOS + " video cards: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                break;
            }
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> card = videoCard(imp, Util.map(m), i);
                if (card != null) ids.add(card);
                i++;
                continue;
            }
            String id = ImportRefs.videoId(o);
            if (id == null) imp.note("videos[" + i + "]", "videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
            else if (!ids.contains(id)) ids.add(id);
            i++;
        }
        b.put(Keys.VIDEOS, ids);
        changed.add("videos");
    }

    /** A video card {name, notes?, video?: a Catalog video's name or id, gen?}: as saved, or null (with a note) when it has no name. */
    static Map<String, Object> videoCard(ImportRun.Run imp, Map<String, Object> x, int i) {
        Map<String, Object> card = Util.obj(Keys.NAME, Util.str(x, Keys.NAME), Keys.NOTES, Util.str(x, Keys.NOTES), Keys.VIDEO, "");
        for (Map<String, Object> h : Cards.videos(imp.reel)) if (Util.str(h, Keys.NAME).equalsIgnoreCase(Util.str(x, Keys.NAME).strip())) card.put(Keys.ID, Util.str(h, Keys.ID));   // the same card again
        if (x.get(Keys.GEN) != null) {   // got from a prompt at Compile (Generate)
            String bad = Generate.specError(x.get(Keys.GEN), "video", "");
            if (bad != null) imp.note("videos[" + i + "].gen", "videos → " + Util.str(x, Keys.NAME), bad + ": kept without it.");
            else card.put(Keys.GEN, x.get(Keys.GEN));
        }
        if (Util.truthy(x, Keys.VIDEO)) {
            String id = ImportRefs.videoId(x.get(Keys.VIDEO));
            if (id == null) imp.note("videos[" + i + "].video", "videos → " + Util.str(x, Keys.NAME), "No video called “" + x.get(Keys.VIDEO) + "” in Catalog → Videos: the card is kept without one (generate it, or link one later).");
            else card.put(Keys.VIDEO, id);
        }
        if (!Util.truthy(card, Keys.NAME) && Util.truthy(card, Keys.VIDEO)) card.put(Keys.NAME, Util.str(Store.VIDEOS.get(Util.str(card, Keys.VIDEO)), Keys.NAME));   // no name and no video: left out below (was a 500)
        // (code review 2026-12-02 #20d) the same name twice in one file would give two cards one id: the second is left out
        if (Util.truthy(card, Keys.NAME) && !imp.videoCardNames.add(Util.str(card, Keys.NAME).strip().toLowerCase(java.util.Locale.ROOT))) {
            imp.note("videos[" + i + "]", "videos → " + Util.str(card, Keys.NAME), "A second video card called “" + Util.str(card, Keys.NAME) + "”: left out (give it another name).");
            return null;
        }
        if (Util.str(card, Keys.NAME).length() > 60 || Util.str(card, Keys.NOTES).length() > 1000) {
            imp.note("videos[" + i + "]", "videos → " + Util.cut(Util.str(card, Keys.NAME), 40), "A video card's name is at most 60 characters and its notes 1,000: cut to fit.");
            card.put(Keys.NAME, Util.head(Util.str(card, Keys.NAME), 60).strip());
            card.put(Keys.NOTES, Util.head(Util.str(card, Keys.NOTES), 1000));
        }
        if (Util.truthy(card, Keys.NAME)) return card;
        imp.note("videos[" + i + "]", "videos", "A video card needs a name: left out.");
        return null;
    }

    /** Its captions, crop and watermark. */
    static void videoLooks(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (imp.doc.containsKey(Keys.CAPTIONS)) {
            Object c = imp.doc.get(Keys.CAPTIONS);
            if (c != null && !List.of("none", "site").contains(String.valueOf(c))) imp.note("captions", "captions", "captions must be \"none\", \"site\" or null: left out.");
            else { b.put(Keys.CAPTIONS, c); changed.add("captions"); }
        }
        if (imp.doc.containsKey(Keys.CROP)) {
            String bad = imp.doc.get(Keys.CROP) == null ? null : imp.doc.get(Keys.CROP) instanceof Map ? Model.cropError(Util.map(imp.doc.get(Keys.CROP))) : "crop must be an object";
            if (bad != null) imp.note("crop", "crop", "Crop: " + bad + ": left out (the project's crop)."); else { b.put(Keys.CROP, imp.doc.get(Keys.CROP)); changed.add("crop"); }
        }
        if (imp.doc.containsKey(Keys.BRAND)) {
            String bad = Brand.error(imp.doc.get(Keys.BRAND));
            if (bad != null) imp.note("brand", "brand", "Watermark: " + bad + ": left out (the project's watermark)."); else { b.put(Keys.BRAND, imp.doc.get(Keys.BRAND)); changed.add("watermark"); }
        }
    }

    /** Its background music: a track from your audio by name or id, with its volume and fades. */
    static void backgroundMusic(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (!imp.doc.containsKey(Keys.BACKGROUND_MUSIC)) return;
        Object o = imp.doc.get(Keys.BACKGROUND_MUSIC);
        if (o == null) { b.put(Keys.BACKGROUND_MUSIC, null); changed.add("background music"); }
        else if (!(o instanceof Map)) imp.note("background_music", "background_music", "background_music must be {track, volume, fade_in, fade_out}: left out.");
        else {
            Map<String, Object> m = new LinkedHashMap<>(Util.map(o));
            String id = ImportFileSteps.audio(imp, ImportFileSteps.soundNamed(m), "background_music", "background music", "music");
            if (id != null) {
                ImportFileSteps.dropSoundNames(m); m.put(Keys.ID, id);
                String bad = AudioMix.backgroundError(m);
                if (bad != null) imp.note("background_music.check", "background_music", "Background music: " + bad + ": left out.");
                else { b.put(Keys.BACKGROUND_MUSIC, m); changed.add("background music"); }
            }
        }
    }

    /** Its audio: the clips' volume and up to 8 sounds from your audio. */
    static void videoAudio(ImportRun.Run imp, Map<String, Object> b, List<String> changed) {
        if (imp.doc.containsKey(VideoKeys.SCENES_SILENT)) {   // (2026-12-31) its scenes' own voices kept silent
            Object s = imp.doc.get(VideoKeys.SCENES_SILENT);
            if (s != null && !(s instanceof Boolean)) imp.note(VideoKeys.SCENES_SILENT, VideoKeys.SCENES_SILENT, "scenes_silent must be true or false: left out.");
            else { b.put(VideoKeys.SCENES_SILENT, s); changed.add("whether its scenes keep silent"); }
        }
        if (!imp.doc.containsKey(Keys.AUDIO)) return;
        Object o = imp.doc.get(Keys.AUDIO);
        if (o == null) { b.put(Keys.AUDIO, null); changed.add("audio"); }
        else if (!(o instanceof Map)) imp.note("audio", "audio", "audio must be {clip_volume, tracks}: left out.");
        else {
            Map<String, Object> m = new LinkedHashMap<>(Util.map(o));
            List<Object> ts = new ArrayList<>();
            int i = 0;
            for (Map<String, Object> t : Util.maps(m.get(Keys.TRACKS))) {
                if (ts.size() >= 8) { imp.note("audio.tracks.max", "audio → tracks", "A video has at most 8 sounds: the ones after the 8th are left out."); break; }
                Map<String, Object> x = new LinkedHashMap<>(t);
                String id = ImportFileSteps.audio(imp, ImportFileSteps.soundNamed(x), "audio.tracks[" + i + "]", "audio → sound " + (i + 1), "");
                i++;
                if (id == null) continue;
                ImportFileSteps.dropSoundNames(x); x.put(Keys.ID, id);
                ts.add(x);
            }
            m.put(Keys.TRACKS, ts);
            String bad = AudioMix.audioError(m);
            if (bad != null) imp.note("audio.check", "audio", "Audio: " + bad + ": left out.");
            else { b.put(Keys.AUDIO, m); changed.add("audio"); }
        }
    }
}
