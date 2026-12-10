package pixelstudios.imports;

import pixelstudios.videos.Model;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Accounts;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.videos.AudioMix;
import pixelstudios.voices.Voice;
import pixelstudios.config.Config;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Importing a project: reading and checking its own settings. */
final class ProjectImportSettings {
    // ---- the project's settings

    /** The project's settings, each checked on its own as New project checks it; a bad one is an issue and left out.
     *  Null when it can't be made (no name, or no video or clipping site). The parts are checked in this order. */
    static Map<String, Object> projectBody(ProjectImport.Run imp, Map<String, Object> in) {
        Map<String, Object> b = new LinkedHashMap<>();
        List<String> known = new ArrayList<>(ProjectValidator.projectFields());
        known.addAll(Records.VIDEO_KEYS);
        known.addAll(List.of("templates", "videos", "emotions", "id", "audios", "instructions", "styles", "voices", "elements"));
        String maybe = AddOns.platforms().size() < Store.PLATFORMS.size() ? " (If it's a publishing setting: " + AddOns.NO_PUBLISH + ")" : "";
        for (String k : in.keySet()) if (!known.contains(k)) imp.note("project." + k, "project → " + k, "Not a setting of a project, so it's left out." + maybe);
        if (!projectName(imp, in, b) || !projectSite(imp, in, b)) return null;
        projectLooks(imp, in, b);
        projectThumbnails(imp, in, b);
        projectPublishing(imp, in, b);
        projectVideoDefaults(imp, in, b);
        if (in.containsKey("templates")) b.put("templates", imp.templateIds(in.get("templates"), "project.templates", "project → templates → "));
        projectComponents(imp, in, b);
        projectInstructions(imp, in);
        if (in.containsKey("voices")) {   // its named voices (Default settings → Voice → Voices of this project)
            String bad = ProjectVoices.voicesError(in.get("voices"));
            if (bad != null) imp.note("project.voices", "project → voices", "Voices: " + bad + ": left out.");
            else b.put("voices", ProjectVoices.cleanVoices(in.get("voices")));
        }
        projectStyles(imp, in);
        if (in.containsKey("emotions")) { String bad = Voice.emotionsError(in.get("emotions")); if (bad == null) b.put("emotions", in.get("emotions")); else imp.note("project.emotions", "project → emotions", bad + ": left out."); }
        return b;
    }

    /** Its name (cut to fit); false when it has none. */
    static boolean projectName(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        String name = U.str(in, "name").strip();
        if (name.isEmpty()) { imp.note("project.name", "project → name", "A project needs a name."); return false; }
        if (ProjectValidator.projectError(U.obj("name", name)) != null) { imp.note("project.name.long", "project → name", ProjectValidator.projectError(U.obj("name", name)) + ": cut to " + ProjectValidator.MAX_PROJECT_NAME + "."); name = U.head(name, ProjectValidator.MAX_PROJECT_NAME); }
        b.put("name", name);
        return true;
    }

    /** Its site: a video or clipping site, by id or name (else the nearest to choose); false when there's none at all. */
    static boolean projectSite(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        String sref = U.str(in, "site").strip(), site = null;
        List<String> ok = new ArrayList<>();
        for (var e : SiteData.allSites().entrySet()) if (List.of("video", "clipping", "render").contains(Config.siteKind(e.getValue()))) ok.add(e.getKey());
        if (ok.contains(sref)) site = sref;
        else for (String id : ok) if (U.str(SiteData.allSites().get(id), "name").equalsIgnoreCase(sref) || ProjectImport.Run.sameSlug(U.str(SiteData.allSites().get(id), "name"), sref)) site = id;
        if (site == null) {
            List<String> opts = new ArrayList<>();
            List<String> near = new ArrayList<>();
            for (String id : ok) { String n = ProjectImport.Run.slug(U.str(SiteData.allSites().get(id), "name")); if (!ProjectImport.Run.slug(sref).isEmpty() && !n.isEmpty() && (n.contains(ProjectImport.Run.slug(sref)) || ProjectImport.Run.slug(sref).contains(n) || ProjectImport.Run.distance(n, ProjectImport.Run.slug(sref)) <= 2)) near.add(id); }
            if (near.isEmpty()) near.addAll(ok.subList(0, Math.min(6, ok.size())));
            for (String id : near) { opts.add(id); opts.add("Use " + U.str(SiteData.allSites().get(id), "name")); }
            if (opts.isEmpty()) { imp.note("project.site", "project → site", "There's no video or clipping site in Connections to make it on."); return false; }
            site = imp.issue("project.site", "project → site", sref.isEmpty() ? "A project needs its video site (or clipping site): pick one." : "No video or clipping site called “" + sref + "” in Connections.", near.get(0), opts.toArray(new String[0]));
        }
        b.put("site", site);
        return true;
    }

