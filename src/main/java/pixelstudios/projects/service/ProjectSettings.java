package pixelstudios.projects.service;

import pixelstudios.config.Config;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import pixelstudios.videos.Extras;
import pixelstudios.voices.Voice;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What New project starts from, and how the settings sent are put into a project. */
final class ProjectSettings {
    private ProjectSettings() {}

    /** A new project (id pid, or one made from its name): it starts from its site's catalog marks, a crop that cuts
     *  its watermark areas away and its start/end trims. A crop sent that cuts nothing is dropped from the body (the
     *  site's is kept). */
    static Map<String, Object> newProject(Map<String, Object> body, String pid) {
        if (pid.isEmpty()) pid = U.slug(body.containsKey("name") ? U.str(body, "name") : "project", "item") + "-" + U.hex(2);
        String site0 = U.str(body, "site");
        double[] tr0 = SiteData.siteTrim(site0);
        Map<String, Object> p = U.obj("id", pid, "created", U.stamp(), "format", "vertical", "voice_style", "expressive",   // new projects speak expressively (2026-11-28); older ones keep theirs
                "crop", Config.cropFromAreas(SiteData.siteAreas(site0, U.str(body, "format").equals("landscape") ? "landscape" : "vertical")),
                "trim", U.obj("start", tr0[0], "end", tr0[1]), "times", SiteData.siteTimes(site0));
        Map<String, Object> bc = U.map(body.get("crop"));
        if (bc.isEmpty() || List.of("top", "bottom", "left", "right").stream().allMatch(k -> U.num(bc, k) == 0)) body.remove("crop");
        return p;
    }

    /** The checked body's settings put into the project: its fields, what its videos get by default, its emotion
     *  table, lists (templates, voices, styles, audios, videos), thumbnails and folder. */
    static void apply(Map<String, Object> p, Map<String, Object> body) {
        for (String k : ProjectValidator.projectFields()) if (body.containsKey(k)) p.put(k, body.get(k));
        Scenes.applyVideo(p, body);   // what its videos get by default: language, voice, subtitles, template, music mood, maker, camera, voice style and model
        if (body.containsKey("emotions")) { if (body.get("emotions") == null || U.map(body.get("emotions")).isEmpty()) p.remove("emotions"); else p.put("emotions", Voice.cleanEmotions(body.get("emotions"))); }
        SceneElementFields.applyLists(p, body, false);   // the templates it uses (its default among them)
        if (U.truthy(p, "template") && !U.list(p.get("templates")).contains(U.str(p, "template"))) {
            List<Object> ts = new ArrayList<>(U.list(p.get("templates"))); ts.add(0, U.str(p, "template")); p.put("templates", ts);
        }
        applyThumbnails(p, body);
        rememberFolder(p);
    }

    /** Its YouTube thumbnails: how the title is written on the template ({color, place: top|middle|bottom, auto}), and
     *  the mode (thumb_mode alone decides, Extras.thumbMode; the old box yt_thumb.auto follows it, and an old client
     *  turning that box off while on the template means "none"). */
    private static void applyThumbnails(Map<String, Object> p, Map<String, Object> body) {
        if (body.get("yt_thumb_style") instanceof Map<?, ?> ts) {
            Map<String, Object> tpl = U.map(p.get("yt_thumb"));
            Map<String, Object> st = U.map(ts);
            if (st.containsKey("color") && U.str(st, "color").matches("#[0-9a-fA-F]{6}")) tpl.put("color", U.str(st, "color"));
            if (List.of("top", "middle", "bottom").contains(U.str(st, "place"))) tpl.put("place", U.str(st, "place"));
            if (st.containsKey("auto")) tpl.put("auto", U.truthy(st, "auto"));
            p.put("yt_thumb", tpl);
            p.remove("yt_thumb_style");
        }
        String mode = body.get("thumb_mode") != null ? U.str(body, "thumb_mode") : Extras.thumbMode(p);
        if (!mode.equals(U.str(p, "thumb_mode").isEmpty() ? "template" : U.str(p, "thumb_mode"))) p.put("thumb_mode", mode);
        Map<String, Object> tpl = U.map(p.get("yt_thumb"));
        if (tpl.containsKey("auto") && U.truthy(tpl, "auto") != mode.equals("template")) tpl.put("auto", mode.equals("template"));
    }

    /** A new folder typed in Edit project joins the left menu's folders. */
    private static void rememberFolder(Map<String, Object> p) {
        if (p.get("folder") instanceof String f && !f.trim().isEmpty() && !U.list(Store.LAYOUT.get("folders")).contains(f.trim())) {
            List<Object> names = new ArrayList<>(U.list(Store.LAYOUT.get("folders")));
            names.add(f.trim());
            Store.LAYOUT.put("folders", names);
            Store.saveLayout();
        }
    }
}
