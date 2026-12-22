package pixelstudios.projects.service;

import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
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
        // (2026-12-21, owner) a new project's id no longer carries its name (a long name made a long address); older ones keep theirs
        if (pid.isEmpty()) pid = Util.newId("proj");
        String site0 = Util.str(body, Keys.SITE);
        double[] tr0 = SiteData.siteTrim(site0);
        Map<String, Object> p = Util.obj(Keys.ID, pid, Keys.CREATED, Util.stamp(), Keys.FORMAT, "vertical", Keys.VOICE_STYLE, "expressive",   // new projects speak expressively (2026-11-28); older ones keep theirs
                "crop", Config.cropFromAreas(SiteData.siteAreas(site0, Util.str(body, Keys.FORMAT).equals("landscape") ? "landscape" : "vertical")),
                Keys.TRIM, Util.obj(Keys.START, tr0[0], Keys.END, tr0[1]), Keys.TIMES, SiteData.siteTimes(site0));
        Map<String, Object> bc = Util.map(body.get(Keys.CROP));
        if (bc.isEmpty() || List.of("top", "bottom", "left", "right").stream().allMatch(k -> Util.num(bc, k) == 0)) body.remove(Keys.CROP);
        return p;
    }

    /** The checked body's settings put into the project: its fields, what its videos get by default, its emotion
     *  table, lists (templates, voices, styles, audios, videos), thumbnails and folder. */
    static void apply(Map<String, Object> p, Map<String, Object> body) {
        for (String k : ProjectValidator.projectFields()) if (body.containsKey(k)) p.put(k, body.get(k));
        Scenes.applyVideo(p, body);   // what its videos get by default: language, voice, subtitles, template, music mood, maker, camera, voice style and model
        if (body.containsKey(Keys.EMOTIONS)) { if (body.get(Keys.EMOTIONS) == null || Util.map(body.get(Keys.EMOTIONS)).isEmpty()) p.remove(Keys.EMOTIONS); else p.put(Keys.EMOTIONS, Voice.cleanEmotions(body.get(Keys.EMOTIONS))); }
        SceneElementFields.applyLists(p, body, false);   // the templates it uses (its default among them)
        if (Util.truthy(p, Keys.TEMPLATE) && !Util.list(p.get(Keys.TEMPLATES)).contains(Util.str(p, Keys.TEMPLATE))) {
            List<Object> ts = new ArrayList<>(Util.list(p.get(Keys.TEMPLATES))); ts.add(0, Util.str(p, Keys.TEMPLATE)); p.put(Keys.TEMPLATES, ts);
        }
        applyThumbnails(p, body);
        rememberFolder(p);
    }

    /** Its YouTube thumbnails: how the title is written on the template ({color, place: top|middle|bottom, auto}), and
     *  the mode (thumb_mode alone decides, Extras.thumbMode; the old box yt_thumb.auto follows it, and an old client
     *  turning that box off while on the template means "none"). */
    private static void applyThumbnails(Map<String, Object> p, Map<String, Object> body) {
        if (body.get(Keys.YT_THUMB_STYLE) instanceof Map<?, ?> ts) {
            Map<String, Object> tpl = Util.map(p.get(Keys.YT_THUMB));
            Map<String, Object> st = Util.map(ts);
            if (st.containsKey(Keys.COLOR) && Util.str(st, Keys.COLOR).matches("#[0-9a-fA-F]{6}")) tpl.put(Keys.COLOR, Util.str(st, Keys.COLOR));
            if (List.of("top", "middle", "bottom").contains(Util.str(st, Keys.PLACE))) tpl.put(Keys.PLACE, Util.str(st, Keys.PLACE));
            if (st.containsKey(Keys.AUTO)) tpl.put(Keys.AUTO, Util.truthy(st, Keys.AUTO));
            p.put(Keys.YT_THUMB, tpl);
            p.remove(Keys.YT_THUMB_STYLE);
        }
        String mode = body.get(Keys.THUMB_MODE) != null ? Util.str(body, Keys.THUMB_MODE) : Extras.thumbMode(p);
        if (!mode.equals(Util.str(p, Keys.THUMB_MODE).isEmpty() ? "template" : Util.str(p, Keys.THUMB_MODE))) p.put(Keys.THUMB_MODE, mode);
        Map<String, Object> tpl = Util.map(p.get(Keys.YT_THUMB));
        if (tpl.containsKey(Keys.AUTO) && Util.truthy(tpl, Keys.AUTO) != mode.equals("template")) tpl.put(Keys.AUTO, mode.equals("template"));
    }

    /** A new folder typed in Edit project joins the left menu's folders. */
    private static void rememberFolder(Map<String, Object> p) {
        if (p.get(Keys.FOLDER) instanceof String f && !f.trim().isEmpty() && !Util.list(Store.LAYOUT.get(Keys.FOLDERS)).contains(f.trim())) {
            List<Object> names = new ArrayList<>(Util.list(Store.LAYOUT.get(Keys.FOLDERS)));
            names.add(f.trim());
            Store.putLayout(Keys.FOLDERS, names);
            Store.saveLayout();
        }
    }
}
