package pixelstudios.imports;

import pixelstudios.http.Internal;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Story;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
public final class ProjectImport {
    private ProjectImport() {}

    static final String FORMAT = "pixel-studios-project";
    static final List<String> TOP = List.of("format", "version", "exported", "project", "images", "videos");

    /** POST /projects/import: the check (or the import) of one document; null for any other request. */
    public static Resp route(Req q) {
        if (!q.is("POST", "projects", "import")) return null;
        Map<String, Object> body = q.body();
        Object doc = body.get("doc");
        if (doc instanceof String str) {
            if (str.length() > Import.MAX_CHARS * 4) return Resp.err(400, "That's too long to be a project (over 8 MB).");
            try { doc = Json.parse(str); } catch (RuntimeException e) { return Resp.err(400, "That isn't JSON: " + e.getMessage()); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return Resp.err(400, "doc must be a JSON object: a project (see the format: /project-format.json)");
        try { return new Run(U.map(dm), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply"))).go(); }
        catch (IOException e) { return Resp.err(500, "The project couldn't be made: " + e.getMessage()); }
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

        Resp go() throws IOException {
            Resp wrong = checkHeader();
            if (wrong != null) return wrong;
            Map<String, Object> pin = doc.get("project") instanceof Map<?, ?> m ? U.map(m) : null;
            if (pin == null) return Resp.err(400, "A project needs its settings in \"project\": {name, site, …} (see the format: /project-format.json).");
            instructions.clear();
            Map<String, Object> pb = ProjectImportSettings.projectBody(this, pin);
            if (pb == null) return Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues, "blocked", "The project needs a name and a site."));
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
            if (!apply) { summary.put("scenes", scenes); return Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues)); }
            return make(pb, images, vdocs);
        }

        /** The document's format (a video's is refused: a 400) and its parts that aren't a project's: notes. */
        Resp checkHeader() {
            if (doc.containsKey("format") && !FORMAT.equals(doc.get("format"))) {
                if ("pixel-studios-video".equals(doc.get("format"))) return Resp.err(400, "That's one video, not a project: import it in a video's editor (⤓ Import), or put it in a project's videos list.");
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
        Resp make(Map<String, Object> pb, List<Map<String, Object>> images, List<Map<String, Object>> vdocs) throws IOException {
            Resp made = Internal.call("POST", new LinkedHashMap<>(pb), "projects");
            if (made == null || made.status() != 200) return made == null ? Resp.err(500, "The project couldn't be made.") : made;
            String pid = U.str(U.map(made.body()), "id");
            makeStyles(pid);
            makeInstructions(pid);
            makeImages(pid, images);
            List<Object> rids = makeVideos(pid, vdocs);
            summary.put("video_ids", rids);
            Map<String, Object> project = Store.PROJECTS.get(pid);
            return Resp.ok(U.obj("ok", true, "applied", true, "summary", summary, "issues", issues, "project", project == null ? U.obj("id", pid) : project));
        }

        /** Its creation style: new styles made first (as your cards), then the picks. */
        void makeStyles(String pid) throws IOException {
            if (stylePicks.isEmpty()) return;
            Map<String, Object> picks = new LinkedHashMap<>();
            for (var e : stylePicks.entrySet()) {
                String sid = e.getValue() instanceof String x ? x : null;
                if (sid == null) {
                    Map<String, Object> body = new LinkedHashMap<>(U.map(e.getValue())); body.put("header", e.getKey()); body.put("by", "import");
                    Resp sr = Internal.call("POST", body, "styles");
                    if (sr != null && sr.status() == 200) sid = U.str(U.map(sr.body()), "id");
                    else failed("styles." + e.getKey(), "style under “" + e.getKey() + "”", sr);   // (2026-12-02 #20c)
                }
                if (sid != null) picks.put(e.getKey(), sid);
            }
            if (!picks.isEmpty()) Internal.call("POST", U.obj("id", pid, "styles", picks), "projects");
        }

        /** Its own user instructions, as cards of this project. */
        void makeInstructions(String pid) throws IOException {
            for (Map<String, Object> ins : instructions) {
                Map<String, Object> body = new LinkedHashMap<>(ins); body.put("project", pid); body.put("by", "import");
                Resp ir = Internal.call("POST", body, "instructions");
                if (ir == null || ir.status() != 200) failed("instructions", "instruction “" + U.str(ins, "title") + "”", ir);   // (2026-12-02 #20c)
            }
        }

        /** Its common images, each with its picture. */
        void makeImages(String pid, List<Map<String, Object>> images) throws IOException {
            for (Map<String, Object> im : images) {
                Resp r = Internal.call("POST", im.get("gen") == null ? U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"))
                        : U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"), "gen", im.get("gen")), "projects", pid, "images");
                if (r == null || r.status() != 200) { failed("images", "common picture “" + U.str(im, "name") + "”", r); continue; }   // (2026-12-02 #20c)
                if (im.get("picture") != null) {
                    Resp pr = Internal.call("POST", im.get("variant") == null ? U.obj("from_image", im.get("picture")) : U.obj("from_image", im.get("picture"), "variant", im.get("variant")), "projects", pid, "images", U.str(U.map(r.body()), "id"), "image");
                    if (pr == null || pr.status() != 200) failed("images", "the picture of “" + U.str(im, "name") + "”", pr);
                }
            }
        }

        /** Something the import couldn't save, kept as an issue (as a video that couldn't be made is). */
        void failed(String where, String what, Resp r) {
            note(where + ".apply", what, "Couldn't be saved: " + (r == null ? "no answer" : U.map(r.body()).get("error")));
        }

        /** Each video made in the project, then filled by an import of its document; their ids. What couldn't be
         *  saved is kept as an issue. */
        List<Object> makeVideos(String pid, List<Map<String, Object>> vdocs) throws IOException {
            List<Object> rids = new ArrayList<>();
            for (int k = 0; k < vdocs.size(); k++) {
                Map<String, Object> vd = vdocs.get(k);
                int i = k < videoAt.size() ? videoAt.get(k) : k;   // its place in the document, as the check named it
                String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= ProjectValidator.MAX_TITLE ? U.str(vd, "title").strip() : "Video " + (i + 1);
                String stage = "script".equals(vd.get("stage")) ? "script" : "making";
                Resp nr = Internal.call("POST", U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), "reels");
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
    }
}
