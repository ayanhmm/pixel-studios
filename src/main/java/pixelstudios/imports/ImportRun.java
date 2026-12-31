package pixelstudios.imports;

import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.http.Internal;
import pixelstudios.http.Response;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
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
public final class ImportRun {
    // ------------------------------------------------------------ import


    /** One check (and, with apply, one import) of a document. {@link #go()} runs the steps in order: the document's
     *  header, the names it may use, the video's own settings ({@link #video()}), its images ({@link #images()}) and
     *  its scenes ({@link #scenes()}, each scene's fields checked by {@link #sceneBody}). */
    public static final class Run extends ImportIssues {
        final Map<String, Object> reel, doc;
        public final boolean apply;
        boolean removeExtra;   // (2026-12-02) off when the file's scene list was cut short
        final String mode, rid;
        public final Map<String, Object> summary = new LinkedHashMap<>();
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

        public Run(Map<String, Object> reel, Map<String, Object> doc, Map<String, Object> choices, boolean apply, String mode, boolean removeExtra) {
            super(choices);
            this.reel = reel; this.doc = doc; this.apply = apply; this.mode = mode; this.removeExtra = removeExtra; this.view = reel;
            this.rid = Util.str(reel, Keys.ID);
            Map<String, Object> pr = Store.PROJECTS.get(Util.str(reel, Keys.PROJECT));
            this.project = pr == null ? new LinkedHashMap<>() : pr;
        }