    /** Its texts, format, color, clip length, crop, watermark, sound, timed marks, crop versions and caption site. */
    static void projectLooks(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (String k : ProjectValidator.projectText()) {
            if (!in.containsKey(k) || in.get(k) == null) continue;
            String bad = ProjectValidator.projectError(U.obj(k, in.get(k)));
            if (bad != null) { imp.note("project." + k, "project → " + k, bad + ": left out."); continue; }
            b.put(k, in.get(k));
        }
        if (in.containsKey("format")) { if (Records.MAIN_FORMATS.contains(U.str(in, "format"))) b.put("format", in.get("format")); else imp.note("project.format", "project → format", "format must be vertical or landscape: it's vertical."); }
        if (in.containsKey("color")) { if (U.str(in, "color").matches("#[0-9a-fA-F]{6}")) b.put("color", in.get("color")); else imp.note("project.color", "project → color", "color must be like #6aa8ff: left out."); }
        if (in.containsKey("clip_length")) { if (in.get("clip_length") instanceof Number) b.put("clip_length", in.get("clip_length")); else imp.note("project.clip_length", "project → clip_length", "clip_length must be a number: left out."); }
        if (in.containsKey("crop")) { String bad = in.get("crop") instanceof Map ? Model.cropError(U.map(in.get("crop"))) : "crop must be an object"; if (bad == null) b.put("crop", in.get("crop")); else imp.note("project.crop", "project → crop", "Crop: " + bad + ": its site's crop is used."); }
        if (in.containsKey("brand")) { String bad = Brand.error(in.get("brand")); if (bad == null) b.put("brand", in.get("brand")); else imp.note("project.brand", "project → brand", "Watermark: " + bad + ": left out."); }
        if (in.containsKey("audio")) { String bad = AudioMix.projectAudioError(in.get("audio")); if (bad == null) b.put("audio", in.get("audio")); else imp.note("project.audio", "project → audio", "Sound: " + bad + ": left out."); }
        if (in.containsKey("times")) { String bad = Config.timesError(in.get("times")); if (bad == null) b.put("times", in.get("times")); else imp.note("project.times", "project → times", "Timed marks: " + bad + ": its site's are used."); }
        if (in.containsKey("crops")) {   // (code review 2026-12-02 #20g) checked exactly as the project's save checks them
            Map<String, Object> chk = U.obj("crops", in.get("crops"));
            String bad = in.get("crops") instanceof List ? ProjectValidator.cleanProjectCrops(chk) : "crops must be a list of at most 4 crop versions";
            if (bad != null) imp.note("project.crops", "project → crops", "Crop versions: " + bad + " Left out.");
            else b.put("crops", chk.get("crops"));
        }
        if (in.containsKey("caption_site")) {
            String c = U.str(in, "caption_site"), id = null;
            if (c.equals("none") || c.isEmpty()) id = c;
            else for (var e : SiteData.allSites().entrySet()) if ("captions".equals(Config.siteKind(e.getValue())) && (e.getKey().equals(c) || U.str(e.getValue(), "name").equalsIgnoreCase(c))) id = e.getKey();
            if (id != null) { if (!id.isEmpty()) b.put("caption_site", id); } else imp.note("project.caption_site", "project → caption_site", "No caption site called “" + c + "” in Connections → Captions: left out.");
        }
    }

