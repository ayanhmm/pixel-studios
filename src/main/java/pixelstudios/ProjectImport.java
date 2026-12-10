package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A whole new project from one JSON document (New project → Import from JSON; the format is described in
 * static/project-format.json): {project: its settings, images: its common characters, places and things, videos: [a
 * video each, in the video format of {@link Import}]}.
 *
 * <p>{@code POST /projects/import {doc, apply?, choices?}} checks it the same way as a video (every problem an issue
 * with a fix; {@link ImportIssues}) and, with {@code apply: true}, makes it: the project, its creation styles and user
 * instructions, its images, and each video with its scenes.
 */
final class ProjectImport {
    private ProjectImport() {}

    static final String FORMAT = "pixel-studios-project";
    static final List<String> TOP = List.of("format", "version", "exported", "project", "images", "videos");

    /** POST /projects/import: the check (or the import) of one document; null for any other request. */
    static Api.Resp route(Api.Req q) {
        if (!q.is("POST", "projects", "import")) return null;
        Map<String, Object> body = q.body();
        Object doc = body.get("doc");
        if (doc instanceof String str) {
            if (str.length() > Import.MAX_CHARS * 4) return Api.Resp.err(400, "That's too long to be a project (over 8 MB).");
            try { doc = Json.parse(str); } catch (RuntimeException e) { return Api.Resp.err(400, "That isn't JSON: " + e.getMessage()); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return Api.Resp.err(400, "doc must be a JSON object: a project (see the format: /project-format.json)");
        try { return new Run(U.map(dm), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply"))).go(); }
        catch (IOException e) { return Api.Resp.err(500, "The project couldn't be made: " + e.getMessage()); }
    }

    /** One check (and, with apply, one import) of a project document. {@link #go()}: the header, the project's
     *  settings ({@link #projectBody}), its common images, its videos (each checked by an {@link Import.Run} against
     *  the project-to-be), then (importing) {@link #make}. */
    static final class Run extends ImportIssues {
        final Map<String, Object> doc;
        final boolean apply;
        final Map<String, Object> summary = new LinkedHashMap<>();
        /** The project's own user instructions from the document, made as its cards once it exists. */
        final List<Map<String, Object>> instructions = new ArrayList<>();
        /** Its creation style: header → a style's id, or {title, text} for a style to make first (2026-11-30). */
        final Map<String, Object> stylePicks = new LinkedHashMap<>();
        /** (code review 2026-12-08 #48) each kept video's place in the document's list (a left-out entry shifts nothing). */
        final List<Integer> videoAt = new ArrayList<>();

        Run(Map<String, Object> doc, Map<String, Object> choices, boolean apply) { super(choices); this.doc = doc; this.apply = apply; }

        Api.Resp go() throws IOException {
            Api.Resp wrong = checkHeader();
            if (wrong != null) return wrong;
            Map<String, Object> pin = doc.get("project") instanceof Map<?, ?> m ? U.map(m) : null;
            if (pin == null) return Api.Resp.err(400, "A project needs its settings in \"project\": {name, site, …} (see the format: /project-format.json).");
            instructions.clear();
            Map<String, Object> pb = projectBody(pin);
            if (pb == null) return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues, "blocked", "The project needs a name and a site."));
            Map<String, Object> standIn = new LinkedHashMap<>(pb);   // the project-to-be its videos are checked against
            standIn.put("images", new ArrayList<Object>());
            List<Map<String, Object>> images = commonImages(standIn);
            summary.put("project", U.str(pb, "name"));
            summary.put("images_added", (long) images.size());
            summary.put("instructions", (long) instructions.size());
            summary.put("styles", (long) stylePicks.size());
            List<Map<String, Object>> vdocs = new ArrayList<>();
            long scenes = checkVideos(standIn, vdocs);
            summary.put("videos", (long) vdocs.size());
            if (!apply) { summary.put("scenes", scenes); return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues)); }
            return make(pb, images, vdocs);
        }

        /** The document's format (a video's is refused: a 400) and its parts that aren't a project's: notes. */
        Api.Resp checkHeader() {
            if (doc.containsKey("format") && !FORMAT.equals(doc.get("format"))) {
                if ("pixel-studios-video".equals(doc.get("format"))) return Api.Resp.err(400, "That's one video, not a project: import it in a video's editor (⤓ Import), or put it in a project's videos list.");
                note("format", "format", "It says it's “" + doc.get("format") + "”, not a Pixel Studios project (" + FORMAT + "): it's read as one anyway.");
            }
            for (String k : doc.keySet()) if (!TOP.contains(k)) note("unknown:" + k, k, "Not a part of a project (project, images, videos), so it's left out.");
            return null;
        }

        /** Its common images, checked the way a video's are (in a stand-in video that's never kept): {name, kind,
         *  notes, picture (library id or null), gen?} each, also added to the stand-in project. */
        List<Map<String, Object>> commonImages(Map<String, Object> standIn) {
            List<Map<String, Object>> images = new ArrayList<>();
            if (doc.get("images") != null && !(doc.get("images") instanceof List)) { note("images", "images", "images must be a list of {name, kind, notes, picture}: left out."); return images; }
            Map<String, Object> stub = U.obj("id", "new-video", "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", "");
            ImportRun.Run r = new ImportRun.Run(stub, U.obj("images", doc.get("images")), choices, false, "update", false);
            r.project = new LinkedHashMap<>();
            r.prefix = "project.";
            r.wherePrefix = "project → ";
            int i = 0;
            for (Object o : U.list(doc.get("images"))) {
                String where = "images[" + i + "]";
                i++;
                if (images.size() >= Story.MAX) {   // (code review 2026-12-02 #20c) the check says so, as the import does
                    note(where, "images", "A project has at most " + Story.MAX + " common pictures: the ones after the " + Story.MAX + "th are left out.");
                    break;
                }
                Map<String, Object> card = commonImage(r, o, where);
                if (card == null) continue;
                images.add(card);
                U.list(standIn.get("images")).add(U.obj("id", "new:" + U.str(card, "name"), "name", card.get("name"), "kind", card.get("kind"), "library", card.get("picture") == null ? "" : card.get("picture")));
            }
            issues.addAll(r.issues);
            return images;
        }

        /** One common image, or null when it's left out (no name, or its picture's issue says leave it out). */
        Map<String, Object> commonImage(ImportRun.Run r, Object o, String where) {
            Map<String, Object> x = o instanceof String str ? U.obj("name", str) : o instanceof Map<?, ?> mm ? U.map(mm) : null;
            if (x == null || U.str(x, "name").isBlank()) { note("project." + where, "project → " + where, "An image needs a name: left out."); return null; }
            String name = U.str(x, "name").strip();
            if (name.length() > 60) name = U.head(name, 60);
            String kind = Story.KINDS.contains(U.str(x, "kind")) ? U.str(x, "kind") : "character";
            if (U.truthy(x, "kind") && !Story.KINDS.contains(U.str(x, "kind"))) { note("project." + where + ".kind", "project → " + name, "Its kind isn't character, place or thing: it's a thing."); kind = "thing"; }
            String notes = U.str(x, "notes");
            if (notes.length() > 1000) notes = U.head(notes, 1000);
            String pic = U.truthy(x, "picture") ? ImportFileSteps.picture(r, String.valueOf(x.get("picture")), where + ".picture", name) : null;
            if ("skip-item".equals(pic)) return null;
            Map<String, Object> card = U.obj("name", name, "kind", kind, "notes", notes, "picture", pic == null || pic.equals("none") ? null : pic);
            String var = pic == null || pic.equals("none") ? "" : ImportPictureSteps.cardVariant(r, x, where, name, pic);   // (2026-12-03) the card's own variant, by name
            if (!var.isEmpty()) card.put("variant", var);
            if (x.get("gen") != null) {   // got from a prompt at Compile (Generate), as on a video's cards
                String bad = Generate.specError(x.get("gen"), "image", kind);
                if (bad != null) note("project." + where + ".gen", "project → " + name, bad + ": kept without it."); else card.put("gen", x.get("gen"));
            }
            return card;
        }

        /** Its videos (at most 200), each a video document; while checking, each is checked against the project-to-be.
         *  The documents go into vdocs; the number of scenes they'd add. */
        long checkVideos(Map<String, Object> standIn, List<Map<String, Object>> vdocs) {
            List<Object> videos = doc.get("videos") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
            if (doc.get("videos") != null && !(doc.get("videos") instanceof List)) note("videos", "videos", "videos must be a list of videos (each in the video format): left out.");
            if (videos.size() > 200) { note("videos.max", "videos", "At most 200 videos at once: the ones after the 200th are left out."); videos = videos.subList(0, 200); }
            long scenes = 0;
            for (int i = 0; i < videos.size(); i++) {
                if (!(videos.get(i) instanceof Map<?, ?> vm)) { note("videos[" + i + "]", "video " + (i + 1), "A video must be an object (the video format): left out."); continue; }
                Map<String, Object> vd = U.map(vm);
                vdocs.add(vd);
                videoAt.add(i);
                if (apply) continue;
                Map<String, Object> vstub = U.obj("id", "new-video-" + i, "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", "");
                ImportRun.Run vr = new ImportRun.Run(vstub, vd, choices, false, "append", false);
                vr.project = standIn;
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + (U.truthy(vd, "title") ? " (" + U.str(vd, "title") + ")" : "") + " → ";
                vr.go();
                issues.addAll(vr.issues);
                scenes += (long) U.num(vr.summary, "scenes_new");
            }
            return scenes;
        }

        // ---- make it

        /** The project made through New project, then its styles, instructions, images and videos; the answer. */
        Api.Resp make(Map<String, Object> pb, List<Map<String, Object>> images, List<Map<String, Object>> vdocs) throws IOException {
            Api.Resp made = ApiState.call("POST", new LinkedHashMap<>(pb), "projects");
            if (made == null || made.status() != 200) return made == null ? Api.Resp.err(500, "The project couldn't be made.") : made;
            String pid = U.str(U.map(made.body()), "id");
            makeStyles(pid);
            makeInstructions(pid);
            makeImages(pid, images);
            List<Object> rids = makeVideos(pid, vdocs);
            summary.put("video_ids", rids);
            Map<String, Object> project = Store.PROJECTS.get(pid);
            return Api.Resp.ok(U.obj("ok", true, "applied", true, "summary", summary, "issues", issues, "project", project == null ? U.obj("id", pid) : project));
        }

        /** Its creation style: new styles made first (as your cards), then the picks. */
        void makeStyles(String pid) throws IOException {
            if (stylePicks.isEmpty()) return;
            Map<String, Object> picks = new LinkedHashMap<>();
            for (var e : stylePicks.entrySet()) {
                String sid = e.getValue() instanceof String x ? x : null;
                if (sid == null) {
                    Map<String, Object> body = new LinkedHashMap<>(U.map(e.getValue())); body.put("header", e.getKey()); body.put("by", "import");
                    Api.Resp sr = ApiState.call("POST", body, "styles");
                    if (sr != null && sr.status() == 200) sid = U.str(U.map(sr.body()), "id");
                    else failed("styles." + e.getKey(), "style under “" + e.getKey() + "”", sr);   // (2026-12-02 #20c)
                }
                if (sid != null) picks.put(e.getKey(), sid);
            }
            if (!picks.isEmpty()) ApiState.call("POST", U.obj("id", pid, "styles", picks), "projects");
        }

        /** Its own user instructions, as cards of this project. */
        void makeInstructions(String pid) throws IOException {
            for (Map<String, Object> ins : instructions) {
                Map<String, Object> body = new LinkedHashMap<>(ins); body.put("project", pid); body.put("by", "import");
                Api.Resp ir = ApiState.call("POST", body, "instructions");
                if (ir == null || ir.status() != 200) failed("instructions", "instruction “" + U.str(ins, "title") + "”", ir);   // (2026-12-02 #20c)
            }
        }

        /** Its common images, each with its picture. */
        void makeImages(String pid, List<Map<String, Object>> images) throws IOException {
            for (Map<String, Object> im : images) {
                Api.Resp r = ApiState.call("POST", im.get("gen") == null ? U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"))
                        : U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"), "gen", im.get("gen")), "projects", pid, "images");
                if (r == null || r.status() != 200) { failed("images", "common picture “" + U.str(im, "name") + "”", r); continue; }   // (2026-12-02 #20c)
                if (im.get("picture") != null) {
                    Api.Resp pr = ApiState.call("POST", im.get("variant") == null ? U.obj("from_image", im.get("picture")) : U.obj("from_image", im.get("picture"), "variant", im.get("variant")), "projects", pid, "images", U.str(U.map(r.body()), "id"), "image");
                    if (pr == null || pr.status() != 200) failed("images", "the picture of “" + U.str(im, "name") + "”", pr);
                }
            }
        }

        /** Something the import couldn't save, kept as an issue (as a video that couldn't be made is). */
        void failed(String where, String what, Api.Resp r) {
            note(where + ".apply", what, "Couldn't be saved: " + (r == null ? "no answer" : U.map(r.body()).get("error")));
        }

        /** Each video made in the project, then filled by an import of its document; their ids. What couldn't be
         *  saved is kept as an issue. */
        List<Object> makeVideos(String pid, List<Map<String, Object>> vdocs) throws IOException {
            List<Object> rids = new ArrayList<>();
            for (int k = 0; k < vdocs.size(); k++) {
                Map<String, Object> vd = vdocs.get(k);
                int i = k < videoAt.size() ? videoAt.get(k) : k;   // its place in the document, as the check named it
                String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= ProjectChecks.MAX_TITLE ? U.str(vd, "title").strip() : "Video " + (i + 1);
                String stage = "script".equals(vd.get("stage")) ? "script" : "making";
                Api.Resp nr = ApiState.call("POST", U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), "reels");
                if (nr == null || nr.status() != 200) { note("videos[" + i + "].apply", "video " + (i + 1), "Couldn't be made: " + (nr == null ? "no answer" : U.map(nr.body()).get("error"))); continue; }
                String rid = U.str(U.map(nr.body()), "id");
                rids.add(rid);
                Map<String, Object> reel = Store.REELS.get(rid);
                ImportRun.Run vr = new ImportRun.Run(reel, vd, choices, true, "append", false);
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + " → ";
                vr.go();
                for (Object o : vr.issues) if (U.str(U.map(o), "id").contains("apply:")) issues.add(o);
            }
            return rids;
        }

        // ---- the project's settings

        /** The project's settings, each checked on its own as New project checks it; a bad one is an issue and left out.
         *  Null when it can't be made (no name, or no video or clipping site). The parts are checked in this order. */
        Map<String, Object> projectBody(Map<String, Object> in) {
            Map<String, Object> b = new LinkedHashMap<>();
            List<String> known = new ArrayList<>(ProjectChecks.projectFields());
            known.addAll(Scenes.VIDEO_KEYS);
            known.addAll(List.of("templates", "videos", "emotions", "id", "audios", "instructions", "styles", "voices", "elements"));
            String maybe = AddOns.platforms().size() < Store.PLATFORMS.size() ? " (If it's a publishing setting: " + AddOns.NO_PUBLISH + ")" : "";
            for (String k : in.keySet()) if (!known.contains(k)) note("project." + k, "project → " + k, "Not a setting of a project, so it's left out." + maybe);
            if (!projectName(in, b) || !projectSite(in, b)) return null;
            projectLooks(in, b);
            projectThumbnails(in, b);
            projectPublishing(in, b);
            projectVideoDefaults(in, b);
            if (in.containsKey("templates")) b.put("templates", templateIds(in.get("templates"), "project.templates", "project → templates → "));
            projectComponents(in, b);
            projectInstructions(in);
            if (in.containsKey("voices")) {   // its named voices (Default settings → Voice → Voices of this project)
                String bad = ProjectVoices.voicesError(in.get("voices"));
                if (bad != null) note("project.voices", "project → voices", "Voices: " + bad + ": left out.");
                else b.put("voices", ProjectVoices.cleanVoices(in.get("voices")));
            }
            projectStyles(in);
            if (in.containsKey("emotions")) { String bad = Voice.emotionsError(in.get("emotions")); if (bad == null) b.put("emotions", in.get("emotions")); else note("project.emotions", "project → emotions", bad + ": left out."); }
            return b;
        }

        /** Its name (cut to fit); false when it has none. */
        boolean projectName(Map<String, Object> in, Map<String, Object> b) {
            String name = U.str(in, "name").strip();
            if (name.isEmpty()) { note("project.name", "project → name", "A project needs a name."); return false; }
            if (ProjectChecks.projectError(U.obj("name", name)) != null) { note("project.name.long", "project → name", ProjectChecks.projectError(U.obj("name", name)) + ": cut to " + ProjectChecks.MAX_PROJECT_NAME + "."); name = U.head(name, ProjectChecks.MAX_PROJECT_NAME); }
            b.put("name", name);
            return true;
        }

        /** Its site: a video or clipping site, by id or name (else the nearest to choose); false when there's none at all. */
        boolean projectSite(Map<String, Object> in, Map<String, Object> b) {
            String sref = U.str(in, "site").strip(), site = null;
            List<String> ok = new ArrayList<>();
            for (var e : Config.allSites().entrySet()) if (List.of("video", "clipping", "render").contains(Config.siteKind(e.getValue()))) ok.add(e.getKey());
            if (ok.contains(sref)) site = sref;
            else for (String id : ok) if (U.str(Config.allSites().get(id), "name").equalsIgnoreCase(sref) || sameSlug(U.str(Config.allSites().get(id), "name"), sref)) site = id;
            if (site == null) {
                List<String> opts = new ArrayList<>();
                List<String> near = new ArrayList<>();
                for (String id : ok) { String n = slug(U.str(Config.allSites().get(id), "name")); if (!slug(sref).isEmpty() && !n.isEmpty() && (n.contains(slug(sref)) || slug(sref).contains(n) || distance(n, slug(sref)) <= 2)) near.add(id); }
                if (near.isEmpty()) near.addAll(ok.subList(0, Math.min(6, ok.size())));
                for (String id : near) { opts.add(id); opts.add("Use " + U.str(Config.allSites().get(id), "name")); }
                if (opts.isEmpty()) { note("project.site", "project → site", "There's no video or clipping site in Connections to make it on."); return false; }
                site = issue("project.site", "project → site", sref.isEmpty() ? "A project needs its video site (or clipping site): pick one." : "No video or clipping site called “" + sref + "” in Connections.", near.get(0), opts.toArray(new String[0]));
            }
            b.put("site", site);
            return true;
        }

        /** Its texts, format, color, clip length, crop, watermark, sound, timed marks, crop versions and caption site. */
        void projectLooks(Map<String, Object> in, Map<String, Object> b) {
            for (String k : ProjectChecks.projectText()) {
                if (!in.containsKey(k) || in.get(k) == null) continue;
                String bad = ProjectChecks.projectError(U.obj(k, in.get(k)));
                if (bad != null) { note("project." + k, "project → " + k, bad + ": left out."); continue; }
                b.put(k, in.get(k));
            }
            if (in.containsKey("format")) { if (Model.MAIN_FORMATS.contains(U.str(in, "format"))) b.put("format", in.get("format")); else note("project.format", "project → format", "format must be vertical or landscape: it's vertical."); }
            if (in.containsKey("color")) { if (U.str(in, "color").matches("#[0-9a-fA-F]{6}")) b.put("color", in.get("color")); else note("project.color", "project → color", "color must be like #6aa8ff: left out."); }
            if (in.containsKey("clip_length")) { if (in.get("clip_length") instanceof Number) b.put("clip_length", in.get("clip_length")); else note("project.clip_length", "project → clip_length", "clip_length must be a number: left out."); }
            if (in.containsKey("crop")) { String bad = in.get("crop") instanceof Map ? ProjectChecks.cropError(U.map(in.get("crop"))) : "crop must be an object"; if (bad == null) b.put("crop", in.get("crop")); else note("project.crop", "project → crop", "Crop: " + bad + ": its site's crop is used."); }
            if (in.containsKey("brand")) { String bad = Brand.error(in.get("brand")); if (bad == null) b.put("brand", in.get("brand")); else note("project.brand", "project → brand", "Watermark: " + bad + ": left out."); }
            if (in.containsKey("audio")) { String bad = AudioMix.projectAudioError(in.get("audio")); if (bad == null) b.put("audio", in.get("audio")); else note("project.audio", "project → audio", "Sound: " + bad + ": left out."); }
            if (in.containsKey("times")) { String bad = Config.timesError(in.get("times")); if (bad == null) b.put("times", in.get("times")); else note("project.times", "project → times", "Timed marks: " + bad + ": its site's are used."); }
            if (in.containsKey("crops")) {   // (code review 2026-12-02 #20g) checked exactly as the project's save checks them
                Map<String, Object> chk = U.obj("crops", in.get("crops"));
                String bad = in.get("crops") instanceof List ? ProjectRoutes.cleanProjectCrops(chk) : "crops must be a list of at most 4 crop versions";
                if (bad != null) note("project.crops", "project → crops", "Crop versions: " + bad + " Left out.");
                else b.put("crops", chk.get("crops"));
            }
            if (in.containsKey("caption_site")) {
                String c = U.str(in, "caption_site"), id = null;
                if (c.equals("none") || c.isEmpty()) id = c;
                else for (var e : Config.allSites().entrySet()) if ("captions".equals(Config.siteKind(e.getValue())) && (e.getKey().equals(c) || U.str(e.getValue(), "name").equalsIgnoreCase(c))) id = e.getKey();
                if (id != null) { if (!id.isEmpty()) b.put("caption_site", id); } else note("project.caption_site", "project → caption_site", "No caption site called “" + c + "” in Connections → Captions: left out.");
            }
        }

        /** Its thumbnails: the mode, and the pictures of a pool (from your images by name or id). */
        void projectThumbnails(Map<String, Object> in, Map<String, Object> b) {
            if (in.containsKey("thumb_mode")) { if (List.of("template", "pool", "none").contains(U.str(in, "thumb_mode"))) b.put("thumb_mode", in.get("thumb_mode")); else note("project.thumb_mode", "project → thumb_mode", "thumb_mode must be template, pool or none: left out."); }
            if (!in.containsKey("thumb_pool")) return;
            ImportRun.Run r = new ImportRun.Run(U.obj("id", "x", "images", new ArrayList<Object>(), "clips", new ArrayList<Object>(), "project", ""), new LinkedHashMap<>(), choices, false, "update", false);
            r.project = new LinkedHashMap<>(); r.prefix = "project."; r.wherePrefix = "project → ";
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : U.list(in.get("thumb_pool"))) { String id = ImportFileSteps.picture(r, String.valueOf(o), "thumb_pool[" + i + "]", "thumbnail pictures → " + o); i++; if (id != null && !id.equals("none") && !id.equals("skip-item")) ids.add(id); }
            issues.addAll(r.issues);
            b.put("thumb_pool", ids);
        }

