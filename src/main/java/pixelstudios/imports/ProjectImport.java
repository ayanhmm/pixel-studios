package pixelstudios.imports;

import pixelstudios.videos.validation.VideoTextValidator;
import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Internal;
import pixelstudios.http.Response;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Story;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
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

    public static final String FORMAT = "pixel-studios-project";
    static final List<String> TOP = List.of("format", "version", "exported", "project", "images", "videos");

    /** One check (and, with apply, one import) of a project document. {@link #go()}: the header, the project's
     *  settings ({@link #projectBody}), its common images, its videos (each checked by an {@link Import.Run} against
     *  the project-to-be), then (importing) {@link #make}. */
    public static final class Run extends ImportIssues {
        final Map<String, Object> doc;
        final boolean apply;
        final Map<String, Object> summary = new LinkedHashMap<>();
        /** The project's own user instructions from the document, made as its cards once it exists. */
        final List<Map<String, Object>> instructions = new ArrayList<>();
        /** Its creation style: header → a style's id, or {title, text} for a style to make first (2026-11-30). */
        final Map<String, Object> stylePicks = new LinkedHashMap<>();
        /** (code review 2026-12-08 #48) each kept video's place in the document's list (a left-out entry shifts nothing). */
        final List<Integer> videoAt = new ArrayList<>();

        public Run(Map<String, Object> doc, Map<String, Object> choices, boolean apply) { super(choices); this.doc = doc; this.apply = apply; }

        public Response go() throws IOException {
            Response wrong = checkHeader();
            if (wrong != null) return wrong;
            Map<String, Object> pin = doc.get(Keys.PROJECT) instanceof Map<?, ?> m ? Util.map(m) : null;
            if (pin == null) return Response.err(400, "A project needs its settings in \"project\": {name, site, …} (see the format: /project-format.json).");
            instructions.clear();
            Map<String, Object> pb = ProjectImportSettings.projectBody(this, pin);
            if (pb == null) return Response.ok(Util.obj(Keys.OK, true, ImportKeys.APPLIED, false, Keys.SUMMARY, summary, Keys.ISSUES, issues, Keys.BLOCKED, "The project needs a name and a site."));
            Map<String, Object> standIn = new LinkedHashMap<>(pb);   // the project-to-be its videos are checked against
            standIn.put(Keys.IMAGES, new ArrayList<Object>());
            List<Map<String, Object>> images = commonImages(standIn);
            summary.put(Keys.PROJECT, Util.str(pb, Keys.NAME));
            summary.put(ImportKeys.IMAGES_ADDED, (long) images.size());
            summary.put(Keys.INSTRUCTIONS, (long) instructions.size());
            summary.put(Keys.STYLES, (long) stylePicks.size());
            List<Map<String, Object>> vdocs = new ArrayList<>();
            long scenes = checkVideos(standIn, vdocs);
            summary.put(Keys.VIDEOS, (long) vdocs.size());
            if (!apply) { summary.put(Keys.SCENES, scenes); return Response.ok(Util.obj(Keys.OK, true, ImportKeys.APPLIED, false, Keys.SUMMARY, summary, Keys.ISSUES, issues)); }
            return make(pb, images, vdocs);
        }

        /** The document's format (a video's is refused: a 400) and its parts that aren't a project's: notes. */
        Response checkHeader() {
            if (doc.containsKey(Keys.FORMAT) && !FORMAT.equals(doc.get(Keys.FORMAT))) {
                if ("pixel-studios-video".equals(doc.get(Keys.FORMAT))) return Response.err(400, "That's one video, not a project: import it in a video's editor (⤓ Import), or put it in a project's videos list.");
                note("format", "format", "It says it's “" + doc.get(Keys.FORMAT) + "”, not a Pixel Studios project (" + FORMAT + "): it's read as one anyway.");
            }
            for (String k : doc.keySet()) if (!TOP.contains(k)) note("unknown:" + k, k, "Not a part of a project (project, images, videos), so it's left out.");
            return null;
        }

        /** Its common images, checked the way a video's are (in a stand-in video that's never kept): {name, kind,
         *  notes, picture (library id or null), gen?} each, also added to the stand-in project. */
        List<Map<String, Object>> commonImages(Map<String, Object> standIn) {
            List<Map<String, Object>> images = new ArrayList<>();
            if (doc.get(Keys.IMAGES) != null && !(doc.get(Keys.IMAGES) instanceof List)) { note("images", "images", "images must be a list of {name, kind, notes, picture}: left out."); return images; }
            Map<String, Object> stub = Util.obj(Keys.ID, "new-video", Keys.TITLE, "", Keys.CLIPS, new ArrayList<Object>(), Keys.IMAGES, new ArrayList<Object>(), Keys.PROJECT, "");
            ImportRun.Run r = new ImportRun.Run(stub, Util.obj(Keys.IMAGES, doc.get(Keys.IMAGES)), choices, false, "update", false);
            r.project = new LinkedHashMap<>();
            r.prefix = "project.";
            r.wherePrefix = "project → ";
            int i = 0;
            for (Object o : Util.list(doc.get(Keys.IMAGES))) {
                String where = "images[" + i + "]";
                i++;
                if (images.size() >= Story.MAX) {   // (code review 2026-12-02 #20c) the check says so, as the import does
                    note(where, "images", "A project has at most " + Story.MAX + " common pictures: the ones after the " + Story.MAX + "th are left out.");
                    break;
                }
                Map<String, Object> card = commonImage(r, o, where);
                if (card == null) continue;
                images.add(card);
                Util.list(standIn.get(Keys.IMAGES)).add(Util.obj(Keys.ID, "new:" + Util.str(card, Keys.NAME), Keys.NAME, card.get(Keys.NAME), Keys.KIND, card.get(Keys.KIND), Keys.LIBRARY, card.get(Keys.PICTURE) == null ? "" : card.get(Keys.PICTURE)));
            }
            issues.addAll(r.issues);
            return images;
        }

        /** One common image, or null when it's left out (no name, or its picture's issue says leave it out). */
        Map<String, Object> commonImage(ImportRun.Run r, Object o, String where) {
            Map<String, Object> x = o instanceof String str ? Util.obj(Keys.NAME, str) : o instanceof Map<?, ?> mm ? Util.map(mm) : null;
            if (x == null || Util.str(x, Keys.NAME).isBlank()) { note("project." + where, "project → " + where, "An image needs a name: left out."); return null; }
            String name = Util.str(x, Keys.NAME).strip();
            if (name.length() > 60) name = Util.head(name, 60);
            String kind = Story.KINDS.contains(Util.str(x, Keys.KIND)) ? Util.str(x, Keys.KIND) : "character";
            if (Util.truthy(x, Keys.KIND) && !Story.KINDS.contains(Util.str(x, Keys.KIND))) { note("project." + where + ".kind", "project → " + name, "Its kind isn't character, place or thing: it's a thing."); kind = "thing"; }
            String notes = Util.str(x, Keys.NOTES);
            if (notes.length() > 1000) notes = Util.head(notes, 1000);
            String pic = Util.truthy(x, Keys.PICTURE) ? ImportFileSteps.picture(r, String.valueOf(x.get(Keys.PICTURE)), where + ".picture", name) : null;
            if ("skip-item".equals(pic)) return null;
            Map<String, Object> card = Util.obj(Keys.NAME, name, Keys.KIND, kind, Keys.NOTES, notes, Keys.PICTURE, pic == null || pic.equals("none") ? null : pic);
            String var = pic == null || pic.equals("none") ? "" : ImportPictureSteps.cardVariant(r, x, where, name, pic);   // (2026-12-03) the card's own variant, by name
            if (!var.isEmpty()) card.put(Keys.VARIANT, var);
            if (x.get(Keys.GEN) != null) {   // got from a prompt at Compile (Generate), as on a video's cards
                String bad = Generate.specError(x.get(Keys.GEN), "image", kind);
                if (bad != null) note("project." + where + ".gen", "project → " + name, bad + ": kept without it."); else card.put(Keys.GEN, x.get(Keys.GEN));
            }
            return card;
        }

        /** Its videos (at most 200), each a video document; while checking, each is checked against the project-to-be.
         *  The documents go into vdocs; the number of scenes they'd add. */
        long checkVideos(Map<String, Object> standIn, List<Map<String, Object>> vdocs) {
            List<Object> videos = doc.get(Keys.VIDEOS) instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
            if (doc.get(Keys.VIDEOS) != null && !(doc.get(Keys.VIDEOS) instanceof List)) note("videos", "videos", "videos must be a list of videos (each in the video format): left out.");
            if (videos.size() > 200) { note("videos.max", "videos", "At most 200 videos at once: the ones after the 200th are left out."); videos = videos.subList(0, 200); }
            long scenes = 0;
            for (int i = 0; i < videos.size(); i++) {
                if (!(videos.get(i) instanceof Map<?, ?> vm)) { note("videos[" + i + "]", "video " + (i + 1), "A video must be an object (the video format): left out."); continue; }
                Map<String, Object> vd = Util.map(vm);
                vdocs.add(vd);
                videoAt.add(i);
                if (apply) continue;
                Map<String, Object> vstub = Util.obj(Keys.ID, "new-video-" + i, Keys.TITLE, "", Keys.CLIPS, new ArrayList<Object>(), Keys.IMAGES, new ArrayList<Object>(), Keys.PROJECT, "");
                ImportRun.Run vr = new ImportRun.Run(vstub, vd, choices, false, "append", false);
                vr.project = standIn;
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + (Util.truthy(vd, Keys.TITLE) ? " (" + Util.str(vd, Keys.TITLE) + ")" : "") + " → ";
                vr.go();
                issues.addAll(vr.issues);
                scenes += (long) Util.num(vr.summary, ImportKeys.SCENES_NEW);
            }
            return scenes;
        }

        // ---- make it

        /** The project made through New project, then its styles, instructions, images and videos; the answer. */
        Response make(Map<String, Object> pb, List<Map<String, Object>> images, List<Map<String, Object>> vdocs) throws IOException {
            Response made = Internal.call("POST", new LinkedHashMap<>(pb), "projects");
            if (made == null || made.status() != 200) return made == null ? Response.err(500, "The project couldn't be made.") : made;
            String pid = Util.str(Util.map(made.body()), Keys.ID);
            makeStyles(pid);
            makeInstructions(pid);
            makeImages(pid, images);
            List<Object> rids = makeVideos(pid, vdocs);
            summary.put(ImportKeys.VIDEO_IDS, rids);
            Map<String, Object> project = Store.PROJECTS.get(pid);
            return Response.ok(Util.obj(Keys.OK, true, ImportKeys.APPLIED, true, Keys.SUMMARY, summary, Keys.ISSUES, issues, Keys.PROJECT, project == null ? Util.obj(Keys.ID, pid) : project));
        }

        /** Its creation style: new styles made first (as your cards), then the picks. */
        void makeStyles(String pid) throws IOException {
            if (stylePicks.isEmpty()) return;
            Map<String, Object> picks = new LinkedHashMap<>();
            for (var e : stylePicks.entrySet()) {
                String sid = e.getValue() instanceof String x ? x : null;
                if (sid == null) {
                    Map<String, Object> body = new LinkedHashMap<>(Util.map(e.getValue())); body.put(Keys.HEADER, e.getKey()); body.put(Keys.BY, "import");
                    Response sr = Internal.call("POST", body, "styles");
                    if (sr != null && sr.status() == 200) sid = Util.str(Util.map(sr.body()), Keys.ID);
                    else failed("styles." + e.getKey(), "style under “" + e.getKey() + "”", sr);   // (2026-12-02 #20c)
                }
                if (sid != null) picks.put(e.getKey(), sid);
            }
            if (!picks.isEmpty()) Internal.call("POST", Util.obj(Keys.ID, pid, Keys.STYLES, picks), "projects");
        }

        /** Its own user instructions, as cards of this project. */
        void makeInstructions(String pid) throws IOException {
            for (Map<String, Object> ins : instructions) {
                Map<String, Object> body = new LinkedHashMap<>(ins); body.put(Keys.PROJECT, pid); body.put(Keys.BY, "import");
                Response ir = Internal.call("POST", body, "instructions");
                if (ir == null || ir.status() != 200) failed("instructions", "instruction “" + Util.str(ins, Keys.TITLE) + "”", ir);   // (2026-12-02 #20c)
            }
        }

        /** Its common images, each with its picture. */
        void makeImages(String pid, List<Map<String, Object>> images) throws IOException {
            for (Map<String, Object> im : images) {
                Response r = Internal.call("POST", im.get(Keys.GEN) == null ? Util.obj(Keys.KIND, im.get(Keys.KIND), Keys.NAME, im.get(Keys.NAME), Keys.NOTES, im.get(Keys.NOTES))
                        : Util.obj(Keys.KIND, im.get(Keys.KIND), Keys.NAME, im.get(Keys.NAME), Keys.NOTES, im.get(Keys.NOTES), Keys.GEN, im.get(Keys.GEN)), "projects", pid, "images");
                if (r == null || r.status() != 200) { failed("images", "common picture “" + Util.str(im, Keys.NAME) + "”", r); continue; }   // (2026-12-02 #20c)
                if (im.get(Keys.PICTURE) != null) {
                    Response pr = Internal.call("POST", im.get(Keys.VARIANT) == null ? Util.obj(Keys.FROM_IMAGE, im.get(Keys.PICTURE)) : Util.obj(Keys.FROM_IMAGE, im.get(Keys.PICTURE), Keys.VARIANT, im.get(Keys.VARIANT)), "projects", pid, "images", Util.str(Util.map(r.body()), Keys.ID), "image");
                    if (pr == null || pr.status() != 200) failed("images", "the picture of “" + Util.str(im, Keys.NAME) + "”", pr);
                }
            }
        }

        /** Something the import couldn't save, kept as an issue (as a video that couldn't be made is). */
        void failed(String where, String what, Response r) {
            note(where + ".apply", what, "Couldn't be saved: " + (r == null ? "no answer" : Util.map(r.body()).get(Keys.ERROR)));
        }

        /** Each video made in the project, then filled by an import of its document; their ids. What couldn't be
         *  saved is kept as an issue. */
        List<Object> makeVideos(String pid, List<Map<String, Object>> vdocs) throws IOException {
            List<Object> rids = new ArrayList<>();
            for (int k = 0; k < vdocs.size(); k++) {
                Map<String, Object> vd = vdocs.get(k);
                int i = k < videoAt.size() ? videoAt.get(k) : k;   // its place in the document, as the check named it
                String title = Util.truthy(vd, Keys.TITLE) && Util.str(vd, Keys.TITLE).length() <= VideoTextValidator.MAX_TITLE ? Util.str(vd, Keys.TITLE).strip() : "Video " + (i + 1);
                String stage = "script".equals(vd.get(Keys.STAGE)) ? "script" : "making";
                Response nr = Internal.call("POST", Util.obj(Keys.PROJECT_ID, pid, Keys.TITLE, title, Keys.STAGE, stage, Keys.PROMPTS, new ArrayList<Object>()), "reels");
                if (nr == null || nr.status() != 200) { note("videos[" + i + "].apply", "video " + (i + 1), "Couldn't be made: " + (nr == null ? "no answer" : Util.map(nr.body()).get(Keys.ERROR))); continue; }
                String rid = Util.str(Util.map(nr.body()), Keys.ID);
                rids.add(rid);
                Map<String, Object> reel = Store.REELS.get(rid);
                ImportRun.Run vr = new ImportRun.Run(reel, vd, choices, true, "append", false);
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + " → ";
                vr.go();
                for (Object o : vr.issues) if (Util.str(Util.map(o), Keys.ID).contains("apply:")) issues.add(o);
            }
            return rids;
        }
    }
}