    /** Its thumbnails: the mode, and the pictures of a pool (from your images by name or id). */
    static void projectThumbnails(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        if (in.containsKey("thumb_mode")) { if (List.of("template", "pool", "none").contains(U.str(in, "thumb_mode"))) b.put("thumb_mode", in.get("thumb_mode")); else imp.note("project.thumb_mode", "project → thumb_mode", "thumb_mode must be template, pool or none: left out."); }
        if (!in.containsKey("thumb_pool")) return;
        ImportRun.Run r = new ImportRun.Run(U.obj("id", "x", "images", new ArrayList<Object>(), "clips", new ArrayList<Object>(), "project", ""), new LinkedHashMap<>(), imp.choices, false, "update", false);
        r.project = new LinkedHashMap<>(); r.prefix = "project."; r.wherePrefix = "project → ";
        List<Object> ids = new ArrayList<>();
        int i = 0;
        for (Object o : U.list(in.get("thumb_pool"))) { String id = ImportFileSteps.picture(r, String.valueOf(o), "thumb_pool[" + i + "]", "thumbnail pictures → " + o); i++; if (id != null && !id.equals("none") && !id.equals("skip-item")) ids.add(id); }
        imp.issues.addAll(r.issues);
        b.put("thumb_pool", ids);
    }

    /** Its platforms' publishing settings and the accounts its videos may be posted on (the ones there are; others are left out). */
    static void projectPublishing(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (AddOns.Platform p : AddOns.platforms()) p.importProject(in, b, (k, wrong) -> imp.note("project." + k, "project → " + k, wrong));
        if (in.get("yt_thumb_style") instanceof Map) b.put("yt_thumb_style", in.get("yt_thumb_style"));
        if (in.containsKey("accounts")) {
            Map<String, Object> links = new LinkedHashMap<>();
            for (String pl : Store.PLATFORMS) {
                List<Object> ids = new ArrayList<>();
                for (Object o : U.list(U.map(in.get("accounts")).get(pl))) { if (Accounts.get(pl, String.valueOf(o)) != null) ids.add(String.valueOf(o)); else imp.note("project.accounts." + pl + "." + o, "project → accounts", "No " + Accounts.name(pl) + " account “" + o + "”: left out (connect it, then add it in Edit project)."); }
                links.put(pl, ids);
            }
            b.put("accounts", links);
        }
    }

    /** What its videos get by default (language, voice, subtitles "on"/"off" too, template by its nearest name…). */
    static void projectVideoDefaults(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (String k : Records.VIDEO_KEYS) if (in.containsKey(k)) {
            Object v = in.get(k);
            if (k.equals("subtitles") && v instanceof String str && List.of("on", "off", "true", "false").contains(str.toLowerCase(Locale.ROOT))) v = str.equalsIgnoreCase("on") || str.equalsIgnoreCase("true");
            String bad = Scenes.videoError(U.obj(k, v));
            if (bad != null && k.equals("template")) {
                String c = imp.templateIssue("project.template", "project → template", bad + ".", String.valueOf(v), "Leave it out");
                if (c.startsWith("use:")) b.put("template", c.substring(4));
                continue;
            }
            if (bad != null) { imp.note("project." + k, "project → " + k, bad + ": left out."); continue; }
            b.put(k, v);
        }
    }