        /** Its platforms' publishing settings and the accounts its videos may be posted on (the ones there are; others are left out). */
        void projectPublishing(Map<String, Object> in, Map<String, Object> b) {
            for (AddOns.Platform p : AddOns.platforms()) p.importProject(in, b, (k, wrong) -> note("project." + k, "project → " + k, wrong));
            if (in.get("yt_thumb_style") instanceof Map) b.put("yt_thumb_style", in.get("yt_thumb_style"));
            if (in.containsKey("accounts")) {
                Map<String, Object> links = new LinkedHashMap<>();
                for (String pl : Store.PLATFORMS) {
                    List<Object> ids = new ArrayList<>();
                    for (Object o : U.list(U.map(in.get("accounts")).get(pl))) { if (Accounts.get(pl, String.valueOf(o)) != null) ids.add(String.valueOf(o)); else note("project.accounts." + pl + "." + o, "project → accounts", "No " + Accounts.name(pl) + " account “" + o + "”: left out (connect it, then add it in Edit project)."); }
                    links.put(pl, ids);
                }
                b.put("accounts", links);
            }
        }

        /** What its videos get by default (language, voice, subtitles "on"/"off" too, template by its nearest name…). */
        void projectVideoDefaults(Map<String, Object> in, Map<String, Object> b) {
            for (String k : Scenes.VIDEO_KEYS) if (in.containsKey(k)) {
                Object v = in.get(k);
                if (k.equals("subtitles") && v instanceof String str && List.of("on", "off", "true", "false").contains(str.toLowerCase(Locale.ROOT))) v = str.equalsIgnoreCase("on") || str.equalsIgnoreCase("true");
                String bad = Scenes.videoError(U.obj(k, v));
                if (bad != null && k.equals("template")) {
                    String c = templateIssue("project.template", "project → template", bad + ".", String.valueOf(v), "Leave it out");
                    if (c.startsWith("use:")) b.put("template", c.substring(4));
                    continue;
                }
                if (bad != null) { note("project." + k, "project → " + k, bad + ": left out."); continue; }
                b.put(k, v);
            }
        }

