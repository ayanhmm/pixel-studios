package pixelstudios.projects.validation;

import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Brand;
import pixelstudios.config.Config;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.store.Accounts;
import pixelstudios.store.Records;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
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
        if (Util.truthy(body, Keys.ID) && !Store.okId(Util.str(body, Keys.ID))) return "A project's id is letters, digits, - and _ only.";   // (2026-12-02) it names its file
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
        if (body.containsKey(Keys.SITE) && !SiteData.allSites().containsKey(Util.str(body, Keys.SITE))) return "Unknown site '" + Util.str(body, Keys.SITE) + "'.";
        if (body.containsKey(Keys.SITE) && !List.of("video", "clipping", "render").contains(Config.siteKind(SiteData.allSites().get(Util.str(body, Keys.SITE)))))
            return "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video.";
        if (body.containsKey(Keys.FORMAT) && !Records.MAIN_FORMATS.contains(Util.str(body, Keys.FORMAT))) return "format must be 'vertical' or 'landscape'";
        if (body.containsKey(Keys.CROP)) {
            String bad = Model.cropError(Util.map(body.get(Keys.CROP)));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get(Keys.BRAND));
        if (badMark != null) return "Watermark: " + badMark;
        String badSound = AudioMix.projectAudioError(body.get(Keys.AUDIO));
        if (badSound != null) return "Sound: " + badSound;
        String badTimes = Config.timesError(body.get(Keys.TIMES));
        if (badTimes != null) return "Timed marks: " + badTimes;
        if (body.get(Keys.TIMES) != null) body.put(Keys.TIMES, SiteData.cleanTimes(Util.list(body.get(Keys.TIMES))));
        else if (body.get(Keys.TRIM) instanceof Map<?, ?> tr)   // the older form: the first / last seconds
            body.put(Keys.TIMES, Config.timesFromTrim(Util.num(Util.map(tr), Keys.START), Util.num(Util.map(tr), Keys.END)));
        if (body.get(Keys.TRIM) != null) {
            Map<String, Object> t = Util.map(body.get(Keys.TRIM));
            if (Util.num(t, Keys.START) < 0 || Util.num(t, Keys.START) > 15 || Util.num(t, Keys.END) < 0 || Util.num(t, Keys.END) > 15) return "Trims are 0 to 15 seconds.";
        }
        String badScenes = Scenes.videoError(body);
        if (badScenes == null) badScenes = Voice.emotionsError(body.get(Keys.EMOTIONS));   // its own emotion table (expressive voices)
        if (badScenes == null) badScenes = SceneListsValidator.error(body, false);
        if (badScenes != null) return badScenes;
        if (Util.truthy(body, Keys.CAPTION_SITE) && !Util.str(body, Keys.CAPTION_SITE).equals("none") && !"captions".equals(Config.siteKind(SiteData.allSites().get(Util.str(body, Keys.CAPTION_SITE)))))
            return "caption_site must be one of Connections → Captions, or \"none\" (no captions).";
        // (2026-12-02) which word-timing model times the voices for subtitles: "" the first one, "none" no timing (words spread
        // evenly), or a model's id (Connections → Audio based → Captions)
        // (2026-12-13) without the locally hosted models add-on the pick is kept as it is: there are no models to check it against
        if (Util.truthy(body, Keys.TIMING_MODEL) && !Util.str(body, Keys.TIMING_MODEL).equals("none") && Models.installed()) {
            if (Models.entry(Util.str(body, Keys.TIMING_MODEL), ModelRole.TIMING) == null) return "timing_model must be a word-timing model in Connections → Audio based → Captions, \"none\", or empty (the first one).";
        }
        if (body.get(Keys.THUMB_MODE) != null && !List.of("template", "pool", "none").contains(Util.str(body, Keys.THUMB_MODE)))
            return "thumb_mode must be template, pool or none.";
        for (Object id : Util.list(body.get(Keys.THUMB_POOL))) if (!Store.IMAGES.containsKey(String.valueOf(id))) return "There's no picture '" + id + "' in Catalog → Images.";
        return null;
    }

    /** {"instagram": [ids], "youtube": [ids]}: where this project's videos may be published, each an account there
     *  is (once each). The 400 message, or null. */
    private static String cleanProjectAccounts(Map<String, Object> body) {
        if (!body.containsKey(Keys.ACCOUNTS)) return null;
        Map<String, Object> links = new LinkedHashMap<>();
        for (String pl : Store.PLATFORMS) {
            List<Object> ids = new ArrayList<>();
            for (Object o : Util.list(Util.map(body.get(Keys.ACCOUNTS)).get(pl))) {
                if (Accounts.get(pl, String.valueOf(o)) == null) return "Unknown " + Accounts.name(pl) + " account: " + o;
                if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            }
            links.put(pl, ids);
        }
        body.put(Keys.ACCOUNTS, links);
        return null;
    }
}