    /** Defaults for every video → Videos and Components → Audio: from Catalog → Videos and Audios, by name or id. */
    static void projectComponents(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        if (in.containsKey("videos")) {
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : U.list(in.get("videos"))) {
                if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) as for a video
                    imp.note("project.videos.max", "project → videos", "A project has at most " + Cards.MAX_VIDEOS + " videos: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                    break;
                }
                String id = ImportRefs.videoId(o);
                if (id == null) imp.note("project.videos[" + i + "]", "project → videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
                else if (!ids.contains(id)) ids.add(id);
                i++;
            }
            b.put("videos", ids);
        }
        if (in.containsKey("audios")) {
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : U.list(in.get("audios"))) {
                String r = String.valueOf(o).strip(), id = Store.AUDIO.containsKey(r) ? r : null;
                if (id == null) { List<String> hits = new ArrayList<>(); for (var e : Store.AUDIO.entrySet()) if (U.str(e.getValue(), "name").equalsIgnoreCase(r)) hits.add(e.getKey()); if (hits.size() == 1) id = hits.get(0); }
                if (id == null) imp.note("project.audios[" + i + "]", "project → audios → " + r, "No sound called “" + r + "” in Catalog → Audios (add it there first): left out.");
                else if (!ids.contains(id) && ids.size() < 60) ids.add(id);
                i++;
            }
            b.put("audios", ids);
        }
        if (in.containsKey("elements") && in.get("elements") != null) {   // Components → Elements: its own ready background elements
            List<String> bad = new ArrayList<>();
            List<Object> els = ImportRefs.elementsIn(in.get("elements"), true, SceneElementFields.MAX_COMPONENT_ELEMENTS, bad);
            for (String x : bad) imp.note("project.elements", "project → elements", x + ".");
            if (els != null && !els.isEmpty()) b.put("elements", els);
        }
    }

    /** The project's own user instructions (its User instructions tab), checked as User instructions → New checks them. */
    static void projectInstructions(ProjectImport.Run imp, Map<String, Object> in) {
        if (!in.containsKey("instructions")) return;
        int i = 0;
        if (!(in.get("instructions") instanceof List) || U.list(in.get("instructions")).size() > 50) imp.note("project.instructions", "project → instructions", "instructions must be a list of at most 50 {title, text, group?, enabled?}: left out.");
        else for (Object o : U.list(in.get("instructions"))) {
            Map<String, Object> x = U.map(o);
            Map<String, Object> card = U.obj("title", U.str(x, "title").strip(), "text", U.str(x, "text").strip(), "group", U.str(x, "group").isBlank() ? "Other" : U.str(x, "group").strip(), "enabled", !Boolean.FALSE.equals(x.get("enabled")));
            String bad = Instructions.LIB.error(card);
            if (bad != null) imp.note("project.instructions[" + i + "]", "project → instructions", bad + " Left out.");
            else imp.instructions.add(card);
            i++;
        }
    }

    /** Its creation style: {header: a style's title (one of yours) or {title, text} (made if you don't have it)}. */
    static void projectStyles(ProjectImport.Run imp, Map<String, Object> in) {
        if (!in.containsKey("styles")) return;
        if (!(in.get("styles") instanceof Map)) { imp.note("project.styles", "project → styles", "styles must be {header: style title or {title, text}}: left out."); return; }
        for (var e : U.map(in.get("styles")).entrySet()) {
            String h = e.getKey().strip(), where = "project.styles." + h, label = "project → styles → " + h;
            if (Styles.headerError(h) != null) { imp.note(where, label, "A header's name is 1 to 40 characters: left out."); continue; }
            Object v = e.getValue();
            String title = v instanceof Map<?, ?> m ? U.str(U.map(m), "title").strip() : String.valueOf(v).strip();
            Map<String, Object> have = Styles.ALL.values().stream().filter(x -> U.str(x, "header").equals(h) && (U.str(x, "title").equalsIgnoreCase(title) || U.str(x, "id").equals(title))).findFirst().orElse(null);
            if (have != null) { imp.stylePicks.put(h, U.str(have, "id")); continue; }
            if (v instanceof Map<?, ?> m) {
                Map<String, Object> x = U.obj("header", h, "title", title, "text", U.str(U.map(m), "text").strip());
                String bad = Styles.error(x);
                if (bad != null) imp.note(where, label, bad + " Left out.");
                else { imp.stylePicks.put(h, U.obj("title", title, "text", U.str(x, "text"))); imp.note(where + ".new", label, "“" + title + "” isn't one of your styles yet: it's added to User's instructions → Creation style."); }
            } else imp.note(where, label, "You have no " + h + " style called “" + title + "” (give {title, text} to add one): left out.");
        }
    }
}
