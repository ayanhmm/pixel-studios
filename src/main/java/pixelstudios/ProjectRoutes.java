package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Projects: new and edit. */
public final class ProjectRoutes {
    static Api.Resp projects(Api.Req q) {
        Map<String, Object> body = q.body();
        // ---- the left menu's layout: {folders: [names in order], items: [{id, folder}] in order}. Moves projects between
        // folders, reorders them, and keeps empty folders. Folders are only names, so renaming one = sending its projects with the new name.
        if (q.is("POST", "projects", "layout")) {
            List<Object> names = new ArrayList<>();
            for (Object o : U.list(body.get("folders"))) {
                String f = String.valueOf(o).trim();   // a path: "Space/Rockets" is a folder inside "Space"
                if (f.isEmpty() || f.length() > 300 || java.util.Arrays.stream(f.split("/", -1)).anyMatch(b -> b.isBlank() || b.strip().length() > 60))
                    return Api.Resp.err(400, "Folder names must be 1 to 60 characters (a folder inside another is written Parent/Child).");
                String[] bits = f.split("/");
                for (int k = 1; k <= bits.length; k++) { String path = String.join("/", java.util.Arrays.copyOf(bits, k)); if (!names.contains(path)) names.add(path); }   // its parents too
            }
            List<Object> order = new ArrayList<>();
            for (Object o : U.list(body.get("items")))   // (code review 2026-12-08 #12) every id first: an unknown one changes nothing
                if (!Store.PROJECTS.containsKey(U.str(U.map(o), "id"))) return Api.Resp.err(400, "Unknown project: " + U.str(U.map(o), "id"));
            for (Object o : U.list(body.get("items"))) {
                Map<String, Object> it = U.map(o);
                Map<String, Object> p = Store.PROJECTS.get(U.str(it, "id"));
                String f = U.str(it, "folder").trim();
                if (!f.isEmpty() && !names.contains(f)) names.add(f);
                if (!f.equals(U.str(p, "folder").trim())) { p.put("folder", f); StoreSaves.saveProject(p); }
                if (!order.contains(U.str(p, "id"))) order.add(U.str(p, "id"));
            }
            for (String id : Store.PROJECTS.keySet()) if (!order.contains(id)) order.add(id);
            Store.LAYOUT.put("folders", names);
            Store.LAYOUT.put("order", order);
            Store.saveLayout();
            return Api.Resp.ok(U.obj("folders", ProjectChecks.folders(), "order", order));
        }
        Api.Resp pimp = ProjectImport.route(q);   // a whole new project from JSON (New project → Import from JSON)
        if (pimp != null) return pimp;
        Api.Resp vimp = ImportFiles.videoRoute(q);   // a whole new video from JSON (New video → Import from JSON)
        if (vimp != null) return vimp;
        if (q.is("POST", "projects")) return saveProject(body);   // New project, Edit project
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("projects")) {
            String pid = q.parts().get(1);
            for (Map<String, Object> r : Store.REELS.values())
                if (U.str(r, "project").equals(pid)) return Api.Resp.err(400, "Delete this project's reels first.");
            Map<String, Object> gone = Store.PROJECTS.remove(pid);
            if (gone != null) {
                List<Path> files = new ArrayList<>(java.util.Arrays.asList(Store.projectPath(pid), Bin.picture(U.str(gone, "picture"))));   // into Recently deleted
                for (Map<String, Object> x : U.maps(gone.get("images"))) files.add(Bin.picture(U.str(x, "image")));
                Bin.put("project", U.str(gone, "name"), files, U.obj("id", pid));
            }
            return Api.Resp.ok(U.obj("ok", true));
        }
        // ---- a project's picture: POST raw image bytes (header X-Filename), DELETE to remove
        // ---- the template from a picture in Catalog → Images: POST {image}
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail-from") && q.method().equals("POST")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
            if (p == null || img == null) return Api.Resp.err(404, "No such project or picture.");
            try {
                Map<String, Object> before = Json.copy(p);   // its existing videos keep the template they had
                Map<String, Object> tpl = U.map(p.get("yt_thumb"));
                String saved = Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(p, "name") + " template", 1920);
                if (!Model.hasVideos(p)) Images.delete(U.str(tpl, "image"));
                tpl.put("image", saved);
                if (!tpl.containsKey("auto")) tpl.put("auto", true);
                p.put("yt_thumb", tpl);
                StoreSaves.saveProject(p);
                Model.freezeForVideos(before, p);
                return Api.Resp.ok(p);
            } catch (IOException e) { return Api.Resp.err(500, "Couldn't use that picture: " + e.getMessage()); }
        }
        // ---- a project's YouTube thumbnail template (the video's title is written over it): POST raw picture, DELETE
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("thumbnail")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            if (p == null) return Api.Resp.err(404, "No such project.");
            try { return Extras.projectThumb(q, p); } catch (IOException e) { return Api.Resp.err(500, "Couldn't save the picture: " + e.getMessage()); }
        }
        if (q.parts().size() == 3 && q.parts().get(0).equals("projects") && q.parts().get(2).equals("picture")) {
            Map<String, Object> p = Store.PROJECTS.get(q.parts().get(1));
            if (p == null) return Api.Resp.err(404, "Project not found");
            if (q.method().equals("POST")) {
                if (q.upload() == null) return Api.Resp.err(400, "Send the picture's bytes.");
                String saved;
                try {
                    saved = Images.save(q.upload(), q.filename(), "projects", U.str(p, "id"), 320);
                } catch (IllegalArgumentException | IOException e) {
                    return Api.Resp.err(400, e.getMessage());
                }
                Images.delete(U.str(p, "picture"));
                p.put("picture", saved);
                StoreSaves.saveProject(p);
                return Api.Resp.ok(p);
            }
            if (q.method().equals("DELETE")) {
                Images.delete(U.str(p, "picture"));
                p.remove("picture");
                StoreSaves.saveProject(p);
                return Api.Resp.ok(p);
            }
        }
        return null;
    }

    // ---- New project and Edit project: POST /projects {id?, settings…}

    /** New project (no id, or one there's no project with) or Edit project: the body checked (the first problem is
     *  the 400), a new project made from its site's catalog marks, the settings sent put in, and the project saved.
     *  Its existing videos keep the settings they had (Model.freezeForVideos); new ones get the new defaults. */
    private static Api.Resp saveProject(Map<String, Object> body) {
        String bad = projectBodyError(body);
        if (bad != null) return Api.Resp.err(400, bad);
        String pid = U.str(body, "id");
        Map<String, Object> p = pid.isEmpty() ? null : Store.PROJECTS.get(pid);
        if (p == null) {
            if (!U.truthy(body, "site")) return Api.Resp.err(400, "Pick a site.");
            p = newProject(body, pid);
            pid = U.str(p, "id");
        }
        Map<String, Object> before = Json.copy(p);   // what its existing videos have been using
        applyProject(p, body);
        Store.PROJECTS.put(pid, p);
        StoreSaves.saveProject(p);
        int kept = before.containsKey("id") ? Model.freezeForVideos(before, p) : 0;   // existing videos keep their settings; new ones get the new defaults
        return Api.Resp.ok(ReelRoutes.projectAnswer(p, kept));
    }

    /** Every check of a New/Edit project body, in this order (so the first problem found is the one reported): the
     *  whole 400 message, or null. On the way it puts the body's times, crop versions and accounts in their saved form. */
    static String projectBodyError(Map<String, Object> body) {
        if (U.truthy(body, "id") && !Store.okId(U.str(body, "id"))) return "A project's id is letters, digits, - and _ only.";   // (2026-12-02) it names its file
        String bad = projectSettingsError(body);
        if (bad == null) bad = cleanProjectCrops(body);
        for (AddOns.Platform p : AddOns.platforms()) if (bad == null) bad = p.projectError(body);
        if (bad == null) bad = cleanProjectAccounts(body);
        return bad;
    }

    /** The checks of a project's name and texts, site, format, crop, watermark, sound, timed marks and trims, what its
     *  videos get by default, caption site and thumbnails (the 400 message, or null). The times are cleaned (or made
     *  from the older trim form). */
    static String projectSettingsError(Map<String, Object> body) {
        String badText = ProjectChecks.projectError(body);
        if (badText != null) return badText + ".";
        if (body.containsKey("site") && !Config.allSites().containsKey(U.str(body, "site"))) return "Unknown site '" + U.str(body, "site") + "'.";
        if (body.containsKey("site") && !List.of("video", "clipping", "render").contains(Config.siteKind(Config.allSites().get(U.str(body, "site")))))
            return "A project is made on a video generation or clipping site; caption, audio and image sites are used on the finished video.";
        if (body.containsKey("format") && !Model.MAIN_FORMATS.contains(U.str(body, "format"))) return "format must be 'vertical' or 'landscape'";
        if (body.containsKey("crop")) {
            String bad = ProjectChecks.cropError(U.map(body.get("crop")));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get("brand"));
        if (badMark != null) return "Watermark: " + badMark;
        String badSound = AudioMix.projectAudioError(body.get("audio"));
        if (badSound != null) return "Sound: " + badSound;
        String badTimes = Config.timesError(body.get("times"));
        if (badTimes != null) return "Timed marks: " + badTimes;
        if (body.get("times") != null) body.put("times", ProjectChecks.cleanTimes(U.list(body.get("times"))));
        else if (body.get("trim") instanceof Map<?, ?> tr)   // the older form: the first / last seconds
            body.put("times", Config.timesFromTrim(U.num(U.map(tr), "start"), U.num(U.map(tr), "end")));
        if (body.get("trim") != null) {
            Map<String, Object> t = U.map(body.get("trim"));
            if (U.num(t, "start") < 0 || U.num(t, "start") > 15 || U.num(t, "end") < 0 || U.num(t, "end") > 15) return "Trims are 0 to 15 seconds.";
        }
        String badScenes = Scenes.videoError(body);
        if (badScenes == null) badScenes = Voice.emotionsError(body.get("emotions"));   // its own emotion table (expressive voices)
        if (badScenes == null) badScenes = SceneElementFields.listsError(body, false);
        if (badScenes != null) return badScenes;
        if (U.truthy(body, "caption_site") && !U.str(body, "caption_site").equals("none") && !"captions".equals(Config.siteKind(Config.allSites().get(U.str(body, "caption_site")))))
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

    /** Its extra crop versions (at most 4), each made from every clip alongside the main one: each checked and put in
     *  its saved form {id, name, shape, preset, lock, top, bottom, left, right, width?, height?}. The 400 message, or null. */
    static String cleanProjectCrops(Map<String, Object> body) {
        if (!body.containsKey("crops")) return null;
        List<Object> vs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Object o : U.list(body.get("crops"))) {
            Map<String, Object> v = U.map(o);
            String shape = U.str(v, "shape");
            boolean custom = shape.equals("custom");
            if (custom) {
                String bad = Model.sizeError(v.get("width"), v.get("height"));
                if (bad != null) return "Custom size: " + bad + ".";
            }
            if (!custom && !Model.SIZES.containsKey(shape)) return "A crop version's shape must be one of " + String.join(", ", new java.util.TreeSet<>(Model.SIZES.keySet())) + ".";
            String preset = U.str(v, "preset");   // which platform it's for ("ig-post-square"…): only a label for the page
            if (!preset.matches("[a-z0-9-]{0,40}")) return "Bad preset.";
            String name = U.str(v, "name").trim();
            if (name.isEmpty()) name = custom ? (long) U.num(v, "width") + "×" + (long) U.num(v, "height") : Model.SHAPE_NAMES.get(shape);
            if (name.length() > 40) return "Crop version names are at most 40 characters.";
            String bad = ProjectChecks.cropError(v);
            if (bad != null) return name + ": " + bad;
            String id = U.str(v, "id");
            if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("v");
            ids.add(id);
            Map<String, Object> out = U.obj("id", id, "name", name, "shape", shape, "preset", preset, "lock", U.truthy(v, "lock"),
                    "top", U.num(v, "top"), "bottom", U.num(v, "bottom"), "left", U.num(v, "left"), "right", U.num(v, "right"));
            if (custom) { out.put("width", (long) U.num(v, "width")); out.put("height", (long) U.num(v, "height")); }
            vs.add(out);
        }
        if (vs.size() > 4) return "At most 4 extra crop versions.";
        body.put("crops", vs);
        return null;
    }

    /** {"instagram": [ids], "youtube": [ids]}: where this project's videos may be published, each an account there
     *  is (once each). The 400 message, or null. */
    static String cleanProjectAccounts(Map<String, Object> body) {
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

    /** A new project (id pid, or one made from its name): it starts from its site's catalog marks, a crop that cuts
     *  its watermark areas away and its start/end trims. A crop sent that cuts nothing is dropped from the body (the
     *  site's is kept). */
    static Map<String, Object> newProject(Map<String, Object> body, String pid) {
        if (pid.isEmpty()) pid = U.slug(body.containsKey("name") ? U.str(body, "name") : "project", "item") + "-" + U.hex(2);
        String site0 = U.str(body, "site");
        double[] tr0 = Config.siteTrim(site0);
        Map<String, Object> p = U.obj("id", pid, "created", U.stamp(), "format", "vertical", "voice_style", "expressive",   // new projects speak expressively (2026-11-28); older ones keep theirs
                "crop", Config.cropFromAreas(Config.siteAreas(site0, U.str(body, "format").equals("landscape") ? "landscape" : "vertical")),
                "trim", U.obj("start", tr0[0], "end", tr0[1]), "times", Config.siteTimes(site0));
        Map<String, Object> bc = U.map(body.get("crop"));
        if (bc.isEmpty() || List.of("top", "bottom", "left", "right").stream().allMatch(k -> U.num(bc, k) == 0)) body.remove("crop");
        return p;
    }

    /** The checked body's settings put into the project: its fields, what its videos get by default, its emotion
     *  table, lists (templates, voices, styles, audios, videos), thumbnails and folder. */
    static void applyProject(Map<String, Object> p, Map<String, Object> body) {
        for (String k : ProjectChecks.projectFields()) if (body.containsKey(k)) p.put(k, body.get(k));
        Scenes.applyVideo(p, body);   // what its videos get by default: language, voice, subtitles, template, music mood, maker, camera, voice style and model
        if (body.containsKey("emotions")) { if (body.get("emotions") == null || U.map(body.get("emotions")).isEmpty()) p.remove("emotions"); else p.put("emotions", Voice.cleanEmotions(body.get("emotions"))); }
        SceneElementFields.applyLists(p, body, false);   // the templates it uses (its default among them)
        if (U.truthy(p, "template") && !U.list(p.get("templates")).contains(U.str(p, "template"))) {
            List<Object> ts = new ArrayList<>(U.list(p.get("templates"))); ts.add(0, U.str(p, "template")); p.put("templates", ts);
        }
        applyProjectThumbnails(p, body);
        rememberFolder(p);
    }

    /** Its YouTube thumbnails: how the title is written on the template ({color, place: top|middle|bottom, auto}), and
     *  the mode (thumb_mode alone decides, Extras.thumbMode; the old box yt_thumb.auto follows it, and an old client
     *  turning that box off while on the template means "none"). */
    static void applyProjectThumbnails(Map<String, Object> p, Map<String, Object> body) {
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
    static void rememberFolder(Map<String, Object> p) {
        if (p.get("folder") instanceof String f && !f.trim().isEmpty() && !U.list(Store.LAYOUT.get("folders")).contains(f.trim())) {
            List<Object> names = new ArrayList<>(U.list(Store.LAYOUT.get("folders")));
            names.add(f.trim());
            Store.LAYOUT.put("folders", names);
            Store.saveLayout();
        }
    }
}
