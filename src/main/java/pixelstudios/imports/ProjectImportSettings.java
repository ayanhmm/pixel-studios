package pixelstudios.imports;

import pixelstudios.util.Keys;
import pixelstudios.videos.Model;
import pixelstudios.scenes.validation.SceneListsValidator;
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
import pixelstudios.catalog.Deliveries;
import pixelstudios.config.Config;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Util;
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
        known.addAll(List.of("templates", "videos", "sound", "emotions", "id", "audios", "instructions", "styles", "voices", "elements"));
        String maybe = AddOns.platforms().size() < Store.PLATFORMS.size() ? " (If it's a publishing setting: " + AddOns.NO_PUBLISH + ")" : "";
        for (String k : in.keySet()) if (!known.contains(k)) imp.note("project." + k, "project → " + k, "Not a setting of a project, so it's left out." + maybe);
        if (!projectName(imp, in, b) || !projectSite(imp, in, b)) return null;
        projectLooks(imp, in, b);
        projectThumbnails(imp, in, b);
        projectPublishing(imp, in, b);
        projectVideoDefaults(imp, in, b);
        if (in.containsKey(Keys.TEMPLATES)) b.put(Keys.TEMPLATES, imp.templateIds(in.get(Keys.TEMPLATES), "project.templates", "project → templates → "));
        if (in.containsKey(Keys.SOUND)) {   // its baseline audio (Default settings → Style)
            String bad = SceneListsValidator.error(Util.obj(Keys.SOUND, in.get(Keys.SOUND)), false);
            if (bad == null) b.put(Keys.SOUND, in.get(Keys.SOUND)); else imp.note("project.sound", "project → sound", bad + ": left out.");
        }
        projectComponents(imp, in, b);
        projectInstructions(imp, in);
        if (in.containsKey(Keys.VOICES)) {   // its named voices (Default settings → Voice → Voices of this project)
            String bad = ProjectVoices.voicesError(in.get(Keys.VOICES));
            if (bad != null) imp.note("project.voices", "project → voices", "Voices: " + bad + ": left out.");
            else b.put(Keys.VOICES, ProjectVoices.cleanVoices(in.get(Keys.VOICES)));
        }
        projectStyles(imp, in);
        if (in.containsKey(Keys.EMOTIONS)) { String bad = Deliveries.chosenError(in.get(Keys.EMOTIONS)); if (bad == null) b.put(Keys.EMOTIONS, in.get(Keys.EMOTIONS)); else imp.note("project.emotions", "project → emotions", bad + ": left out."); }
        return b;
    }

    /** Its name (cut to fit); false when it has none. */
    static boolean projectName(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        String name = Util.str(in, Keys.NAME).strip();
        if (name.isEmpty()) { imp.note("project.name", "project → name", "A project needs a name."); return false; }
        if (ProjectValidator.projectError(Util.obj(Keys.NAME, name)) != null) { imp.note("project.name.long", "project → name", ProjectValidator.projectError(Util.obj(Keys.NAME, name)) + ": cut to " + ProjectValidator.MAX_PROJECT_NAME + "."); name = Util.head(name, ProjectValidator.MAX_PROJECT_NAME); }
        b.put(Keys.NAME, name);
        return true;
    }

    /** Its site: a video or clipping site, by id or name (else the nearest to choose); false when there's none at all. */
    static boolean projectSite(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        String sref = Util.str(in, Keys.SITE).strip(), site = null;
        List<String> ok = new ArrayList<>();
        for (var e : SiteData.allSites().entrySet()) if (List.of("video", "clipping", "render").contains(Config.siteKind(e.getValue()))) ok.add(e.getKey());
        if (ok.contains(sref)) site = sref;
        else for (String id : ok) if (Util.str(SiteData.allSites().get(id), Keys.NAME).equalsIgnoreCase(sref) || ProjectImport.Run.sameSlug(Util.str(SiteData.allSites().get(id), Keys.NAME), sref)) site = id;
        if (site == null) {
            List<String> opts = new ArrayList<>();
            List<String> near = new ArrayList<>();
            for (String id : ok) { String n = ProjectImport.Run.slug(Util.str(SiteData.allSites().get(id), Keys.NAME)); if (!ProjectImport.Run.slug(sref).isEmpty() && !n.isEmpty() && (n.contains(ProjectImport.Run.slug(sref)) || ProjectImport.Run.slug(sref).contains(n) || ProjectImport.Run.distance(n, ProjectImport.Run.slug(sref)) <= 2)) near.add(id); }
            if (near.isEmpty()) near.addAll(ok.subList(0, Math.min(6, ok.size())));
            for (String id : near) { opts.add(id); opts.add("Use " + Util.str(SiteData.allSites().get(id), Keys.NAME)); }
            if (opts.isEmpty()) { imp.note("project.site", "project → site", "There's no video or clipping site in Connections to make it on."); return false; }
            site = imp.issue("project.site", "project → site", sref.isEmpty() ? "A project needs its video site (or clipping site): pick one." : "No video or clipping site called “" + sref + "” in Connections.", near.get(0), opts.toArray(new String[0]));
        }
        b.put(Keys.SITE, site);
        return true;
    }

    /** Its texts, format, color, clip length, crop, watermark, sound, timed marks, crop versions and caption site. */
    static void projectLooks(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (String k : ProjectValidator.projectText()) {
            if (!in.containsKey(k) || in.get(k) == null) continue;
            String bad = ProjectValidator.projectError(Util.obj(k, in.get(k)));
            if (bad != null) { imp.note("project." + k, "project → " + k, bad + ": left out."); continue; }
            b.put(k, in.get(k));
        }
        if (in.containsKey(Keys.FORMAT)) { if (Records.MAIN_FORMATS.contains(Util.str(in, Keys.FORMAT))) b.put(Keys.FORMAT, in.get(Keys.FORMAT)); else imp.note("project.format", "project → format", "format must be vertical or landscape: it's vertical."); }
        if (in.containsKey(Keys.COLOR)) { if (Util.str(in, Keys.COLOR).matches("#[0-9a-fA-F]{6}")) b.put(Keys.COLOR, in.get(Keys.COLOR)); else imp.note("project.color", "project → color", "color must be like #6aa8ff: left out."); }
        if (in.containsKey(Keys.CLIP_LENGTH)) { if (in.get(Keys.CLIP_LENGTH) instanceof Number) b.put(Keys.CLIP_LENGTH, in.get(Keys.CLIP_LENGTH)); else imp.note("project.clip_length", "project → clip_length", "clip_length must be a number: left out."); }
        if (in.containsKey(Keys.CROP)) { String bad = in.get(Keys.CROP) instanceof Map ? Model.cropError(Util.map(in.get(Keys.CROP))) : "crop must be an object"; if (bad == null) b.put(Keys.CROP, in.get(Keys.CROP)); else imp.note("project.crop", "project → crop", "Crop: " + bad + ": its site's crop is used."); }
        if (in.containsKey(Keys.BRAND)) { String bad = Brand.error(in.get(Keys.BRAND)); if (bad == null) b.put(Keys.BRAND, in.get(Keys.BRAND)); else imp.note("project.brand", "project → brand", "Watermark: " + bad + ": left out."); }
        if (in.containsKey(Keys.AUDIO)) { String bad = AudioMix.projectAudioError(in.get(Keys.AUDIO)); if (bad == null) b.put(Keys.AUDIO, in.get(Keys.AUDIO)); else imp.note("project.audio", "project → audio", "Sound: " + bad + ": left out."); }
        if (in.containsKey(Keys.TIMES)) { String bad = Config.timesError(in.get(Keys.TIMES)); if (bad == null) b.put(Keys.TIMES, in.get(Keys.TIMES)); else imp.note("project.times", "project → times", "Timed marks: " + bad + ": its site's are used."); }
        if (in.containsKey(Keys.CROPS)) {   // (code review 2026-12-02 #20g) checked exactly as the project's save checks them
            Map<String, Object> chk = Util.obj(Keys.CROPS, in.get(Keys.CROPS));
            String bad = in.get(Keys.CROPS) instanceof List ? ProjectValidator.cleanProjectCrops(chk) : "crops must be a list of at most 4 crop versions";
            if (bad != null) imp.note("project.crops", "project → crops", "Crop versions: " + bad + " Left out.");
            else b.put(Keys.CROPS, chk.get(Keys.CROPS));
        }
        if (in.containsKey(Keys.CAPTION_SITE)) {
            String c = Util.str(in, Keys.CAPTION_SITE), id = null;
            if (c.equals("none") || c.isEmpty()) id = c;
            else for (var e : SiteData.allSites().entrySet()) if ("captions".equals(Config.siteKind(e.getValue())) && (e.getKey().equals(c) || Util.str(e.getValue(), Keys.NAME).equalsIgnoreCase(c))) id = e.getKey();
            if (id != null) { if (!id.isEmpty()) b.put(Keys.CAPTION_SITE, id); } else imp.note("project.caption_site", "project → caption_site", "No caption site called “" + c + "” in Connections → Captions: left out.");
        }
    }

    /** Its thumbnails: the mode, and the pictures of a pool (from your images by name or id). */
    static void projectThumbnails(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        if (in.containsKey(Keys.THUMB_MODE)) { if (List.of("template", "pool", "none").contains(Util.str(in, Keys.THUMB_MODE))) b.put(Keys.THUMB_MODE, in.get(Keys.THUMB_MODE)); else imp.note("project.thumb_mode", "project → thumb_mode", "thumb_mode must be template, pool or none: left out."); }
        if (!in.containsKey(Keys.THUMB_POOL)) return;
        ImportRun.Run r = new ImportRun.Run(Util.obj(Keys.ID, "x", Keys.IMAGES, new ArrayList<Object>(), Keys.CLIPS, new ArrayList<Object>(), Keys.PROJECT, ""), new LinkedHashMap<>(), imp.choices, false, "update", false);
        r.project = new LinkedHashMap<>(); r.prefix = "project."; r.wherePrefix = "project → ";
        List<Object> ids = new ArrayList<>();
        int i = 0;
        for (Object o : Util.list(in.get(Keys.THUMB_POOL))) { String id = ImportFileSteps.picture(r, String.valueOf(o), "thumb_pool[" + i + "]", "thumbnail pictures → " + o); i++; if (id != null && !id.equals("none") && !id.equals("skip-item")) ids.add(id); }
        imp.issues.addAll(r.issues);
        b.put(Keys.THUMB_POOL, ids);
    }

    /** Its platforms' publishing settings and the accounts its videos may be posted on (the ones there are; others are left out). */
    static void projectPublishing(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (AddOns.Platform p : AddOns.platforms()) p.importProject(in, b, (k, wrong) -> imp.note("project." + k, "project → " + k, wrong));
        if (in.get(Keys.YT_THUMB_STYLE) instanceof Map) b.put(Keys.YT_THUMB_STYLE, in.get(Keys.YT_THUMB_STYLE));
        if (in.containsKey(Keys.ACCOUNTS)) {
            Map<String, Object> links = new LinkedHashMap<>();
            for (String pl : Store.PLATFORMS) {
                List<Object> ids = new ArrayList<>();
                for (Object o : Util.list(Util.map(in.get(Keys.ACCOUNTS)).get(pl))) { if (Accounts.get(pl, String.valueOf(o)) != null) ids.add(String.valueOf(o)); else imp.note("project.accounts." + pl + "." + o, "project → accounts", "No " + Accounts.name(pl) + " account “" + o + "”: left out (connect it, then add it in Edit project)."); }
                links.put(pl, ids);
            }
            b.put(Keys.ACCOUNTS, links);
        }
    }

    /** What its videos get by default (language, voice, subtitles "on"/"off" too, template by its nearest name…). */
    static void projectVideoDefaults(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        for (String k : Records.VIDEO_KEYS) if (in.containsKey(k)) {
            Object v = in.get(k);
            if (k.equals("subtitles") && v instanceof String str && List.of("on", "off", "true", "false").contains(str.toLowerCase(Locale.ROOT))) v = str.equalsIgnoreCase("on") || str.equalsIgnoreCase("true");
            String bad = Scenes.videoError(Util.obj(k, v));
            if (bad != null && k.equals("template")) {
                String c = imp.templateIssue("project.template", "project → template", bad + ".", String.valueOf(v), "Leave it out");
                if (c.startsWith("use:")) b.put(Keys.TEMPLATE, c.substring(4));
                continue;
            }
            if (bad != null) { imp.note("project." + k, "project → " + k, bad + ": left out."); continue; }
            b.put(k, v);
        }
    }

    /** Defaults for every video → Videos and Components → Audio: from Catalog → Videos and Audios, by name or id. */
    static void projectComponents(ProjectImport.Run imp, Map<String, Object> in, Map<String, Object> b) {
        if (in.containsKey(Keys.VIDEOS)) {
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : Util.list(in.get(Keys.VIDEOS))) {
                if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) as for a video
                    imp.note("project.videos.max", "project → videos", "A project has at most " + Cards.MAX_VIDEOS + " videos: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                    break;
                }
                String id = ImportRefs.videoId(o);
                if (id == null) imp.note("project.videos[" + i + "]", "project → videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
                else if (!ids.contains(id)) ids.add(id);
                i++;
            }
            b.put(Keys.VIDEOS, ids);
        }
        if (in.containsKey(Keys.AUDIOS)) {
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : Util.list(in.get(Keys.AUDIOS))) {
                String r = String.valueOf(o).strip(), id = Store.AUDIO.containsKey(r) ? r : null;
                if (id == null) { List<String> hits = new ArrayList<>(); for (var e : Store.AUDIO.entrySet()) if (Util.str(e.getValue(), Keys.NAME).equalsIgnoreCase(r)) hits.add(e.getKey()); if (hits.size() == 1) id = hits.get(0); }
                if (id == null) imp.note("project.audios[" + i + "]", "project → audios → " + r, "No sound called “" + r + "” in Catalog → Audios (add it there first): left out.");
                else if (!ids.contains(id) && ids.size() < 60) ids.add(id);
                i++;
            }
            b.put(Keys.AUDIOS, ids);
        }
        if (in.containsKey(Keys.ELEMENTS) && in.get(Keys.ELEMENTS) != null) {   // Components → Elements: its own ready background elements
            List<String> bad = new ArrayList<>();
            List<Object> els = ImportRefs.elementsIn(in.get(Keys.ELEMENTS), true, SceneElementFields.MAX_COMPONENT_ELEMENTS, bad);
            for (String x : bad) imp.note("project.elements", "project → elements", x + ".");
            if (els != null && !els.isEmpty()) b.put(Keys.ELEMENTS, els);
        }
    }

    /** The project's own user instructions (its User instructions tab), checked as User instructions → New checks them. */
    static void projectInstructions(ProjectImport.Run imp, Map<String, Object> in) {
        if (!in.containsKey(Keys.INSTRUCTIONS)) return;
        int i = 0;
        if (!(in.get(Keys.INSTRUCTIONS) instanceof List) || Util.list(in.get(Keys.INSTRUCTIONS)).size() > 50) imp.note("project.instructions", "project → instructions", "instructions must be a list of at most 50 {title, text, group?, enabled?}: left out.");
        else for (Object o : Util.list(in.get(Keys.INSTRUCTIONS))) {
            Map<String, Object> x = Util.map(o);
            Map<String, Object> card = Util.obj(Keys.TITLE, Util.str(x, Keys.TITLE).strip(), Keys.TEXT, Util.str(x, Keys.TEXT).strip(), Keys.GROUP, Util.str(x, Keys.GROUP).isBlank() ? "Other" : Util.str(x, Keys.GROUP).strip(), Keys.ENABLED, !Boolean.FALSE.equals(x.get(Keys.ENABLED)));
            String bad = Instructions.LIB.error(card);
            if (bad != null) imp.note("project.instructions[" + i + "]", "project → instructions", bad + " Left out.");
            else imp.instructions.add(card);
            i++;
        }
    }

    /** Its creation style: {header: a style's title (one of yours) or {title, text} (made if you don't have it)}. */
    static void projectStyles(ProjectImport.Run imp, Map<String, Object> in) {
        if (!in.containsKey(Keys.STYLES)) return;
        if (!(in.get(Keys.STYLES) instanceof Map)) { imp.note("project.styles", "project → styles", "styles must be {header: style title or {title, text}}: left out."); return; }
        for (var e : Util.map(in.get(Keys.STYLES)).entrySet()) {
            String h = e.getKey().strip(), where = "project.styles." + h, label = "project → styles → " + h;
            if (Styles.headerError(h) != null) { imp.note(where, label, "A header's name is 1 to 40 characters: left out."); continue; }
            Object v = e.getValue();
            String title = v instanceof Map<?, ?> m ? Util.str(Util.map(m), Keys.TITLE).strip() : String.valueOf(v).strip();
            Map<String, Object> have = Styles.ALL.values().stream().filter(x -> Util.str(x, Keys.HEADER).equals(h) && (Util.str(x, Keys.TITLE).equalsIgnoreCase(title) || Util.str(x, Keys.ID).equals(title))).findFirst().orElse(null);
            if (have != null) { imp.stylePicks.put(h, Util.str(have, Keys.ID)); continue; }
            if (v instanceof Map<?, ?> m) {
                Map<String, Object> x = Util.obj(Keys.HEADER, h, Keys.TITLE, title, Keys.TEXT, Util.str(Util.map(m), Keys.TEXT).strip());
                String bad = Styles.error(x);
                if (bad != null) imp.note(where, label, bad + " Left out.");
                else { imp.stylePicks.put(h, Util.obj(Keys.TITLE, title, Keys.TEXT, Util.str(x, Keys.TEXT))); imp.note(where + ".new", label, "“" + title + "” isn't one of your styles yet: it's added to User's instructions → Creation style."); }
            } else imp.note(where, label, "You have no " + h + " style called “" + title + "” (give {title, text} to add one): left out.");
        }
    }
}