        /** Defaults for every video → Videos and Components → Audio: from Catalog → Videos and Audios, by name or id. */
        void projectComponents(Map<String, Object> in, Map<String, Object> b) {
            if (in.containsKey("videos")) {
                List<Object> ids = new ArrayList<>();
                int i = 0;
                for (Object o : U.list(in.get("videos"))) {
                    if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) as for a video
                        note("project.videos.max", "project → videos", "A project has at most " + Cards.MAX_VIDEOS + " videos: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                        break;
                    }
                    String id = ImportRefs.videoId(o);
                    if (id == null) note("project.videos[" + i + "]", "project → videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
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
                    if (id == null) note("project.audios[" + i + "]", "project → audios → " + r, "No sound called “" + r + "” in Catalog → Audios (add it there first): left out.");
                    else if (!ids.contains(id) && ids.size() < 60) ids.add(id);
                    i++;
                }
                b.put("audios", ids);
            }
            if (in.containsKey("elements") && in.get("elements") != null) {   // Components → Elements: its own ready background elements
                List<String> bad = new ArrayList<>();
                List<Object> els = ImportRefs.elementsIn(in.get("elements"), true, SceneElementFields.MAX_COMPONENT_ELEMENTS, bad);
                for (String x : bad) note("project.elements", "project → elements", x + ".");
                if (els != null && !els.isEmpty()) b.put("elements", els);
            }
        }