        void readVideoCards() {
            for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
                if (o != null) for (Map<String, Object> c : Cards.videos(o)) videoCards.putIfAbsent(Util.str(c, Keys.NAME).toLowerCase(Locale.ROOT), Util.str(c, Keys.ID));
            if (!apply) for (Object o : Util.list(doc.get(Keys.VIDEOS))) if (o instanceof Map<?, ?> m && Util.truthy(Util.map(m), Keys.NAME))
                videoCards.putIfAbsent(Util.str(Util.map(m), Keys.NAME).strip().toLowerCase(Locale.ROOT), "new:" + Util.str(Util.map(m), Keys.NAME).strip());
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
            for (Map<String, Object> x : Util.maps(reel.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(id)) return x;
            for (Map<String, Object> x : Util.maps(project.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(id)) return x;
            return null;
        }

        /** A change, made through the studio's own route (so it's checked and saved as the editor's is); a failure is
         *  an "apply:" note. The answer, or null. */
        Response call(String method, Map<String, Object> body, String... parts) {
            try {
                Response r = Internal.call(method, body == null ? new LinkedHashMap<>() : body, parts);
                if (r == null || r.status() != 200) note("apply:" + String.join("/", parts) + ":" + issues.size(), String.join(" / ", parts),
                        "Couldn't be saved: " + (r == null ? "no answer" : String.valueOf(r.body() instanceof Map<?, ?> m ? m.get(Keys.ERROR) : r.body())));
                return r;
            } catch (IOException | RuntimeException e) {
                note("apply:" + String.join("/", parts) + ":" + issues.size(), String.join(" / ", parts), "Couldn't be saved: " + e.getMessage());
                return null;
            }
        }
        static Map<String, Object> answer(Response r) {
            return r == null || r.status() != 200 || !(r.body() instanceof Map<?, ?> m) ? null : Util.map(m);
        }

        public void go() {
            checkHeader();
            readNames();
            readVideoCards();
            ImportVideoSteps.video(this);
            readVideoCards();
            ImportPictureSteps.images(this);
            List<String> before = Util.maps(Store.REELS.getOrDefault(rid, reel).get(Keys.CLIPS)).stream().map(x -> Util.str(x, Keys.ID)).toList();
            ImportSceneSteps.scenes(this);
            if (apply && doc.get(Keys.SCRIPT) instanceof String s && s.length() <= pixelstudios.videos.validation.VideoTextValidator.MAX_SCRIPT) call("POST", Util.obj(Keys.SCRIPT, s, "scenes_win", !Util.list(doc.get(Keys.SCENES)).isEmpty()), "reels", rid);   // (2026-12-27) the document's own script, not one that followed the scenes as they came in
            addOnFields(before);
        }

        /** (2026-12-09) The add-ons' own fields of the video (the cover maker's cover), last: they may name its pictures and
         *  scenes, which exist only now. A scene number is the document's scene (the ones this import added, else the
         *  video's in order). */
        void addOnFields(List<String> before) {
            Map<String, Object> now = Store.REELS.getOrDefault(rid, reel);
            List<String> all = Util.maps(now.get(Keys.CLIPS)).stream().map(x -> Util.str(x, Keys.ID)).toList(), added = all.stream().filter(x -> !before.contains(x)).toList();
            int docScenes = doc.get(Keys.SCENES) instanceof List<?> l ? l.size() : 0;
            List<String> sceneIds = !apply ? java.util.Collections.nCopies(Math.max(docScenes, all.size()), "pending") : !added.isEmpty() && added.size() == docScenes ? added : all;
            for (String f : AddOnData.videoFields()) {
                if (!doc.containsKey(f)) continue;
                List<String> problems = new ArrayList<>();
                Object v = doc.get(f) == null ? null : AddOnData.videoFieldIn(f, doc.get(f), now, sceneIds, !apply, problems);
                for (int k = 0; k < problems.size(); k++) note(f + (k == 0 ? "" : "." + k), f, problems.get(k) + ".");
                if (doc.get(f) != null && v == null) continue;
                if (summary.get(Keys.SETTINGS) instanceof List<?> ch) { List<Object> l2 = new ArrayList<>(ch); l2.add(f); summary.put(Keys.SETTINGS, l2); }
                if (apply) call("POST", Util.obj(f, v), "reels", rid);
            }
        }

        /** The document's format and version, and its parts that aren't a video's: notes. */
        void checkHeader() {
            if (doc.containsKey(Keys.FORMAT) && !Import.FORMAT.equals(doc.get(Keys.FORMAT)))
                note("format", "format", "It says it's “" + doc.get(Keys.FORMAT) + "”, not a Pixel Studios video (" + Import.FORMAT + "): it's read as one anyway.");
            if (doc.get(Keys.VERSION) instanceof Number n && n.intValue() > Import.VERSION)
                note("version", "version", "It was written for a newer version of the format (" + n + "): parts this studio doesn't know are left out.");
            for (String k : doc.keySet()) if (!Import.TOP.contains(k) && !Import.SETUP.contains(k) && !k.equals("project") && !k.equals("stage") && !AddOnData.videoFields().contains(k))
                note("unknown:" + k, k, "Not a part of a video, so it's left out (the format lists what a video has).");
        }

        /** The names scenes may use: the video's and project's images (and the pictures they already have), and the ids
         *  the document gives its cards. */
        void readNames() {
            for (Map<String, Object> x : Util.maps(reel.get(Keys.IMAGES))) itemIds.putIfAbsent(Util.str(x, Keys.NAME).toLowerCase(Locale.ROOT), Util.str(x, Keys.ID));
            for (Map<String, Object> x : Util.maps(project.get(Keys.IMAGES))) itemIds.putIfAbsent(Util.str(x, Keys.NAME).toLowerCase(Locale.ROOT), Util.str(x, Keys.ID));
            for (Map<String, Object> x : Util.maps(reel.get(Keys.IMAGES))) if (Util.truthy(x, Keys.LIBRARY)) linked.add(Util.str(x, Keys.LIBRARY));
            for (Map<String, Object> x : Util.maps(project.get(Keys.IMAGES))) if (Util.truthy(x, Keys.LIBRARY)) linked.add(Util.str(x, Keys.LIBRARY));
            for (Object o : Util.list(doc.get(Keys.IMAGES))) if (o instanceof Map<?, ?> m && Util.truthy(Util.map(m), Keys.ID) && Util.truthy(Util.map(m), Keys.NAME))
                docIds.put(Util.str(Util.map(m), Keys.ID).strip().toLowerCase(Locale.ROOT), Util.str(Util.map(m), Keys.NAME).strip().toLowerCase(Locale.ROOT));
            for (Object o : Util.list(doc.get(Keys.VIDEOS))) if (o instanceof Map<?, ?> m && Util.truthy(Util.map(m), Keys.ID) && Util.truthy(Util.map(m), Keys.NAME))
                docIds.put(Util.str(Util.map(m), Keys.ID).strip().toLowerCase(Locale.ROOT), Util.str(Util.map(m), Keys.NAME).strip().toLowerCase(Locale.ROOT));
        }
        /** The document's voices as they'll be kept, each with its id (given once, so its scenes' voice_pick can name it). */
        List<Object> docVoicesKept;
    }
}
