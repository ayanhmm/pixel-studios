package pixelstudios.projects.validation;

import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRunner;
import pixelstudios.catalog.Brand;
import pixelstudios.config.Config;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.store.Accounts;
import pixelstudios.store.Records;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Model;
import pixelstudios.voices.Voice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Checks of a whole New project / Edit project body. */
public final class ProjectBodyValidator {
    private ProjectBodyValidator() {}

    /** Every check of a New/Edit project body, in this order (so the first problem found is the one reported): the
     *  whole 400 message, or null. On the way it puts the body's times, crop versions and accounts in their saved form. */
    public static String error(Map<String, Object> body) {
        if (U.truthy(body, "id") && !Store.okId(U.str(body, "id"))) return "A project's id is letters, digits, - and _ only.";   // (2026-12-02) it names its file
        String bad = settingsError(body);
        if (bad == null) bad = ProjectValidator.cleanProjectCrops(body);
        for (AddOns.Platform p : AddOns.platforms()) if (bad == null) bad = p.projectError(body);
        if (bad == null) bad = cleanProjectAccounts(body);
        return bad;
    }

    /** The checks of a project's name and texts, site, format, crop, watermark, sound, timed marks and trims, what its
     *  videos get by default, caption site and thumbnails (the 400 message, or null). The times are cleaned (or made
     *  from the older trim form). */
    private static String settingsError(Map<String, Object> body) {
        String badText = ProjectValidator.projectError(body);
        if (badText != null) return badText + ".";
        if (body.containsKey("site") && !SiteData.allSites().containsKey(U.str(body, "site"))) return "Unknown site '" + U.str(body, "site") + "'.";
        if (body.containsKey("site") && !List.of("video", "clipping", "render").contains(Config.siteKind(SiteData.allSites().get(U.str(body, "site")))))
            return "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video.";
        if (body.containsKey("format") && !Records.MAIN_FORMATS.contains(U.str(body, "format"))) return "format must be 'vertical' or 'landscape'";
        if (body.containsKey("crop")) {
            String bad = Model.cropError(U.map(body.get("crop")));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get("brand"));
        if (badMark != null) return "Watermark: " + badMark;
        String badSound = AudioMix.projectAudioError(body.get("audio"));
        if (badSound != null) return "Sound: " + badSound;
        String badTimes = Config.timesError(body.get("times"));
        if (badTimes != null) return "Timed marks: " + badTimes;
        if (body.get("times") != null) body.put("times", SiteData.cleanTimes(U.list(body.get("times"))));
        else if (body.get("trim") instanceof Map<?, ?> tr)   // the older form: the first / last seconds
            body.put("times", Config.timesFromTrim(U.num(U.map(tr), "start"), U.num(U.map(tr), "end")));
        if (body.get("trim") != null) {
            Map<String, Object> t = U.map(body.get("trim"));
            if (U.num(t, "start") < 0 || U.num(t, "start") > 15 || U.num(t, "end") < 0 || U.num(t, "end") > 15) return "Trims are 0 to 15 seconds.";
        }
        String badScenes = Scenes.videoError(body);
        if (badScenes == null) badScenes = Voice.emotionsError(body.get("emotions"));   // its own emotion table (expressive voices)
        if (badScenes == null) badScenes = SceneListsValidator.error(body, false);
        if (badScenes != null) return badScenes;
        if (U.truthy(body, "caption_site") && !U.str(body, "caption_site").equals("none") && !"captions".equals(Config.siteKind(SiteData.allSites().get(U.str(body, "caption_site")))))
            return "caption_site must be one of Connections → Captions, or \"none\" (no captions).";
        // (2026-12-02) which word-timing model times the voices for subtitles: "" the first one, "none" no timing (words spread
        // evenly), or a model's id (Connections → Audio based → Captions)
        if (U.truthy(body, "timing_model") && !U.str(body, "timing_model").equals("none")) {
            Map<String, Object> tm = ModelRunner.entry(U.str(body, "timing_model"));
            if (tm == null || !U.str(tm, "role").equals("timing")) return "timing_model must be a word-timing model in Connections → Audio based → Captions, \"none\", or empty (the first one).";
        }
        if (body.get("thumb_mode") != null && !List.of("template", "pool", "none").contains(U.str(body, "thumb_mode")))
            return "thumb_mode must be template, pool or none.";
        for (Object id : U.list(body.get("thumb_pool"))) if (!Store.IMAGES.containsKey(String.valueOf(id))) return "There's no picture '" + id + "' in Catalog → Images.";
        return null;
    }

    /** {"instagram": [ids], "youtube": [ids]}: where this project's videos may be published, each an account there
     *  is (once each). The 400 message, or null. */
    private static String cleanProjectAccounts(Map<String, Object> body) {
        if (!body.containsKey("accounts")) return null;
        Map<String, Object> links = new LinkedHashMap<>();
        for (String pl : Store.PLATFORMS) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(U.map(body.get("accounts")).get(pl))) {
                if (Accounts.get(pl, String.valueOf(o)) == null) return "Unknown " + Accounts.name(pl) + " account: " + o;
                if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            }
            links.put(pl, ids);
        }
        body.put("accounts", links);
        return null;
    }
}