        /** The project's own user instructions (its User instructions tab), checked as User instructions → New checks them. */
        void projectInstructions(Map<String, Object> in) {
            if (!in.containsKey("instructions")) return;
            int i = 0;
            if (!(in.get("instructions") instanceof List) || U.list(in.get("instructions")).size() > 50) note("project.instructions", "project → instructions", "instructions must be a list of at most 50 {title, text, group?, enabled?}: left out.");
            else for (Object o : U.list(in.get("instructions"))) {
                Map<String, Object> x = U.map(o);
                Map<String, Object> card = U.obj("title", U.str(x, "title").strip(), "text", U.str(x, "text").strip(), "group", U.str(x, "group").isBlank() ? "Other" : U.str(x, "group").strip(), "enabled", !Boolean.FALSE.equals(x.get("enabled")));
                String bad = Instructions.LIB.error(card);
                if (bad != null) note("project.instructions[" + i + "]", "project → instructions", bad + " Left out.");
                else instructions.add(card);
                i++;
            }
        }

        /** Its creation style: {header: a style's title (one of yours) or {title, text} (made if you don't have it)}. */
        void projectStyles(Map<String, Object> in) {
            if (!in.containsKey("styles")) return;
            if (!(in.get("styles") instanceof Map)) { note("project.styles", "project → styles", "styles must be {header: style title or {title, text}}: left out."); return; }
            for (var e : U.map(in.get("styles")).entrySet()) {
                String h = e.getKey().strip(), where = "project.styles." + h, label = "project → styles → " + h;
                if (Styles.headerError(h) != null) { note(where, label, "A header's name is 1 to 40 characters: left out."); continue; }
                Object v = e.getValue();
                String title = v instanceof Map<?, ?> m ? U.str(U.map(m), "title").strip() : String.valueOf(v).strip();
                Map<String, Object> have = Styles.ALL.values().stream().filter(x -> U.str(x, "header").equals(h) && (U.str(x, "title").equalsIgnoreCase(title) || U.str(x, "id").equals(title))).findFirst().orElse(null);
                if (have != null) { stylePicks.put(h, U.str(have, "id")); continue; }
                if (v instanceof Map<?, ?> m) {
                    Map<String, Object> x = U.obj("header", h, "title", title, "text", U.str(U.map(m), "text").strip());
                    String bad = Styles.error(x);
                    if (bad != null) note(where, label, bad + " Left out.");
                    else { stylePicks.put(h, U.obj("title", title, "text", U.str(x, "text"))); note(where + ".new", label, "“" + title + "” isn't one of your styles yet: it's added to User's instructions → Creation style."); }
                } else note(where, label, "You have no " + h + " style called “" + title + "” (give {title, text} to add one): left out.");
            }
        }
    }
}
