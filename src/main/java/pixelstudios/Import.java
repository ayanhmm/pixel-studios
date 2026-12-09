package pixelstudios;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A whole video as one JSON document (the video editor's ⤓ Import and ⤒ Export; the format is described, field by
 * field, in static/video-format.json): its title, script, setup, templates, background music and audio, captions,
 * crop and watermark, its images (characters, places and things) and every scene with all it has.
 *
 * <p>{@code GET /reels/<rid>/export} gives the document. {@code POST /reels/<rid>/import {doc, apply?, choices?, mode?,
 * remove_extra?}} checks it and, with {@code apply: true}, puts it into the video. Nothing in the document is trusted:
 * every part is checked with the same checks the editor uses, and what can't be used becomes an <b>issue</b> with a
 * default fix (leave it out, add an image without its picture, use the nearest name…) and other choices; the same
 * {@code choices: {issue id: choice}} on the apply call picks them. Names are matched to your images, audio, templates
 * and blocks (exactly, then ignoring case, then by the start of the name); an image a scene uses is added to the
 * video's images when it isn't one of the video's or project's yet, so the editor offers it.
 *
 * <p>Fields left out stay as they are; {@code null} clears one. {@code mode: "update"} (the default) puts each scene into
 * the scene with its {@code id}, else into the next scene in order, and adds the rest; {@code "append"} adds them all
 * after the video's scenes. {@code remove_extra: true} removes the video's scenes the document doesn't have (they go to
 * Recently deleted).
 */
final class Import {
    private Import() {}

    static final String FORMAT = "pixel-studios-video";
    static final int VERSION = 1, MAX_SCENES = 200, MAX_CHARS = 2_000_000;
    static final List<String> TOP = List.of("format", "version", "exported", "title", "script", "setup", "templates", "captions", "crop", "brand",
            "background_music", "audio", "images", "videos", "elements", "voices", "scenes");
    static final List<String> SETUP = new ArrayList<>(Scenes.VIDEO_KEYS);
    static { SETUP.add("sound"); }
    static final List<String> SCENE = new ArrayList<>(List.of("id", "name", "prompt", "description", "template", "overrides", "template_settings",
            "image_refs", "images", "bg", "edit", "crop", "brand", "voice_pick", "cast", "sfx", "elements", "voice_more"));
    static { SCENE.addAll(Scenes.SCENE_KEYS); }
    /** Other names a scene's fields may come under (an agent's script, the editor's words). */
    static final Map<String, String> SCENE_ALIASES = Map.of("visual", "prompt", "idea", "prompt", "note", "description", "in_scene", "image_refs",
            "pictures", "images", "story_refs", "image_refs");

    /** A video document as sent: the object (doc), or what's wrong with it (error). */
    private record Pasted(Map<String, Object> doc, Api.Resp error) {}

    /** body.doc, which is the document itself or its text as pasted. */
    private static Pasted pasted(Object doc) {
        if (doc instanceof String s) {   // the text as pasted
            if (s.length() > MAX_CHARS) return new Pasted(null, Api.Resp.err(400, "That's too long to be a video (over 2 MB)."));
            try { doc = Json.parse(s); } catch (RuntimeException e) { return new Pasted(null, Api.Resp.err(400, "That isn't JSON: " + e.getMessage())); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return new Pasted(null, Api.Resp.err(400, "doc must be a JSON object: a video (see the format: /video-format.json)"));
        return new Pasted(U.map(dm), null);
    }

    static Api.Resp route(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.equals(List.of("export")) && q.method().equals("GET")) return Api.Resp.ok(export(reel));
        if (!sub.equals(List.of("import")) || !q.method().equals("POST")) return null;
        Map<String, Object> body = q.body();
        Pasted pasted = pasted(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        String mode = U.truthy(body, "mode") ? U.str(body, "mode") : "update";
        if (!List.of("update", "append").contains(mode)) return Api.Resp.err(400, "mode must be update or append");
        Run run = new Run(reel, pasted.doc(), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply")), mode, Boolean.TRUE.equals(body.get("remove_extra")));
        run.go();
        Map<String, Object> out = U.obj("ok", true, "applied", run.apply, "summary", run.summary, "issues", run.issues);
        if (run.apply) out.put("reel", Model.reelOut(reel));
        return Api.Resp.ok(out);
    }

    // ------------------------------------------------------------ export

    static Map<String, Object> export(Map<String, Object> reel) {
        Map<String, Object> d = U.obj("format", FORMAT, "version", (long) VERSION, "exported", U.stamp(), "title", U.str(reel, "title"), "script", U.str(reel, "script"));
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : SETUP) if (reel.get(k) != null && !"".equals(reel.get(k)))
            setup.put(k, k.equals("template") ? tplName(U.str(reel, k)) : k.equals("sound") ? blockName(U.str(reel, k)) : reel.get(k));
        d.put("setup", setup);
        List<Object> tpls = new ArrayList<>();
        for (Object t : U.list(reel.get("templates"))) tpls.add(tplName(String.valueOf(t)));
        d.put("templates", tpls);
        List<Object> vids = new ArrayList<>();   // its Videos (Components → Videos), by name
        for (Map<String, Object> v : Cards.videos(reel)) {   // its video cards: name, notes and the Catalog video (by name)
            Map<String, Object> o = U.obj("name", U.str(v, "name"));
            if (U.truthy(v, "notes")) o.put("notes", U.str(v, "notes"));
            if (U.truthy(v, "video")) o.put("video", videoRef(U.str(v, "video")));
            if (v.get("gen") instanceof Map) o.put("gen", genOut(v.get("gen")));
            vids.add(o);
        }
        if (!vids.isEmpty()) d.put("videos", vids);
        if (!U.list(reel.get("elements")).isEmpty()) d.put("elements", elementsOut(reel.get("elements")));   // Components → Elements
        if (!U.list(reel.get("voices")).isEmpty()) d.put("voices", reel.get("voices"));   // (2026-12-02) Setup → Voice: its own voice cards, with their effects
        for (String k : List.of("captions", "crop", "brand")) if (reel.get(k) != null) d.put(k, reel.get(k));
        for (String f : AddOns.videoFields()) if (reel.get(f) != null) { Object o = AddOns.videoFieldOut(f, reel.get(f), reel); if (o != null) d.put(f, o); }   // (2026-12-09) an add-on's own field (the cover maker's cover)
        Map<String, Object> bg = U.map(reel.get("background_music"));
        if (!bg.isEmpty()) { Map<String, Object> b = new LinkedHashMap<>(bg); b.remove("id"); b.put("track", audioRef(U.str(bg, "id"))); d.put("background_music", b); }
        Map<String, Object> au = U.map(reel.get("audio"));
        if (!au.isEmpty()) {
            Map<String, Object> a = new LinkedHashMap<>(au);
            List<Object> ts = new ArrayList<>();
            for (Map<String, Object> t : U.maps(au.get("tracks"))) { Map<String, Object> x = new LinkedHashMap<>(t); x.remove("id"); x.put("track", audioRef(U.str(t, "id"))); ts.add(x); }
            a.put("tracks", ts);
            d.put("audio", a);
        }
        List<Object> imgs = new ArrayList<>();
        for (Map<String, Object> x : U.maps(reel.get("images"))) {
            Map<String, Object> o = U.obj("name", U.str(x, "name"), "kind", U.str(x, "kind"), "notes", U.str(x, "notes"));
            if (U.truthy(x, "library") && Store.IMAGES.containsKey(U.str(x, "library"))) {
                o.put("picture", imageRef(U.str(x, "library")));
                Map<String, Object> var = Variants.find(Store.IMAGES.get(U.str(x, "library")), U.str(x, "variant"));   // (2026-12-03) the card's own variant
                if (var != null) o.put("variant", U.str(var, "name"));
            }
            if (x.get("gen") instanceof Map) o.put("gen", genOut(x.get("gen")));
            imgs.add(o);
        }
        d.put("images", imgs);
        List<Object> scenes = new ArrayList<>();
        Map<String, Object> project = Model.project(reel);
        for (Map<String, Object> c : U.maps(reel.get("clips"))) {
            Map<String, Object> s = U.obj("id", U.str(c, "id"));
            for (String k : SCENE) {
                if (k.equals("id") || c.get(k) == null || "".equals(c.get(k))) continue;
                Object v = c.get(k);
                if (k.equals("template")) v = tplName(String.valueOf(v));
                else if (k.equals("overrides")) { Map<String, Object> o = new LinkedHashMap<>(); for (var e : U.map(v).entrySet()) o.put(e.getKey(), blockName(String.valueOf(e.getValue()))); v = o; }
                else if (k.equals("image_refs")) { List<Object> names = new ArrayList<>(); for (Object id : U.list(v)) { Map<String, Object> x = Story.item(reel, String.valueOf(id)); if (x != null) names.add(U.str(x, "name")); } v = names; }
                else if (k.equals("images")) {
                    Map<String, Object> pics = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(pics, "place")) pics.put("place", picRef(reel, U.str(pics, "place")));
                    if (pics.get("variants") != null) pics.put("variants", variantsOut(reel, U.map(c.get("images"))));   // by name (2026-12-03)
                    for (String part : List.of("characters", "things")) if (pics.get(part) != null) { List<Object> l = new ArrayList<>(); for (Object id : U.list(pics.get(part))) l.add(picRef(reel, String.valueOf(id))); pics.put(part, l); }
                    v = pics;
                }
                else if (k.equals("elements")) v = elementsOut(v);   // its own background elements, by name
                else if (k.equals("voice_more")) {   // (2026-12-08) its voice pieces after the first, their audio by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", audioRef(U.str(x, "audio"))); l.add(o); }
                    v = l;
                }
                else if (k.equals("sfx")) {   // its sounds by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", audioRef(U.str(x, "audio"))); l.add(o); }
                    v = l;
                }
                else if (k.equals("bg")) {
                    Map<String, Object> back = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(back, "video")) { Map<String, Object> vc = Cards.videoCard(reel, U.str(back, "video")); back.put("video", vc != null ? U.str(vc, "name") : videoRef(U.str(back, "video"))); }
                    v = back;
                }
                s.put(k, v);
            }
            scenes.add(s);
        }
        d.put("scenes", scenes);
        if (project != null) d.put("project", U.str(project, "name"));   // for reading only
        return d;
    }

