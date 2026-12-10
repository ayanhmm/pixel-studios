package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** One import: its state and its steps. */
final class ImportRun {
    // ------------------------------------------------------------ import


    /** One check (and, with apply, one import) of a document. {@link #go()} runs the steps in order: the document's
     *  header, the names it may use, the video's own settings ({@link #video()}), its images ({@link #images()}) and
     *  its scenes ({@link #scenes()}, each scene's fields checked by {@link #sceneBody}). */
    static final class Run extends ImportIssues {
        final Map<String, Object> reel, doc;
        final boolean apply;
        boolean removeExtra;   // (2026-12-02) off when the file's scene list was cut short
        final String mode, rid;
        final Map<String, Object> summary = new LinkedHashMap<>();
        /** The video's and project's images by name (lower case) → item id ("new:<name>" for one added by this import while checking). */
        final Map<String, String> itemIds = new LinkedHashMap<>();
        /** Catalog images used by scenes that need adding to the video's images: library id → kind. */
        final Map<String, String> toLink = new LinkedHashMap<>();
        final Set<String> linked = new HashSet<>();
        final Set<String> videoCardNames = new HashSet<>();   // (2026-12-02) names of this file's video cards so far
        /** (2026-12-01) a scene only uses the video's or its project's own: Catalog videos and ready background elements
         *  the owner chose to add to the video (Components → Videos, → Elements) before its scenes use them. */
        final Set<String> vidsToAdd = new LinkedHashSet<>(), vidsAdded = new HashSet<>();
        final List<Map<String, Object>> elsToAdd = new ArrayList<>(), elsAdded = new ArrayList<>();
        /** An id the document gives one of its cards (lower case) → that card's name (lower case). */
        final Map<String, String> docIds = new LinkedHashMap<>();
        /** While checking: the picture each image this document adds or changes will have (its card id, or "new:" + its
         *  name → a library id), so the overlap check measures what the import will make (2026-12-01). */
        final Map<String, String> newPics = new LinkedHashMap<>();
        /** The video's and project's video cards by name (lower case) → card id ("new:<name>" for one this import adds, while checking). */
        final Map<String, String> videoCards = new LinkedHashMap<>();

        /** Its project (a stand-in while a new project's import is checked). */
        Map<String, Object> project;
        /** The video as its scenes will find it (code review 2026-12-08 #24): while checking, a copy with the file's own
         *  video settings (template, elements, video cards…) put on, as the import puts them on before the scenes; when
         *  importing, the video itself (they're on it by then). */
        Map<String, Object> view;

        Run(Map<String, Object> reel, Map<String, Object> doc, Map<String, Object> choices, boolean apply, String mode, boolean removeExtra) {
            super(choices);
            this.reel = reel; this.doc = doc; this.apply = apply; this.mode = mode; this.removeExtra = removeExtra; this.view = reel;
            this.rid = U.str(reel, "id");
            Map<String, Object> pr = Store.PROJECTS.get(U.str(reel, "project"));
            this.project = pr == null ? new LinkedHashMap<>() : pr;
        }

        void readVideoCards() {
            for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
                if (o != null) for (Map<String, Object> c : Cards.videos(o)) videoCards.putIfAbsent(U.str(c, "name").toLowerCase(Locale.ROOT), U.str(c, "id"));
            if (!apply) for (Object o : U.list(doc.get("videos"))) if (o instanceof Map<?, ?> m && U.truthy(U.map(m), "name"))
                videoCards.putIfAbsent(U.str(U.map(m), "name").strip().toLowerCase(Locale.ROOT), "new:" + U.str(U.map(m), "name").strip());
        }

        /** A video card (the video's or its project's) by id, name, or the id the document gave it; null when none. */
        String videoCardId(String ref) {
            String r = ref.strip(), low = r.toLowerCase(Locale.ROOT);
            if (Cards.videoCard(view, project, r) != null) return r;
            String id = videoCards.get(low);
            if (id == null && docIds.containsKey(low)) id = videoCards.get(docIds.get(low));
            return id;
        }

        /** One of the video's images, else one of its project's, by id. */
        Map<String, Object> item(String id) {
            for (Map<String, Object> x : U.maps(reel.get("images"))) if (U.str(x, "id").equals(id)) return x;
            for (Map<String, Object> x : U.maps(project.get("images"))) if (U.str(x, "id").equals(id)) return x;
            return null;
        }

        /** A change, made through the studio's own route (so it's checked and saved as the editor's is); a failure is
         *  an "apply:" note. The answer, or null. */
        Api.Resp call(String method, Map<String, Object> body, String... parts) {
            try {
                Api.Resp r = ApiState.call(method, body == null ? new LinkedHashMap<>() : body, parts);
                if (r == null || r.status() != 200) note("apply:" + String.join("/", parts) + ":" + issues.size(), String.join(" / ", parts),
                        "Couldn't be saved: " + (r == null ? "no answer" : String.valueOf(r.body() instanceof Map<?, ?> m ? m.get("error") : r.body())));
                return r;
            } catch (IOException | RuntimeException e) {
                note("apply:" + String.join("/", parts) + ":" + issues.size(), String.join(" / ", parts), "Couldn't be saved: " + e.getMessage());
                return null;
            }
        }
        static Map<String, Object> answer(Api.Resp r) {
            return r == null || r.status() != 200 || !(r.body() instanceof Map<?, ?> m) ? null : U.map(m);
        }

        void go() {
            checkHeader();
            readNames();
            readVideoCards();
            ImportVideoSteps.video(this);
            readVideoCards();
            ImportPictureSteps.images(this);
            List<String> before = U.maps(Store.REELS.getOrDefault(rid, reel).get("clips")).stream().map(x -> U.str(x, "id")).toList();
            ImportSceneSteps.scenes(this);
            addOnFields(before);
        }

        /** (2026-12-09) The add-ons' own fields of the video (the cover maker's cover), last: they may name its pictures and
         *  scenes, which exist only now. A scene number is the document's scene (the ones this import added, else the
         *  video's in order). */
        void addOnFields(List<String> before) {
            Map<String, Object> now = Store.REELS.getOrDefault(rid, reel);
            List<String> all = U.maps(now.get("clips")).stream().map(x -> U.str(x, "id")).toList(), added = all.stream().filter(x -> !before.contains(x)).toList();
            int docScenes = doc.get("scenes") instanceof List<?> l ? l.size() : 0;
            List<String> sceneIds = !apply ? java.util.Collections.nCopies(Math.max(docScenes, all.size()), "pending") : !added.isEmpty() && added.size() == docScenes ? added : all;
            for (String f : AddOns.videoFields()) {
                if (!doc.containsKey(f)) continue;
                List<String> problems = new ArrayList<>();
                Object v = doc.get(f) == null ? null : AddOns.videoFieldIn(f, doc.get(f), now, sceneIds, !apply, problems);
                for (int k = 0; k < problems.size(); k++) note(f + (k == 0 ? "" : "." + k), f, problems.get(k) + ".");
                if (doc.get(f) != null && v == null) continue;
                if (summary.get("settings") instanceof List<?> ch) { List<Object> l2 = new ArrayList<>(ch); l2.add(f); summary.put("settings", l2); }
                if (apply) call("POST", U.obj(f, v), "reels", rid);
            }
        }

        /** The document's format and version, and its parts that aren't a video's: notes. */
        void checkHeader() {
            if (doc.containsKey("format") && !Import.FORMAT.equals(doc.get("format")))
                note("format", "format", "It says it's “" + doc.get("format") + "”, not a Pixel Studios video (" + Import.FORMAT + "): it's read as one anyway.");
            if (doc.get("version") instanceof Number n && n.intValue() > Import.VERSION)
                note("version", "version", "It was written for a newer version of the format (" + n + "): parts this studio doesn't know are left out.");
            for (String k : doc.keySet()) if (!Import.TOP.contains(k) && !Import.SETUP.contains(k) && !k.equals("project") && !k.equals("stage") && !AddOns.videoFields().contains(k))
                note("unknown:" + k, k, "Not a part of a video, so it's left out (the format lists what a video has).");
        }

        /** The names scenes may use: the video's and project's images (and the pictures they already have), and the ids
         *  the document gives its cards. */
        void readNames() {
            for (Map<String, Object> x : U.maps(reel.get("images"))) itemIds.putIfAbsent(U.str(x, "name").toLowerCase(Locale.ROOT), U.str(x, "id"));
            for (Map<String, Object> x : U.maps(project.get("images"))) itemIds.putIfAbsent(U.str(x, "name").toLowerCase(Locale.ROOT), U.str(x, "id"));
            for (Map<String, Object> x : U.maps(reel.get("images"))) if (U.truthy(x, "library")) linked.add(U.str(x, "library"));
            for (Map<String, Object> x : U.maps(project.get("images"))) if (U.truthy(x, "library")) linked.add(U.str(x, "library"));
            for (Object o : U.list(doc.get("images"))) if (o instanceof Map<?, ?> m && U.truthy(U.map(m), "id") && U.truthy(U.map(m), "name"))
                docIds.put(U.str(U.map(m), "id").strip().toLowerCase(Locale.ROOT), U.str(U.map(m), "name").strip().toLowerCase(Locale.ROOT));
            for (Object o : U.list(doc.get("videos"))) if (o instanceof Map<?, ?> m && U.truthy(U.map(m), "id") && U.truthy(U.map(m), "name"))
                docIds.put(U.str(U.map(m), "id").strip().toLowerCase(Locale.ROOT), U.str(U.map(m), "name").strip().toLowerCase(Locale.ROOT));
        }
        /** The document's voices as they'll be kept, each with its id (given once, so its scenes' voice_pick can name it). */
        List<Object> docVoicesKept;
        static boolean sameEl(List<Map<String, Object>> list, Map<String, Object> e) {
            for (Map<String, Object> x : list) if (U.str(x, "element").equals(U.str(e, "element")) && U.str(x, "image").equals(U.str(e, "image"))) return true;
            return false;
        }
    }
}