    /** Background elements as a document has them: actions (BG elements blocks), pictures and movements by name. */
    static List<Object> elementsOut(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("element", blockName(U.str(x, "element")));
            if (U.truthy(x, "image")) o.put("image", imageRef(U.str(x, "image")));
            if (x.get("moves") != null) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : U.maps(x.get("moves"))) { Map<String, Object> mm = new LinkedHashMap<>(m); mm.put("movement", movementRef(U.str(m, "movement"))); ms.add(mm); }
                o.put("moves", ms);
            }
            out.add(o);
        }
        return out;
    }
    /** A movement (Catalog → Templates → Movements) by its name when no other has it, else its id. */
    static String movementRef(String id) {
        Map<String, Object> m = Movements.get(id);
        if (m == null) return id;
        String n = U.str(m, "name");
        long same = U.maps(Movements.list()).stream().filter(o -> U.str(o, "name").equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }
    static String movementId(String ref) {
        String r = ref.strip();
        if (Movements.get(r) != null) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> m : U.maps(Movements.list())) if (U.str(m, "name").equalsIgnoreCase(r)) hits.add(U.str(m, "id"));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** A picture in Catalog → Images by id or (unique) name, or null. */
    static String imageId(String ref) {
        String r = ref.strip();
        if (Store.IMAGES.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (var e : Store.IMAGES.entrySet()) if (U.str(e.getValue(), "name").equalsIgnoreCase(r)) hits.add(e.getKey());
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** (2026-12-03) A scene's variants with each variant by its name: {key: "Night"} when it only picks one, else {use?, switch}. */
    static Map<String, Object> variantsOut(Map<String, Object> reel, Map<String, Object> images) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : U.map(images.get("variants")).entrySet()) {
            if (e.getKey().equals("all")) { out.put("all", e.getValue()); continue; }   // (by name already)
            Map<String, Object> img = Variants.imageOf(reel, Variants.slotPic(images, e.getKey())), s = U.map(e.getValue());
            java.util.function.Function<String, String> nm = (id) -> { Map<String, Object> f = img == null ? null : Variants.find(img, id); return f == null ? id : U.str(f, "name"); };
            if (U.list(s.get("switch")).isEmpty()) { if (U.truthy(s, "use")) out.put(e.getKey(), nm.apply(U.str(s, "use"))); continue; }
            Map<String, Object> o = new LinkedHashMap<>();
            if (U.truthy(s, "use")) o.put("use", nm.apply(U.str(s, "use")));
            List<Object> sw = new ArrayList<>();
            for (Map<String, Object> w : U.maps(s.get("switch"))) { Map<String, Object> x = new LinkedHashMap<>(w); x.put("to", nm.apply(U.str(w, "to"))); sw.add(x); }
            o.put("switch", sw);
            out.put(e.getKey(), o);
        }
        return out;
    }

    /** Background elements from a document, as they're saved: actions, pictures and movements by name or id ("picture"
     *  is taken for "image"). A bad one is left out and said in bad; one whose picture isn't found is kept without it. */
    static List<Object> elementsIn(Object raw, boolean named, int max, List<String> bad) {
        List<Object> out = new ArrayList<>();
        if (!(raw instanceof List)) { bad.add("elements must be a list of {" + (named ? "name, " : "") + "element, image, settings?, moves?}: left out"); return null; }
        int i = 0;
        for (Object o : U.list(raw)) {
            i++;
            if (!(o instanceof Map)) { bad.add("element " + i + " isn't {" + (named ? "name, " : "") + "element, image…}: left out"); continue; }
            Map<String, Object> x = new LinkedHashMap<>(U.map(o));
            if (x.containsKey("picture") && !x.containsKey("image")) x.put("image", x.remove("picture"));
            String eid = Templates.resolveBlock(Templates.ELEMENT, x.get("element"));
            if (eid == null) { bad.add("element " + i + ": no BG elements action “" + x.get("element") + "” (Catalog → Template blocks → BG elements): left out"); continue; }
            x.put("element", eid);
            if (U.truthy(x, "image")) {
                String id = imageId(U.str(x, "image"));
                if (id == null) { bad.add("element " + i + ": no picture “" + U.str(x, "image") + "” in Catalog → Images: kept without a picture"); x.remove("image"); }
                else x.put("image", id);
            } else x.remove("image");
            if (x.get("moves") instanceof List<?> ms) {
                List<Object> l = new ArrayList<>();
                for (Object mo : ms) {
                    if (!(mo instanceof Map)) continue;
                    Map<String, Object> m = new LinkedHashMap<>(U.map(mo));
                    String mid = movementId(U.str(m, "movement"));
                    if (mid == null) { bad.add("element " + i + ": no movement “" + U.str(m, "movement") + "” in Catalog → Templates → Movements: that move left out"); continue; }
                    m.put("movement", mid);
                    l.add(m);
                }
                x.put("moves", l);
            }
            String e = Templates.elementsError(List.of(x), max, named);
            if (e != null) { bad.add(e.replaceFirst("^element 1", "element " + i) + ": left out"); continue; }
            if (out.size() >= max) { bad.add("at most " + max + " elements: element " + i + " left out"); continue; }
            out.add(x);
        }
        return out;
    }

    static String tplName(String id) { Map<String, Object> t = Templates.rawTemplate(id); return t == null ? id : U.str(t, "name"); }
    static String blockName(String id) { Map<String, Object> b = Templates.block(id); return b == null ? id : U.str(b, "name"); }
    /** An image as the document names it: its name when no other image has it, else its id. */
    static String imageRef(String id) { return uniqueName(Store.IMAGES, id); }
    /** A scene's picture in a document: a card by its name, else one of your images by name (or id). */
    static String picRef(Map<String, Object> reel, String id) { Map<String, Object> c = Story.item(reel, id); return c != null ? U.str(c, "name") : imageRef(id); }
    /** A card's Generate settings in a document: as set, without what it last made. */
    static Map<String, Object> genOut(Object gen) { Map<String, Object> g = new LinkedHashMap<>(U.map(gen)); g.remove("result"); return g; }
    static String audioRef(String id) { return uniqueName(Store.AUDIO, id); }
    static String videoRef(String id) { return uniqueName(Store.VIDEOS, id); }
    /** A video in Catalog → Videos by its id or (unique) name, or null. */
    static String videoId(Object ref) {
        String r = String.valueOf(ref).strip();
        if (Store.VIDEOS.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> x : Store.VIDEOS.values()) if (U.str(x, "name").equalsIgnoreCase(r)) hits.add(U.str(x, "id"));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    private static String uniqueName(Map<String, Map<String, Object>> all, String id) {
        Map<String, Object> x = all.get(id);
        if (x == null) return id;
        String n = U.str(x, "name");
        long same = all.values().stream().filter(o -> U.str(o, "name").equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }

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
                Api.Resp r = Api.call(method, body == null ? new LinkedHashMap<>() : body, parts);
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
            video();
            readVideoCards();
            images();
            List<String> before = U.maps(Store.REELS.getOrDefault(rid, reel).get("clips")).stream().map(x -> U.str(x, "id")).toList();
            scenes();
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
            if (doc.containsKey("format") && !FORMAT.equals(doc.get("format")))
                note("format", "format", "It says it's “" + doc.get("format") + "”, not a Pixel Studios video (" + FORMAT + "): it's read as one anyway.");
            if (doc.get("version") instanceof Number n && n.intValue() > VERSION)
                note("version", "version", "It was written for a newer version of the format (" + n + "): parts this studio doesn't know are left out.");
            for (String k : doc.keySet()) if (!TOP.contains(k) && !SETUP.contains(k) && !k.equals("project") && !k.equals("stage") && !AddOns.videoFields().contains(k))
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

        // ---- the video's own settings: one request with every part that passed its check

        void video() {
            Map<String, Object> b = new LinkedHashMap<>();
            List<String> changed = new ArrayList<>();
            videoText(b, changed);
            videoSetup(b, changed);
            videoTemplates(b, changed);
            videoCardsList(b, changed);
            videoElements(b, changed);
            videoVoices(b, changed);
            videoLooks(b, changed);
            backgroundMusic(b, changed);
            videoAudio(b, changed);
            summary.put("settings", changed);
            if (apply && !b.isEmpty()) call("POST", b, "reels", rid);
            if (!apply && !b.isEmpty()) { view = Json.copy(reel); Scenes.applyVideo(view, b); Templates.applyLists(view, b, true); }
        }

        /** Its title and script. */
        void videoText(Map<String, Object> b, List<String> changed) {
            if (doc.containsKey("title")) {
                String bad = Api.reelTextError(U.obj("title", doc.get("title")), false);
                if (bad != null) note("title", "title", bad + ": the video keeps its own.");
                else { b.put("title", U.str(doc, "title").strip()); changed.add("title"); }
            }
            if (doc.containsKey("script")) {
                String bad = Api.reelTextError(U.obj("script", doc.get("script")), false);
                if (bad != null) note("script", "script", bad + ": left out.");
                else { b.put("script", doc.get("script")); changed.add("script"); }
            }
        }

        /** Its setup (language, voice, subtitles, template…), from "setup" or the top of the document. */
        void videoSetup(Map<String, Object> b, List<String> changed) {
            Map<String, Object> setup = new LinkedHashMap<>();
            for (String k : SETUP) if (doc.containsKey(k)) setup.put(k, doc.get(k));   // also accepted at the top (an agent's script)
            if (doc.get("setup") != null) {
                if (!(doc.get("setup") instanceof Map)) note("setup", "setup", "setup must be an object: left out.");
                else for (var e : U.map(doc.get("setup")).entrySet()) {
                    if (!SETUP.contains(e.getKey())) note("setup." + e.getKey(), "setup → " + e.getKey(), "Not a setting of a video (" + String.join(", ", SETUP) + "): left out.");
                    else setup.put(e.getKey(), e.getValue());
                }
            }
            for (var e : setup.entrySet()) {
                String k = e.getKey(), bad = k.equals("sound") ? Templates.listsError(U.obj("sound", e.getValue()), true) : Scenes.videoError(U.obj(k, e.getValue()));
                Object v = e.getValue();
                if (bad != null && k.equals("subtitles") && v instanceof String s && List.of("on", "off", "true", "false").contains(s.toLowerCase(Locale.ROOT))) {
                    v = s.equalsIgnoreCase("on") || s.equalsIgnoreCase("true"); bad = null;
                }
                if (bad != null && k.equals("template")) {
                    String c = templateIssue("setup.template", "setup → template", bad + ".", String.valueOf(v), "Leave it out (the project's template)");
                    if (c.startsWith("use:")) { b.put("template", c.substring(4)); changed.add("template"); }
                    continue;
                }
                if (bad != null) { note("setup." + k, "setup → " + k, bad + ": left out."); continue; }
                b.put(k, v);
                changed.add(k);
            }
        }

        /** The templates it uses, by name (a near name to choose when one isn't a template). */
        void videoTemplates(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("templates")) return;
            if (doc.get("templates") != null && !(doc.get("templates") instanceof List)) { note("templates", "templates", "templates must be a list of template names: left out."); return; }
            b.put("templates", templateIds(doc.get("templates"), "templates", "templates → "));
            changed.add("templates");
        }

        /** Components → Elements: the video's own ready background elements, each with a name (its scenes pick from them). */
        void videoElements(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("elements")) return;
            if (doc.get("elements") == null) { b.put("elements", null); changed.add("elements"); return; }
            List<String> bad = new ArrayList<>();
            List<Object> els = elementsIn(doc.get("elements"), true, Templates.MAX_COMPONENT_ELEMENTS, bad);
            for (String x : bad) note("elements", "elements", x + ".");
            if (els == null) return;
            b.put("elements", els);
            changed.add("elements");
        }

        /** (2026-12-02) Setup → Voice: the video's own voice cards (name, model, voice, style, speed, language, default, note,
         *  effects: the voice studio's settings put on each voice made with it). Its scenes' voice_pick may name them. */
        void videoVoices(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("voices")) return;
            if (doc.get("voices") == null) { b.put("voices", List.of()); changed.add("voices"); return; }
            String bad = Voice.voicesError(doc.get("voices"));
            if (bad != null) { note("voices", "voices", "Voices: " + bad + ": left out."); return; }
            b.put("voices", docVoices());
            changed.add("voices");
        }
        /** The document's voices as they'll be kept, each with its id (given once, so its scenes' voice_pick can name it). */
        private List<Object> docVoicesKept;
        List<Object> docVoices() {
            if (docVoicesKept == null) docVoicesKept = doc.get("voices") instanceof List && Voice.voicesError(doc.get("voices")) == null ? Voice.cleanVoices(doc.get("voices")) : null;
            return docVoicesKept;
        }

        /** Components → Videos: video cards, or videos from Catalog → Videos by name or id. */
        void videoCardsList(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("videos")) return;
            if (doc.get("videos") != null && !(doc.get("videos") instanceof List)) { note("videos", "videos", "videos must be a list of names from Catalog → Videos: left out."); return; }
            List<Object> ids = new ArrayList<>();
            int i = 0;
            for (Object o : U.list(doc.get("videos"))) {
                if (ids.size() >= Cards.MAX_VIDEOS) {   // (code review 2026-12-08 #26) the rest would make the whole settings save fail
                    note("videos.max", "videos", "A video has at most " + Cards.MAX_VIDEOS + " video cards: the ones after the " + Cards.MAX_VIDEOS + "th are left out.");
                    break;
                }
                if (o instanceof Map<?, ?> m) {
                    Map<String, Object> card = videoCard(U.map(m), i);
                    if (card != null) ids.add(card);
                    i++;
                    continue;
                }
                String id = videoId(o);
                if (id == null) note("videos[" + i + "]", "videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
                else if (!ids.contains(id)) ids.add(id);
                i++;
            }
            b.put("videos", ids);
            changed.add("videos");
        }

        /** A video card {name, notes?, video?: a Catalog video's name or id, gen?}: as saved, or null (with a note) when it has no name. */
        Map<String, Object> videoCard(Map<String, Object> x, int i) {
            Map<String, Object> card = U.obj("name", U.str(x, "name"), "notes", U.str(x, "notes"), "video", "");
            for (Map<String, Object> h : Cards.videos(reel)) if (U.str(h, "name").equalsIgnoreCase(U.str(x, "name").strip())) card.put("id", U.str(h, "id"));   // the same card again
            if (x.get("gen") != null) {   // got from a prompt at Compile (Generate)
                String bad = Generate.specError(x.get("gen"), "video", "");
                if (bad != null) note("videos[" + i + "].gen", "videos → " + U.str(x, "name"), bad + ": kept without it.");
                else card.put("gen", x.get("gen"));
            }
            if (U.truthy(x, "video")) {
                String id = videoId(x.get("video"));
                if (id == null) note("videos[" + i + "].video", "videos → " + U.str(x, "name"), "No video called “" + x.get("video") + "” in Catalog → Videos: the card is kept without one (generate it, or link one later).");
                else card.put("video", id);
            }
            if (!U.truthy(card, "name") && U.truthy(card, "video")) card.put("name", U.str(Store.VIDEOS.get(U.str(card, "video")), "name"));   // no name and no video: left out below (was a 500)
            // (code review 2026-12-02 #20d) the same name twice in one file would give two cards one id: the second is left out
            if (U.truthy(card, "name") && !videoCardNames.add(U.str(card, "name").strip().toLowerCase(java.util.Locale.ROOT))) {
                note("videos[" + i + "]", "videos → " + U.str(card, "name"), "A second video card called “" + U.str(card, "name") + "”: left out (give it another name).");
                return null;
            }
            if (U.str(card, "name").length() > 60 || U.str(card, "notes").length() > 1000) {
                note("videos[" + i + "]", "videos → " + U.cut(U.str(card, "name"), 40), "A video card's name is at most 60 characters and its notes 1,000: cut to fit.");
                card.put("name", U.head(U.str(card, "name"), 60).strip());
                card.put("notes", U.head(U.str(card, "notes"), 1000));
            }
            if (U.truthy(card, "name")) return card;
            note("videos[" + i + "]", "videos", "A video card needs a name: left out.");
            return null;
        }

        /** Its captions, crop and watermark. */
        void videoLooks(Map<String, Object> b, List<String> changed) {
            if (doc.containsKey("captions")) {
                Object c = doc.get("captions");
                if (c != null && !List.of("none", "site").contains(String.valueOf(c))) note("captions", "captions", "captions must be \"none\", \"site\" or null: left out.");
                else { b.put("captions", c); changed.add("captions"); }
            }
            if (doc.containsKey("crop")) {
                String bad = doc.get("crop") == null ? null : doc.get("crop") instanceof Map ? Api.cropError(U.map(doc.get("crop"))) : "crop must be an object";
                if (bad != null) note("crop", "crop", "Crop: " + bad + ": left out (the project's crop)."); else { b.put("crop", doc.get("crop")); changed.add("crop"); }
            }
            if (doc.containsKey("brand")) {
                String bad = Brand.error(doc.get("brand"));
                if (bad != null) note("brand", "brand", "Watermark: " + bad + ": left out (the project's watermark)."); else { b.put("brand", doc.get("brand")); changed.add("watermark"); }
            }
        }

        /** Its background music: a track from your audio by name or id, with its volume and fades. */
        void backgroundMusic(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("background_music")) return;
            Object o = doc.get("background_music");
            if (o == null) { b.put("background_music", null); changed.add("background music"); }
            else if (!(o instanceof Map)) note("background_music", "background_music", "background_music must be {track, volume, fade_in, fade_out}: left out.");
            else {
                Map<String, Object> m = new LinkedHashMap<>(U.map(o));
                String id = audio(String.valueOf(m.containsKey("track") ? m.get("track") : m.get("id")), "background_music", "background music", "music");
                if (id != null) {
                    m.remove("track"); m.put("id", id);
                    String bad = Library.backgroundError(m);
                    if (bad != null) note("background_music.check", "background_music", "Background music: " + bad + ": left out.");
                    else { b.put("background_music", m); changed.add("background music"); }
                }
            }
        }

        /** Its audio: the clips' volume and up to 8 sounds from your audio. */
        void videoAudio(Map<String, Object> b, List<String> changed) {
            if (!doc.containsKey("audio")) return;
            Object o = doc.get("audio");
            if (o == null) { b.put("audio", null); changed.add("audio"); }
            else if (!(o instanceof Map)) note("audio", "audio", "audio must be {clip_volume, tracks}: left out.");
            else {
                Map<String, Object> m = new LinkedHashMap<>(U.map(o));
                List<Object> ts = new ArrayList<>();
                int i = 0;
                for (Map<String, Object> t : U.maps(m.get("tracks"))) {
                    if (ts.size() >= 8) { note("audio.tracks.max", "audio → tracks", "A video has at most 8 sounds: the ones after the 8th are left out."); break; }
                    Map<String, Object> x = new LinkedHashMap<>(t);
                    String id = audio(String.valueOf(x.containsKey("track") ? x.get("track") : x.get("id")), "audio.tracks[" + i + "]", "audio → sound " + (i + 1), "");
                    i++;
                    if (id == null) continue;
                    x.remove("track"); x.put("id", id);
                    ts.add(x);
                }
                m.put("tracks", ts);
                String bad = Library.audioError(m);
                if (bad != null) note("audio.check", "audio", "Audio: " + bad + ": left out.");
                else { b.put("audio", m); changed.add("audio"); }
            }
        }

        // ---- the video's images: added or changed by name, with their pictures from your images

        void images() {
            int added = 0, updated = 0;
            if (doc.get("images") != null && !(doc.get("images") instanceof List)) { note("images", "images", "images must be a list of {name, kind, notes, picture}: left out."); return; }
            int i = 0;
            for (Object o : U.list(doc.get("images"))) {
                String where = "images[" + i + "]";
                i++;
                Map<String, Object> x = o instanceof String s ? U.obj("name", s) : o instanceof Map<?, ?> m ? U.map(m) : null;
                if (x == null) { note(where, where, "An image must be {name, kind, notes, picture} (or just a name): left out."); continue; }
                String name = imageName(x, where);
                if (name == null) continue;
                String kind = imageKind(x, where, name);
                String notes = U.str(x, "notes");
                if (notes.length() > 1000) { note(where + ".notes", name, "Its notes are over 1,000 characters: cut to 1,000."); notes = U.head(notes, 1000); }
                String pic = null;
                if (U.truthy(x, "picture")) pic = picture(String.valueOf(x.get("picture")), where + ".picture", name);
                if (pic != null && pic.equals("skip-item")) continue;
                Map<String, Object> existing = null;
                for (Map<String, Object> y : U.maps(reel.get("images"))) if (U.str(y, "name").equalsIgnoreCase(name)) existing = y;
                if (existing == null && U.list(reel.get("images")).size() + added >= Story.MAX) { note(where, name, "A video has at most " + Story.MAX + " images: left out."); continue; }
                if (existing != null) updated++; else added++;
                String var = cardVariant(x, where, name, pic);   // (2026-12-03) the card's own variant, by name
                if (!apply) checkImage(x, where, name, kind, pic, existing);
                else saveImage(x, where, name, kind, notes, pic, existing, var);
            }
            summary.put("images_added", (long) added);
            summary.put("images_updated", (long) updated);
        }

        /** A card's variant (2026-12-03): one of its picture's, by name or id; "" for none (or its default). */
        String cardVariant(Map<String, Object> x, String where, String name, String pic) {
            if (!U.truthy(x, "variant")) return "";
            Map<String, Object> img = pic == null ? null : Store.IMAGES.get(pic);
            if (img == null) { note(where + ".variant", name, "A variant is picked from its picture's variants, and it has no picture from your images: left out."); return ""; }
            String v = variantOf(img, String.valueOf(x.get("variant")), where + ".variant", name);
            return v == null || v.equals(U.str(img, "variant_id")) ? "" : v;
        }

        /** A variant of img by name or id, or the owner's choice (another of its variants, or null: its default). */
        String variantOf(Map<String, Object> img, String want, String id, String where) {
            Map<String, Object> f = Variants.find(img, want);
            if (f != null) return U.str(f, "id");
            List<String> opts = new ArrayList<>(List.of("default", "Show its default (“" + Variants.defaultName(img) + "”)"));
            for (Map<String, Object> v : Variants.list(img)) { opts.add("use:" + U.str(v, "id")); opts.add("Use “" + U.str(v, "name") + "”"); }
            String chosen = issue(id, where, "“" + U.str(img, "name") + "” has no variant “" + want + "”" + (Variants.list(img).isEmpty() ? " (it has none yet: Catalog → Images → ✎ → Variants)" : "") + ".", "default", opts.toArray(new String[0]));
            return chosen.startsWith("use:") ? chosen.substring(4) : null;
        }

        /** The Catalog image behind a picture a scene names: one of your images, a card's, or one this import gives a card. */
        Map<String, Object> imageFor(String pid) {
            if (pid == null) return null;
            if (Store.IMAGES.containsKey(pid)) return Store.IMAGES.get(pid);
            Map<String, Object> card = Story.item(reel, pid);
            if (newPics.containsKey(pid)) return Store.IMAGES.get(newPics.get(pid));
            return card == null ? null : Store.IMAGES.get(U.str(card, "library"));
        }

        /** A scene's variants (2026-12-03): {key: "Name" | {use?, switch?: [{to, when, offset?}]}}, names made ids. */
        void sceneVariants(Map<String, Object> m, Map<String, Object> out, String where, String label) {
            if (m.get("variants") == null) return;
            if (!(m.get("variants") instanceof Map)) { note(where + ".images.variants", label + " → variants", "variants is {place | characters.<n> | things.<n>: a variant's name, or {use, switch}}: left out."); return; }
            Map<String, Object> res = new LinkedHashMap<>();
            for (var e : U.map(m.get("variants")).entrySet()) {
                String key = e.getKey(), w = where + ".images.variants." + key, l = label + " → variants → " + key;
                if (!Variants.KEY.matcher(key).matches()) { note(w, l, "Not a picture of the scene (place, characters.<n>, things.<n>, or all): left out."); continue; }
                if (key.equals("all")) {   // (2026-12-03) the whole scene, by name: kept as names
                    Map<String, Object> o = e.getValue() instanceof Map<?, ?> mm ? new LinkedHashMap<>(U.map(mm)) : U.obj();
                    String bad = Variants.sceneError(U.obj("variants", U.obj("all", o)), null);
                    if (bad != null) { note(w, l, "Variants: " + bad + ": left out."); continue; }
                    if (!o.isEmpty()) res.put("all", o);
                    continue;
                }
                Map<String, Object> img = imageFor(Variants.slotPic(out, key));
                if (img == null) { note(w, l, "The scene has no picture from your images there, so it has no variants: left out."); continue; }
                Map<String, Object> s = e.getValue() instanceof String str ? U.obj("use", str) : U.map(e.getValue()), o = new LinkedHashMap<>();
                if (U.truthy(s, "use")) { String v = variantOf(img, U.str(s, "use"), w + ".use", l); if (v != null) o.put("use", v); }
                List<Object> sw = new ArrayList<>();
                int k = 0;
                for (Map<String, Object> x : U.maps(s.get("switch"))) {
                    String v = variantOf(img, U.str(x, "to"), w + ".switch[" + k + "]", l + " → switch");
                    k++;
                    if (v == null) v = Variants.defaultId(img);
                    Map<String, Object> y = new LinkedHashMap<>(x);
                    y.put("to", v);
                    sw.add(y);
                }
                if (!sw.isEmpty()) o.put("switch", sw);
                String bad = Variants.sceneError(U.obj("variants", U.obj(key, o)), null);
                if (bad != null) { note(w, l, "Variants: " + bad + ": left out."); continue; }
                if (!o.isEmpty()) res.put(key, o);
            }
            if (!res.isEmpty()) out.put("variants", res);
        }

        /** (2026-12-03) flip is replaced by faces: an old document's flips are taken out, each with a note. */
        void dropFlips(Object cast, String where, String label) {
            if (!(cast instanceof Map)) return;
            Map<String, Object> c = U.map(cast);
            int k = 0;
            for (Map<String, Object> x : U.maps(c.get("characters"))) { if (x.remove("flip") != null) note(where + ".cast.characters[" + k + "].flip", label + " → character " + (k + 1), "flip is no longer used: say which way it looks with faces (left, right or as drawn). Left out."); k++; }
            k = 0;
            for (Map<String, Object> x : U.maps(U.map(c.get("things")).get("items"))) { if (x.remove("flip") != null) note(where + ".cast.things[" + k + "].flip", label + " → thing " + (k + 1), "flip is no longer used: say faces (left, right or as drawn). Left out."); k++; }
        }

        /** An image's name (cut to 60 characters), or null (with a note) when it has none. */
        String imageName(Map<String, Object> x, String where) {
            String name = U.str(x, "name").strip();
            if (name.isEmpty()) { note(where, where, "An image needs a name: left out."); return null; }
            if (name.length() > 60) { note(where + ".name", where + " → " + name, "Names are at most 60 characters: cut to 60."); name = U.head(name, 60); }
            return name;
        }

        /** An image's kind: character, place or thing (none given: a character; one that isn't: a thing). */
        String imageKind(Map<String, Object> x, String where, String name) {
            String kind = U.str(x, "kind").toLowerCase(Locale.ROOT);
            if (!Story.KINDS.contains(kind)) {
                if (!kind.isEmpty()) note(where + ".kind", name, "Its kind “" + kind + "” isn't character, place or thing: it's a thing (change it in its card).");
                kind = kind.isEmpty() ? "character" : "thing";
            }
            return kind;
        }

        /** While checking: the image as it will be (scenes may name it), and its Generate settings checked. */
        void checkImage(Map<String, Object> x, String where, String name, String kind, String pic, Map<String, Object> existing) {
            itemIds.putIfAbsent(name.toLowerCase(Locale.ROOT), existing != null ? U.str(existing, "id") : "new:" + name);
            if (pic != null && !pic.equals("none")) { linked.add(pic); newPics.put(existing != null ? U.str(existing, "id") : "new:" + name, pic); }
            String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
            if (bad != null) note(where + ".gen", name, bad + ": kept without it.");
        }

        /** Importing: the image added (or changed), then given its picture. */
        void saveImage(Map<String, Object> x, String where, String name, String kind, String notes, String pic, Map<String, Object> existing, String var) {
            Map<String, Object> body = U.obj("kind", kind, "name", name, "notes", notes);
            if (existing != null) body.put("id", U.str(existing, "id"));
            if (x.containsKey("gen")) {   // got from a prompt at Compile (Generate)
                String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
                if (bad != null) note(where + ".gen", name, bad + ": kept without it.");
                else body.put("gen", x.get("gen"));
            }
            Map<String, Object> got = answer(call("POST", body, "reels", rid, "images"));
            if (got == null) return;
            String sid = U.str(got, "id");
            itemIds.put(name.toLowerCase(Locale.ROOT), sid);
            if (pic != null && !pic.equals("none") && (existing == null || !pic.equals(U.str(existing, "library")) || !var.equals(U.str(existing, "variant")))) {
                call("POST", var.isEmpty() ? U.obj("from_image", pic) : U.obj("from_image", pic, "variant", var), "reels", rid, "images", sid, "image");
                linked.add(pic);
            }
        }

        // ---- the scenes

        void scenes() {
            if (doc.get("scenes") == null) { summary.put("scenes_new", 0L); summary.put("scenes_updated", 0L); return; }
            if (!(doc.get("scenes") instanceof List)) { note("scenes", "scenes", "scenes must be a list: left out."); return; }
            List<Object> list = new ArrayList<>(U.list(doc.get("scenes")));
            List<Map<String, Object>> have = new ArrayList<>(U.maps(reel.get("clips")));
            // (code review 2026-12-02 #20h) at most MAX_SCENES in the video: appending counts the scenes it has; a list cut
            // short never removes the video's scenes past it
            int room = mode.equals("update") ? MAX_SCENES : Math.max(0, MAX_SCENES - have.size());
            if (list.size() > room) {
                note("scenes.max", "scenes", "A video has at most " + MAX_SCENES + " scenes: " + (list.size() - room) + " of this file's are left out" + (mode.equals("update") ? "" : " (the video has " + have.size() + " already)") + (removeExtra ? ", and the video's other scenes are kept." : "."));
                list = list.subList(0, room);
                removeExtra = false;
            }
            Set<String> haveIds = new HashSet<>(), named = new HashSet<>();
            for (Map<String, Object> c : have) haveIds.add(U.str(c, "id"));
            for (Object o : list) if (o instanceof Map<?, ?> m && haveIds.contains(String.valueOf(m.get("id")))) named.add(String.valueOf(m.get("id")));
            List<Map<String, Object>> pool = new ArrayList<>();   // the video's scenes no scene of the document names, in order
            if (mode.equals("update")) for (Map<String, Object> c : have) if (!named.contains(U.str(c, "id"))) pool.add(c);
            List<String> order = new ArrayList<>();
            Set<String> used = new HashSet<>();   // (code review 2026-12-02 #20a) a video scene named by two of the file's scenes
            int fresh = 0, updated = 0;
            for (int i = 0; i < list.size(); i++) {
                String where = "scenes[" + i + "]", label = "scene " + (i + 1);
                Object o = list.get(i);
                Map<String, Object> s = o instanceof String str ? U.obj("prompt", str) : o instanceof Map<?, ?> m ? new LinkedHashMap<>(U.map(m)) : null;
                if (s == null) { note(where, label, "A scene must be an object (or the idea as text): left out."); continue; }
                for (var a : SCENE_ALIASES.entrySet()) if (s.containsKey(a.getKey()) && !s.containsKey(a.getValue())) s.put(a.getValue(), s.remove(a.getKey()));
                if (mode.equals("update") && U.truthy(s, "id") && !used.add(U.str(s, "id"))) {
                    note(where + ".id", label, "Scene “" + U.str(s, "id") + "” is named twice in this file: this one is put in the next scene in order (or added).");
                    s.remove("id");
                }
                Map<String, Object> target = sceneTarget(s, where, label, have, haveIds, pool);
                if (target != null) used.add(U.str(target, "id"));
                Map<String, Object> body = sceneBody(s, where, label, target);
                String cid;
                if (target != null) { cid = U.str(target, "id"); updated++; }
                else {
                    fresh++;
                    if (!apply) { order.add("new"); continue; }
                    Map<String, Object> made = answer(call("POST", new LinkedHashMap<>(), "reels", rid, "clips"));
                    if (made == null) continue;
                    cid = U.str(made, "id");
                }
                order.add(cid);
                if (apply) { linkImages(); linkOthers(); if (!body.isEmpty()) call("POST", body, "reels", rid, "clips", cid); }
            }
            if (!apply) { linkImages(); linkOthers(); }
            List<String> extra = new ArrayList<>();
            if (mode.equals("update")) for (Map<String, Object> c : pool) extra.add(U.str(c, "id"));
            summary.put("scenes_new", (long) fresh);
            summary.put("scenes_updated", (long) updated);
            summary.put(removeExtra ? "scenes_removed" : "scenes_kept", (long) extra.size());
            if (apply) finishScenes(order, extra);
        }

        /** The video's scene a document's scene goes into: the one with its id, else (updating) the next one no scene
         *  names; null for a new scene. Appending, its id is dropped. */
        Map<String, Object> sceneTarget(Map<String, Object> s, String where, String label, List<Map<String, Object>> have, Set<String> haveIds, List<Map<String, Object>> pool) {
            if (!mode.equals("update")) {
                if (U.truthy(s, "id")) s.remove("id");
                return null;
            }
            String id = U.str(s, "id");
            if (!id.isEmpty() && haveIds.contains(id)) return have.stream().filter(c -> U.str(c, "id").equals(id)).findFirst().orElse(null);
            if (!id.isEmpty()) note(where + ".id", label, "No scene “" + id + "” in this video: it's put in the next scene in order (or added).");
            return pool.isEmpty() ? null : pool.remove(0);
        }

        /** Importing: the scenes the document doesn't have removed (remove_extra), and (updating) the document's order
         *  first, then the video's scenes it didn't have. */
        void finishScenes(List<String> order, List<String> extra) {
            if (removeExtra) for (String id : extra) call("DELETE", null, "reels", rid, "clips", id);
            if (mode.equals("update")) {
                List<String> o = new ArrayList<>(order);
                if (!removeExtra) o.addAll(extra);
                for (Map<String, Object> c : U.maps(reel.get("clips"))) if (!o.contains(U.str(c, "id"))) o.add(U.str(c, "id"));
                o.removeIf(id -> U.maps(reel.get("clips")).stream().noneMatch(c -> U.str(c, "id").equals(id)));
                call("POST", U.obj("clip_ids", new ArrayList<Object>(o)), "reels", rid, "order");
            }
        }

        /** A scene's fields, each checked on its own: a bad one becomes an issue and is left out. The parts are checked
         *  (and put in the body) in this order. */
        Map<String, Object> sceneBody(Map<String, Object> s, String where, String label, Map<String, Object> target) {
            Map<String, Object> b = new LinkedHashMap<>();
            for (String k : s.keySet()) if (!SCENE.contains(k) && !List.of("characters", "places", "things").contains(k))
                note(where + "." + k, label + " → " + k, "Not a part of a scene, so it's left out.");
            sceneTexts(s, b, where, label);
            sceneTemplate(s, b, where, label, target);
            sceneRefs(s, b, where, label);
            scenePictures(s, b, where, label);
            sceneBg(s, b, where, label);
            sceneLooks(s, b, where, label);
            sceneSounds(s, b, where, label, target);
            sceneVoice(s, b, where, label);
            sceneOverlaps(b, where, label, target);
            return b;
        }

        /** Characters (and things placed by hand) that would overlap (2026-12-01, Overlaps): an issue each, to move them
         *  apart (the default), make both smaller, or keep as is. The fix goes into the scene's own layers. */
        void sceneOverlaps(Map<String, Object> b, String where, String label, Map<String, Object> target) {
            Map<String, Object> images = b.get("images") instanceof Map ? U.map(b.get("images")) : target != null ? U.map(target.get("images")) : U.obj();
            if (U.list(images.get("characters")).size() + U.list(images.get("things")).size() < 2) return;
            String tid = b.containsKey("template") ? U.str(b, "template") : target != null && U.truthy(target, "template") ? U.str(target, "template") : U.truthy(reel, "template") ? U.str(reel, "template") : U.str(project, "template");
            Map<String, Object> t0 = Templates.rawTemplate(Templates.resolve(tid) == null ? tid : Templates.resolve(tid));
            if (t0 == null) return;
            Map<String, Object> tpl = new LinkedHashMap<>(t0), slots = new LinkedHashMap<>(U.map(t0.get("slots")));
            Map<String, Object> ov = b.containsKey("overrides") ? U.map(b.get("overrides")) : target != null ? U.map(target.get("overrides")) : U.obj();
            slots.putAll(ov);
            tpl.put("slots", slots);
            Object cast = b.containsKey("cast") ? b.get("cast") : target != null ? target.get("cast") : null;
            List<Map<String, Object>> found = Overlaps.check(reel, tpl, cast instanceof Map ? U.map(cast) : null, images, newPics);
            int k = 0;
            for (Map<String, Object> o : found) {
                String a = U.str(o, "a"), c = U.str(o, "b");
                Map<String, Object> apart = U.map(o.get("apart")), smaller = U.map(o.get("smaller"));
                String chosen = issue(where + ".overlap[" + k++ + "]", label + " → " + a + " and " + c,
                        a + " (" + U.str(o, "a_name") + ") overlaps " + c + " (" + U.str(o, "b_name") + ") by " + o.get("across") + "% of the frame's width"
                                + " (estimated from where the template and layers put them and how much of each picture is drawn; a rigged one as far as its moving parts reach)."
                                + " If it's meant (a crowd, a thing held), keep it and mark it overlap_ok on its cast member or layer.",
                        apart.isEmpty() ? "smaller" : "apart",
                        "apart", apart.isEmpty() ? "Move them apart (no room in the frame: both would stand partly outside it, so it does nothing)" : "Move them apart (" + a + " to x " + apart.get(a) + ", " + c + " to x " + apart.get(c) + ")",
                        "smaller", "Make both smaller (size " + smaller.get(a) + " and " + smaller.get(c) + ")", "keep", "Keep as is");
                if (chosen.equals("keep") || chosen.equals("apart") && apart.isEmpty()) continue;
                Map<String, Object> img = b.get("images") instanceof Map ? U.map(b.get("images")) : new LinkedHashMap<>(images);
                Map<String, Object> layers = new LinkedHashMap<>(U.map(img.get("layers")));
                for (String key : List.of(a, c)) {
                    Map<String, Object> l = new LinkedHashMap<>(U.map(layers.get(key)));
                    if (chosen.equals("apart")) l.put("x", apart.get(key)); else l.put("size", smaller.get(key));
                    layers.put(key, l);
                }
                img.put("layers", layers);
                b.put("images", img);
            }
        }

        /** Its name, prompt and description (cut to fit), and its narration, length and the other scene settings. */
        void sceneTexts(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (s.containsKey("name")) {
                String n = U.str(s, "name").strip();
                if (n.length() > Scenes.MAX_NAME) note(where + ".name", label, "A scene's name is at most " + Scenes.MAX_NAME + " characters: cut to " + Scenes.MAX_NAME + ".");
                b.put("name", n.length() > Scenes.MAX_NAME ? U.head(n, Scenes.MAX_NAME) : n);
            }
            for (String[] t : new String[][]{{"prompt", "" + Scenes.MAX_PROMPT}, {"description", "" + Scenes.MAX_DESCRIPTION}}) if (s.containsKey(t[0])) {
                Object v = s.get(t[0]);
                int max = Integer.parseInt(t[1]);
                if (v != null && !(v instanceof String)) { note(where + "." + t[0], label + " → " + t[0], t[0] + " must be text: left out."); continue; }
                String str = v == null ? "" : (String) v;
                if (str.length() > max) { note(where + "." + t[0], label + " → " + t[0], "Over " + max + " characters: cut to " + max + "."); str = U.head(str, max); }
                b.put(t[0], str);
            }
            for (String k : Scenes.SCENE_KEYS) if (s.containsKey(k)) {
                String bad = s.get(k) == null ? null : Scenes.sceneError(U.obj(k, s.get(k)));
                if (bad != null) note(where + "." + k, label + " → " + k, bad + ": left out.");
                else b.put(k, s.get(k));
            }
        }

        /** Its template (a near name to choose), its slots' blocks (overrides) and its template settings. */
        void sceneTemplate(Map<String, Object> s, Map<String, Object> b, String where, String label, Map<String, Object> target) {
            if (s.containsKey("template")) {
                Object v = s.get("template");
                if (v != null && !"".equals(v) && Templates.resolve(v) == null) {
                    String c = templateIssue(where + ".template", label + " → template", "No template called “" + v + "”.", String.valueOf(v), "Leave it out (the video's template)");
                    if (c.startsWith("use:")) b.put("template", c.substring(4));
                } else b.put("template", v);
            }
            if (s.containsKey("overrides")) {
                Object v = s.get("overrides");
                if (v != null && !(v instanceof Map)) note(where + ".overrides", label + " → overrides", "overrides must be {slot: block}: left out.");
                else {
                    Map<String, Object> o = new LinkedHashMap<>();
                    for (var e : U.map(v).entrySet()) {
                        String bad = Templates.sceneError(U.obj("overrides", U.obj(e.getKey(), e.getValue())));
                        if (bad != null) note(where + ".overrides." + e.getKey(), label + " → " + e.getKey(), bad + ": left out.");
                        else o.put(e.getKey(), e.getValue());
                    }
                    b.put("overrides", v == null ? null : o);
                }
            }
            if (s.containsKey("template_settings")) {
                // (code review 2026-12-02 #21) a picture setting that isn't the video's or project's own: add it, or leave the
                // setting out; one being added is left out of the check (it's the video's by the time the scene is saved)
                Map<String, Object> ts = new LinkedHashMap<>(), chk = new LinkedHashMap<>();
                for (var e : U.map(s.get("template_settings")).entrySet()) {
                    Map<String, Object> vals = new LinkedHashMap<>(U.map(e.getValue())), cv = new LinkedHashMap<>(vals);
                    for (String k : new ArrayList<>(vals.keySet())) {
                        String pic = String.valueOf(vals.get(k));
                        if (!Store.IMAGES.containsKey(pic)) continue;
                        if (!ownOrAdd(pic, where + ".template_settings." + e.getKey() + "." + k, label + " → " + e.getKey() + " → " + k)) { vals.remove(k); cv.remove(k); }
                        else {
                            want(pic, "place");   // added to the video's images (as a place: it's a background), unless already its own
                            if (pendingPic(pic) || toLink.containsKey(pic)) cv.remove(k);
                        }
                    }
                    ts.put(e.getKey(), vals);
                    chk.put(e.getKey(), cv);
                }
                if (s.get("template_settings") instanceof Map) s.put("template_settings", ts);
                Map<String, Object> probe = new LinkedHashMap<>(b);
                probe.put("template_settings", s.get("template_settings") instanceof Map ? chk : s.get("template_settings"));
                String bad = Templates.tweaksError(view, target == null ? new LinkedHashMap<>() : target, probe);
                if (bad != null) note(where + ".template_settings", label + " → template_settings", bad + ": left out.");
                else b.put("template_settings", s.get("template_settings"));
            }
        }

        /** Who and what is in it: the video's or project's images by name (or names listed as characters, places,
         *  things); one that isn't there is added (no picture yet) unless the owner leaves it out. */
        void sceneRefs(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (!(s.containsKey("image_refs") || s.containsKey("characters") || s.containsKey("places") || s.containsKey("things") && !(s.get("things") instanceof Map))) return;
            List<Object> refs = new ArrayList<>();
            List<String[]> wanted = new ArrayList<>();
            for (Object n : Scenes.namesOf(s.get("image_refs"))) wanted.add(new String[]{String.valueOf(n), "character"});
            for (String[] kv : new String[][]{{"characters", "character"}, {"places", "place"}, {"things", "thing"}})
                if (!(s.get(kv[0]) instanceof Map)) for (Object n : Scenes.namesOf(s.get(kv[0]))) wanted.add(new String[]{String.valueOf(n), kv[1]});
            int j = 0;
            for (String[] w : wanted) {
                String id = itemId(w[0]);
                if (id == null) {
                    String c = issue(where + ".image_refs[" + j + "]", label + " → " + w[0], "“" + w[0] + "” isn't one of this video's or project's images.", "add",
                            "add", "Add it as a new " + w[1] + " (no picture yet)", "skip", "Leave it out");
                    if (c.equals("add")) id = addCard(w[0], w[1]);
                }
                if (id != null && !refs.contains(id)) refs.add(id);
                j++;
            }
            if (apply) b.put("image_refs", refs);
        }

        /** A card a scene names that isn't there: added to the video (importing) or noted as to be added (checking). Its id, or null. */
        String addCard(String name, String kind) {
            String id = null;
            if (apply) {
                Map<String, Object> got = answer(call("POST", U.obj("kind", kind, "name", name.length() > 60 ? U.head(name, 60) : name, "notes", ""), "reels", rid, "images"));
                if (got != null) { id = U.str(got, "id"); itemIds.put(name.toLowerCase(Locale.ROOT), id); }
            } else { id = "new:" + name; itemIds.put(name.toLowerCase(Locale.ROOT), id); }
            return id;
        }

        /** Its own pictures: your images (by name or id, or a video's or project's image by name), with their layers,
         *  morphs and thing sizes. */
        void scenePictures(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (!(s.get("images") != null || s.containsKey("images"))) return;
            Object v = s.get("images");
            if (v == null) { b.put("images", new LinkedHashMap<>()); return; }
            if (!(v instanceof Map)) { note(where + ".images", label + " → images", "images must be {place, characters, things, thing_sizes}: left out."); return; }
            Map<String, Object> m = U.map(v), out = new LinkedHashMap<>();
            for (String k : m.keySet()) if (!List.of("place", "characters", "things", "thing_sizes", "morphs", "layers", "variants").contains(k)) note(where + ".images." + k, label + " → images → " + k, "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.");
            if (m.get("layers") != null) {   // where each picture ends up (its Layers): checked; bad ones are left out
                String bad = Templates.layersError(m.get("layers"));
                if (bad != null) note(where + ".images.layers", label + " → layers", "Layers: " + bad + ": left out.");
                else out.put("layers", m.get("layers"));
            }
            if (m.get("morphs") != null) {   // each picture's morph: checked; a bad one is left out
                String bad = Templates.morphsError(m.get("morphs"));
                if (bad != null) note(where + ".images.morphs", label + " → morphs", "Morphs: " + bad + ": left out.");
                else out.put("morphs", m.get("morphs"));
            }
            scenePictureRefs(m, out, where, label);
            sceneVariants(m, out, where, label);
            if (m.get("thing_sizes") != null) {
                // (code review 2026-12-02 #20e) compared as numbers (100 and 100.0 are the same size), at most MAX_THINGS (was 10)
                List<Object> given = U.list(m.get("thing_sizes")), sz = new ArrayList<>();
                boolean changed = given.size() > Templates.MAX_THINGS;
                for (Object o : given.subList(0, Math.min(given.size(), Templates.MAX_THINGS))) {
                    double size = o instanceof Number n ? Math.max(50, Math.min(200, n.doubleValue())) : 100.0;
                    if (!(o instanceof Number n) || n.doubleValue() != size) changed = true;
                    sz.add(size);
                }
                if (changed) note(where + ".images.thing_sizes", label + " → thing_sizes", "Thing sizes are 50 to 200 (%), at most " + Templates.MAX_THINGS + ": changed to fit.");
                out.put("thing_sizes", sz);
            }
            Map<String, Object> chk = new LinkedHashMap<>(out);   // a card this import adds isn't there yet while checking
            chk.remove("variants");   // (checked as they were made from names: a pending card would shift the places)
            if (U.truthy(chk, "place") && pendingPic(chk.get("place"))) chk.remove("place");   // (a card this import adds isn't there yet)
            for (String k : List.of("characters", "things")) if (chk.get(k) != null) chk.put(k, new ArrayList<>(U.list(chk.get(k)).stream().filter(o -> !pendingPic(o)).toList()));
            String bad = Templates.picturesError(chk, reel);
            if (bad != null) note(where + ".images.check", label + " → images", "Images: " + bad + ": left out.");
            else b.put("images", out);
        }

        /** A scene's place, characters and things (at most Templates.MAX_CHARS / MAX_THINGS), each a card or one of your images. */
        void scenePictureRefs(Map<String, Object> m, Map<String, Object> out, String where, String label) {
            if (U.truthy(m, "place")) { String p = scenePic(String.valueOf(m.get("place")), where + ".images.place", label + " → place"); if (p != null && !p.equals("none") && !p.equals("skip-item") && ownOrAdd(p, where + ".images.place", label + " → place")) { out.put("place", p); want(p, "place"); } }
            for (String[] part : new String[][]{{"characters", String.valueOf(Templates.MAX_CHARS), "character"}, {"things", String.valueOf(Templates.MAX_THINGS), "thing"}}) {
                if (m.get(part[0]) == null) continue;
                List<Object> ids = new ArrayList<>();
                int k = 0;
                for (Object r : m.get(part[0]) instanceof List<?> l ? l : List.of(m.get(part[0]))) {
                    String p = scenePic(String.valueOf(r), where + ".images." + part[0] + "[" + k + "]", label + " → " + r);
                    k++;
                    if (p == null || p.equals("none") || p.equals("skip-item")) continue;
                    if (!ownOrAdd(p, where + ".images." + part[0] + "[" + (k - 1) + "]", label + " → " + r)) continue;
                    if (ids.size() >= Integer.parseInt(part[1])) { note(where + ".images." + part[0] + ".max", label + " → " + part[0], "A scene has at most " + part[1] + " " + part[0] + ": the ones after are left out."); break; }
                    ids.add(p);
                    want(p, part[2]);
                }
                out.put(part[0], ids);
            }
        }

        /** (2026-12-01) A picture a scene names: the video's or its project's (a card, or a Catalog picture one of them
         *  uses), one this import adds, or one of your images the owner chooses to add to the video's images (the
         *  default) or leave out of the scene. True to keep it. */
        boolean ownOrAdd(String p, String id, String where) {
            if (!Store.IMAGES.containsKey(p) || Cards.ownPicture(view, project, p) || linked.contains(p) || toLink.containsKey(p)) return true;
            String name = U.str(Store.IMAGES.get(p), "name");
            return issue(id + ".own", where, "“" + name + "” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "add",
                    "add", "Add it to this video's images", "skip", "Leave it out of this scene").equals("add");
        }
        boolean pendingPic(Object o) { String x = String.valueOf(o); return x.startsWith("new:") || (!Cards.ownPicture(view, project, x) && (toLink.containsKey(x) || linked.contains(x))); }

        /** Its background besides the place: a video (a card, or by name or id from Catalog → Videos), start, motion. */
        void sceneBg(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (!s.containsKey("bg")) return;
            Object v = s.get("bg");
            if (v == null) { b.put("bg", new LinkedHashMap<>()); return; }
            if (!(v instanceof Map)) { note(where + ".bg", label + " → bg", "bg must be {video, start, motion}: left out."); return; }
            Map<String, Object> m = new LinkedHashMap<>(U.map(v));
            String card = U.truthy(m, "video") ? videoCardId(String.valueOf(m.get("video"))) : null;
            if (card != null) m.put("video", card);   // a video card: the document's, the video's or its project's
            else if (U.truthy(m, "video")) {
                String id = videoId(m.get("video"));
                if (id == null) { note(where + ".bg.video", label + " → bg → video", "No video called “" + m.get("video") + "” in Catalog → Videos: the background stays a picture."); m.remove("video"); m.remove("start"); }
                else if (Cards.ownVideo(view, project, id) || vidsToAdd.contains(id) || vidsAdded.contains(id)) m.put("video", id);
                else if (issue(where + ".bg.video.own", label + " → bg → video", "“" + U.str(Store.VIDEOS.get(id), "name") + "” is one of your videos (Catalog → Videos), not this video's or its project's: a scene only shows the video's and project's own videos.", "add",
                        "add", "Add it to this video's videos", "skip", "Leave it out (the background stays a picture)").equals("add")) { m.put("video", id); vidsToAdd.add(id); }
                else { m.remove("video"); m.remove("start"); }
            }
            Map<String, Object> chk = new LinkedHashMap<>(m);
            if (U.str(chk, "video").startsWith("new:") || vidsToAdd.contains(U.str(chk, "video")) || (vidsAdded.contains(U.str(chk, "video")) && !Cards.ownVideo(view, project, U.str(chk, "video")))) chk.remove("video");
            String bad = Videos.bgError(chk, reel);
            if (bad != null) note(where + ".bg", label + " → bg", "BG: " + bad + ": left out.");
            else b.put("bg", Videos.cleanBg(m));
        }

        /** Its trim (edit), crop and watermark. */
        void sceneLooks(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (s.containsKey("edit")) {
                String bad = Media.editError(s.get("edit"));
                if (bad != null) note(where + ".edit", label + " → edit", "Its trim: " + bad + ": left out."); else b.put("edit", s.get("edit"));
            }
            if (s.containsKey("crop")) {
                String bad = s.get("crop") == null ? null : s.get("crop") instanceof Map ? Api.cropError(U.map(s.get("crop"))) : "crop must be an object";
                if (bad != null) note(where + ".crop", label + " → crop", "Crop: " + bad + ": left out."); else b.put("crop", s.get("crop"));
            }
            if (s.containsKey("brand")) {
                String bad = Brand.error(s.get("brand"));
                if (bad != null) note(where + ".brand", label + " → brand", "Watermark: " + bad + ": left out."); else b.put("brand", s.get("brand"));
            }
        }

        /** Its own cast (its template pop-up → Cast) and sound effects pinned to moments (sounds by name or id); null =
         *  the template's. */
        void sceneSounds(Map<String, Object> s, Map<String, Object> b, String where, String label, Map<String, Object> target) {
            if (s.containsKey("cast")) {
                if (s.get("cast") == null) b.put("cast", null);
                else { dropFlips(s.get("cast"), where, label); String bad = Templates.castError(s.get("cast")); if (bad != null) note(where + ".cast", label + " → cast", "Its cast: " + bad + ": left out."); else b.put("cast", s.get("cast")); }
            }
            if (s.containsKey("elements")) {   // its own background elements (its template pop-up → Background → Elements); null = the template's
                if (s.get("elements") == null) b.put("elements", null);
                else {
                    List<String> bad = new ArrayList<>();
                    List<Object> els = elementsIn(s.get("elements"), false, Templates.MAX_ELEMENTS, bad);
                    for (String x : bad) note(where + ".elements", label + " → elements", "Its background elements: " + x + ".");
                    if (els != null) {   // (2026-12-01) only the video's or project's ready elements (or ones the owner adds to the video now)
                        List<Object> kept = new ArrayList<>();
                        int i = 0;
                        // its template's own elements count too: the file's, else the scene's own, else the video's (as the
                        // server checks it; code review 2026-12-02 #20f: an existing scene's own template was skipped)
                        Object tref = s.get("template") != null ? Templates.resolve(s.get("template"))
                                : target != null && U.truthy(target, "template") ? U.str(target, "template") : Scenes.effective(project, view).get("template");
                        List<Map<String, Object>> tplEls = U.maps(U.map(Templates.rawTemplate(String.valueOf(tref))).get("elements"));
                        for (Map<String, Object> e : U.maps(els)) {
                            i++;
                            if (Cards.ownElement(view, project, e) || sameEl(elsToAdd, e) || sameEl(elsAdded, e) || sameEl(tplEls, e)) { kept.add(e); continue; }
                            String blk = U.str(Templates.block(U.str(e, "element")), "name"), pic = U.truthy(e, "image") ? U.str(Store.IMAGES.get(U.str(e, "image")), "name") : "no picture";
                            if (issue(where + ".elements[" + (i - 1) + "].own", label + " → elements → " + blk, "“" + blk + " · " + pic + "” isn't one of this video's or its project's ready elements (Components → Elements): a scene only shows those.", "add",
                                    "add", "Add it to this video's Components → Elements", "skip", "Leave it out of this scene").equals("add")) {
                                Map<String, Object> ready = new LinkedHashMap<>(e);
                                ready.remove("carry");
                                String nm = blk + (U.truthy(e, "image") ? " · " + pic : "");
                                ready.put("name", nm.length() > 80 ? U.head(nm, 80) : nm);
                                elsToAdd.add(ready);
                                kept.add(e);
                            }
                        }
                        b.put("elements", kept);
                    }
                }
            }
            if (s.get("voice_more") instanceof List<?> vm) {   // (2026-12-08) its voice pieces after the first, their audio by name or id
                List<Object> l = new ArrayList<>();
                int k = 0;
                for (Map<String, Object> x : U.maps(vm)) {
                    String id = audio(U.str(x, "audio"), where + ".voice_more[" + k + "].audio", label + " → voice_more → " + U.str(x, "audio"), "voice");
                    k++;
                    if (id == null) continue;
                    Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", id);
                    Map<String, Object> au = Store.AUDIO.get(id);
                    if (au != null && U.num(au, "duration") > 0) o.put("duration", U.round3(U.num(au, "duration")));
                    l.add(o);
                }
                String bad = VoiceMore.error(l, true);
                if (bad != null) note(where + ".voice_more", label + " → voice_more", "Its voice pieces: " + bad + ": left out."); else if (!l.isEmpty()) b.put("voice_more", l);
            } else if (s.containsKey("voice_more") && s.get("voice_more") != null) note(where + ".voice_more", label + " → voice_more", "voice_more must be a list of {audio, start, offset?, text?}: left out.");
            if (!s.containsKey("sfx")) return;
            if (s.get("sfx") == null) { b.put("sfx", null); return; }
            if (!(s.get("sfx") instanceof List)) { note(where + ".sfx", label + " → sfx", "sfx must be a list of {audio, when, offset?, volume?}: left out."); return; }
            List<Object> l = new ArrayList<>();
            int k = 0;
            for (Map<String, Object> x : U.maps(s.get("sfx"))) {
                String id = audio(U.str(x, "audio"), where + ".sfx[" + k + "].audio", label + " → sfx → " + U.str(x, "audio"), "effect");
                k++;
                if (id == null) continue;
                Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", id); l.add(o);
            }
            String bad = Templates.sfxError(l);
            if (bad != null) note(where + ".sfx", label + " → sfx", "Its sounds: " + bad + ": left out."); else b.put("sfx", l);
        }

        /** Who speaks it: "" (the project's default voice), "same" (the scene before's) or one of the project's voices by name or id. */
        void sceneVoice(Map<String, Object> s, Map<String, Object> b, String where, String label) {
            if (!s.containsKey("voice_pick")) return;
            String vp = s.get("voice_pick") == null ? "" : String.valueOf(s.get("voice_pick")).strip();
            if (vp.isEmpty() || vp.equals("same")) { b.put("voice_pick", vp); return; }
            // the video's own voices, then the project's (the one being read: a project import's isn't in the studio yet)
            List<Map<String, Object>> docVoices = docVoices() != null ? U.maps(docVoices()) : U.maps(reel.get("voices"));
            Map<String, Object> v = java.util.stream.Stream.concat(docVoices.stream(), U.maps(project.get("voices")).stream()).filter(x -> U.str(x, "id").equals(vp) || U.str(x, "name").equalsIgnoreCase(vp)).findFirst().orElse(null);
            if (v == null) note(where + ".voice_pick", label + " → voice_pick", "Neither the video nor its project has a voice called “" + vp + "” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.");
            else if (U.truthy(v, "id")) b.put("voice_pick", U.str(v, "id"));
        }

        /** A picture a scene uses that isn't one of the video's or project's images yet: added to the video's. */
        void want(String libraryId, String kind) { if (Store.IMAGES.containsKey(libraryId) && !linked.contains(libraryId)) toLink.putIfAbsent(libraryId, kind); }

        /** What a scene's Images name: a card (the video's or its project's, or one this document adds, by name or by
         *  the id the document gives it), even before it has its picture; else one of your images (as picture()). */
        String scenePic(String ref, String id, String where) {
            String r = ref.strip(), low = r.toLowerCase(Locale.ROOT);
            if (Store.IMAGES.containsKey(r) && item(r) == null) return r;
            String card = itemId(r);
            if (card == null && docIds.containsKey(low)) card = itemIds.get(docIds.get(low));
            if (card != null) return card;
            return picture(r, id, where);
        }
        static boolean sameEl(List<Map<String, Object>> list, Map<String, Object> e) {
            for (Map<String, Object> x : list) if (U.str(x, "element").equals(U.str(e, "element")) && U.str(x, "image").equals(U.str(e, "image"))) return true;
            return false;
        }
        /** The Catalog videos and ready elements the owner chose to add: onto the video before its scenes use them. */
        void linkOthers() {
            for (String v : new ArrayList<>(vidsToAdd)) {
                vidsToAdd.remove(v); vidsAdded.add(v);
                summary.merge("videos_added", 1L, (a, b) -> ((Number) a).longValue() + 1);
                String nm = U.str(Store.VIDEOS.get(v), "name");
                if (apply) call("POST", U.obj("video", v, "name", nm.isEmpty() ? "Video" : nm.length() > 60 ? U.head(nm, 60) : nm), "reels", rid, "videos");
            }
            if (elsToAdd.isEmpty()) return;
            summary.merge("elements_added", (long) elsToAdd.size(), (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
            if (apply) {
                Map<String, Object> now = Store.REELS.getOrDefault(rid, reel);
                List<Object> all = new ArrayList<>(U.list(now.get("elements")));
                all.addAll(elsToAdd);
                call("POST", U.obj("elements", all), "reels", rid);
            }
            elsAdded.addAll(elsToAdd); elsToAdd.clear();
        }
        void linkImages() {
            for (var e : new ArrayList<>(toLink.entrySet())) {
                toLink.remove(e.getKey());
                if (linked.contains(e.getKey())) continue;
                linked.add(e.getKey());
                summary.merge("images_added", 1L, (a, b) -> ((Number) a).longValue() + 1);
                if (!apply) continue;
                Map<String, Object> img = Store.IMAGES.get(e.getKey());
                String name = img == null ? e.getKey() : U.str(img, "name");
                Map<String, Object> got = answer(call("POST", U.obj("kind", e.getValue(), "name", name.length() > 60 ? U.head(name, 60) : name, "notes", ""), "reels", rid, "images"));
                if (got != null) call("POST", U.obj("from_image", e.getKey()), "reels", rid, "images", U.str(got, "id"), "image");
            }
        }

        /** One of the video's or project's images by name or id, or null. */
        String itemId(String ref) {
            String r = ref.strip();
            if (item(r) != null) return r;
            return itemIds.get(r.toLowerCase(Locale.ROOT));
        }

        /** A picture from your images (Catalog → Images) by id or name (or a video's or project's image by name); the
         *  library id, "none" (keep it without a picture), "skip-item" (leave it out), or null (nothing to use). */
        String picture(String ref, String id, String where) {
            String r = ref.strip();
            if (Store.IMAGES.containsKey(r)) return r;
            List<String> exact = new ArrayList<>(), near = new ArrayList<>();
            for (var e : Store.IMAGES.entrySet()) {
                String n = U.str(e.getValue(), "name");
                if (n.equals(r)) exact.add(e.getKey());
                else if (n.equalsIgnoreCase(r) || sameSlug(n, r)) near.add(e.getKey());
            }
            if (exact.size() == 1) return exact.get(0);
            if (exact.isEmpty() && near.size() == 1) return near.get(0);
            String item = itemId(r);   // a video's or project's image by name: its picture
            if (item != null) { Map<String, Object> x = item(item); if (x != null && U.truthy(x, "library")) return U.str(x, "library"); }   // (a "new:" one is a project image still to be made)
            List<String> cands = new ArrayList<>(exact.isEmpty() ? near : exact);
            if (cands.isEmpty()) for (var e : Store.IMAGES.entrySet()) {   // the start of the name, or a word of it
                String n = slug(U.str(e.getValue(), "name")), s = slug(r);
                if (!s.isEmpty() && (n.startsWith(s) || s.startsWith(n) && n.length() >= 3 || n.contains(s) && s.length() >= 4)) cands.add(e.getKey());
                if (cands.size() >= 4) break;
            }
            List<String> opts = new ArrayList<>();
            for (String c : cands.subList(0, Math.min(4, cands.size()))) { opts.add(c); opts.add("Use “" + U.str(Store.IMAGES.get(c), "name") + "”"); }
            boolean isItem = id.matches("images\\[\\d+]\\.picture");
            opts.add(isItem ? "none" : "skip");
            opts.add(isItem ? "Add it without a picture (pick or make one later)" : "Leave it out");
            if (isItem) { opts.add("skip-item"); opts.add("Leave this image out"); }
            String dflt = exact.size() > 1 ? cands.get(0) : isItem ? "none" : "skip";
            String c = issue(id, where, exact.size() > 1 ? "Several of your images are called “" + r + "”: the first is used unless you pick another."
                    : "There's no picture “" + r + "” in your images (Catalog → Images).", dflt, opts.toArray(new String[0]));
            return c.equals("skip") ? null : c;
        }

        /** Your audio by id or name; null (with an issue) when there's none. */
        String audio(String ref, String id, String where, String kind) {
            String r = ref.strip();
            if (Store.AUDIO.containsKey(r)) return r;
            List<String> hits = new ArrayList<>();
            for (var e : Store.AUDIO.entrySet()) if (U.str(e.getValue(), "name").equalsIgnoreCase(r) || sameSlug(U.str(e.getValue(), "name"), r)) hits.add(e.getKey());
            if (hits.size() == 1) return hits.get(0);
            List<String> opts = new ArrayList<>();
            if (hits.isEmpty()) for (var e : Store.AUDIO.entrySet()) {
                if (!kind.isEmpty() && !kind.equals(U.str(e.getValue(), "kind").isEmpty() ? "music" : U.str(e.getValue(), "kind"))) continue;
                String n = slug(U.str(e.getValue(), "name"));
                if (!slug(r).isEmpty() && (n.contains(slug(r)) || slug(r).contains(n) && n.length() >= 3)) hits.add(e.getKey());
                if (hits.size() >= 4) break;
            }
            for (String h : hits.subList(0, Math.min(4, hits.size()))) { opts.add(h); opts.add("Use “" + U.str(Store.AUDIO.get(h), "name") + "”"); }
            opts.add("skip"); opts.add("Leave it out");
            String c = issue(id, where, hits.size() > 1 && Store.AUDIO.values().stream().filter(x -> U.str(x, "name").equalsIgnoreCase(r)).count() > 1
                    ? "Several of your sounds are called “" + r + "”: pick one." : "There's no sound “" + r + "” in your audio (Catalog → Audios).", "skip", opts.toArray(new String[0]));
            return c.equals("skip") ? null : c;
        }
    }

    // ------------------------------------------------------------ a whole new video (New video → Import from JSON)

    /** POST /reels/import {project_id, doc, apply?, choices?}: a new video in a project from one video document (the
     *  video format), checked against that project first (every problem an issue with a fix), then made with its
     *  scenes. {stage: "script"} in the document parks it as a script. */
    static Api.Resp videoRoute(Api.Req q) {
        if (!q.is("POST", "reels", "import")) return null;
        Map<String, Object> body = q.body();
        Map<String, Object> project = Store.PROJECTS.get(U.str(body, "project_id"));
        if (project == null) return Api.Resp.err(400, "Pick the project it goes in (project_id).");
        Pasted pasted = pasted(body.get("doc"));
        if (pasted.error() != null) return pasted.error();
        Map<String, Object> vd = pasted.doc();
        if (ProjectImport.FORMAT.equals(vd.get("format"))) return Api.Resp.err(400, "That's a whole project, not a video: use New project → Import from JSON.");
        Map<String, Object> choices = U.map(body.get("choices"));
        String pid = U.str(project, "id");
        if (!Boolean.TRUE.equals(body.get("apply"))) {   // check it in a stand-in video of this project that's never kept
            Map<String, Object> stub = U.obj("id", "new-video", "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", pid);
            Run r = new Run(stub, vd, choices, false, "append", false);
            r.go();
            Map<String, Object> sum = new LinkedHashMap<>(r.summary);
            sum.put("video", U.truthy(vd, "title") ? U.str(vd, "title") : "Untitled video");
            return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", sum, "issues", r.issues));
        }
        try {
            String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= Api.MAX_TITLE ? U.str(vd, "title").strip() : "Untitled video";
            String stage = "script".equals(vd.get("stage")) ? "script" : "making";
            Api.Resp nr = Api.call("POST", U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), "reels");
            if (nr == null || nr.status() != 200) return nr == null ? Api.Resp.err(500, "The video couldn't be made.") : nr;
            Map<String, Object> reel = Store.REELS.get(U.str(U.map(nr.body()), "id"));
            Run r = new Run(reel, vd, choices, true, "append", false);
            r.go();
            List<Object> left = new ArrayList<>();
            for (Object o : r.issues) if (U.str(U.map(o), "id").startsWith("apply:")) left.add(o);
            return Api.Resp.ok(U.obj("ok", true, "applied", true, "summary", r.summary, "issues", left, "reel", Model.reelOut(reel)));
        } catch (IOException e) { return Api.Resp.err(500, "The video couldn't be made: " + e.getMessage()); }
    }
}
