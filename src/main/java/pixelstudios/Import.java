package pixelstudios;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
            "background_music", "audio", "images", "videos", "scenes");
    static final List<String> SETUP = new ArrayList<>(Scenes.VIDEO_KEYS);
    static { SETUP.add("sound"); }
    static final List<String> SCENE = new ArrayList<>(List.of("id", "name", "prompt", "description", "template", "overrides", "template_settings",
            "image_refs", "images", "bg", "edit", "crop", "brand", "voice_pick", "cast", "sfx"));
    static { SCENE.addAll(Scenes.SCENE_KEYS); }
    /** Other names a scene's fields may come under (an agent's script, the editor's words). */
    static final Map<String, String> SCENE_ALIASES = Map.of("visual", "prompt", "idea", "prompt", "note", "description", "in_scene", "image_refs",
            "pictures", "images", "story_refs", "image_refs");

    static Api.Resp route(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.equals(List.of("export")) && q.method().equals("GET")) return Api.Resp.ok(export(reel));
        if (!sub.equals(List.of("import")) || !q.method().equals("POST")) return null;
        Map<String, Object> body = q.body();
        Object doc = body.get("doc");
        if (doc instanceof String s) {   // the text as pasted
            if (s.length() > MAX_CHARS) return Api.Resp.err(400, "That's too long to be a video (over 2 MB).");
            try { doc = Json.parse(s); } catch (RuntimeException e) { return Api.Resp.err(400, "That isn't JSON: " + e.getMessage()); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return Api.Resp.err(400, "doc must be a JSON object: a video (see the format: /video-format.json)");
        String mode = U.truthy(body, "mode") ? U.str(body, "mode") : "update";
        if (!List.of("update", "append").contains(mode)) return Api.Resp.err(400, "mode must be update or append");
        Run run = new Run(reel, U.map(dm), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply")), mode, Boolean.TRUE.equals(body.get("remove_extra")));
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
        for (String k : List.of("captions", "crop", "brand")) if (reel.get(k) != null) d.put(k, reel.get(k));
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
            if (U.truthy(x, "library") && Store.IMAGES.containsKey(U.str(x, "library"))) o.put("picture", imageRef(U.str(x, "library")));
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
                    for (String part : List.of("characters", "things")) if (pics.get(part) != null) { List<Object> l = new ArrayList<>(); for (Object id : U.list(pics.get(part))) l.add(picRef(reel, String.valueOf(id))); pics.put(part, l); }
                    v = pics;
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

    /** One check (and, with apply, one import) of a document. */
    static final class Run {
        final Map<String, Object> reel, doc, choices;
        final boolean apply, removeExtra;
        final String mode, rid;
        final List<Object> issues = new ArrayList<>();
        final Map<String, Object> summary = new LinkedHashMap<>();
        /** The video's and project's images by name (lower case) → item id ("new:<name>" for one added by this import while checking). */
        final Map<String, String> itemIds = new LinkedHashMap<>();
        /** Catalog images used by scenes that need adding to the video's images: library id → kind. */
        final Map<String, String> toLink = new LinkedHashMap<>();
        final Set<String> linked = new HashSet<>();
        /** An id the document gives one of its cards (lower case) → that card's name (lower case). */
        final Map<String, String> docIds = new LinkedHashMap<>();
        /** The video's and project's video cards by name (lower case) → card id ("new:<name>" for one this import adds, while checking). */
        final Map<String, String> videoCards = new LinkedHashMap<>();

        /** Its project (a stand-in while a new project's import is checked); issue ids and places start with prefix. */
        Map<String, Object> project;
        String prefix = "", wherePrefix = "";

        Run(Map<String, Object> reel, Map<String, Object> doc, Map<String, Object> choices, boolean apply, String mode, boolean removeExtra) {
            this.reel = reel; this.doc = doc; this.choices = choices; this.apply = apply; this.mode = mode; this.removeExtra = removeExtra;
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
            if (Cards.videoCard(reel, r) != null) return r;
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

        /** An issue and the choice made for it: the owner's (choices[id]) when it's one of the offered ones, else the default. */
        String issue(String id, String where, String problem, String dflt, String... opts) {
            List<Object> cs = new ArrayList<>();
            for (int i = 0; i + 1 < opts.length; i += 2) cs.add(U.obj("value", opts[i], "label", opts[i + 1]));
            String chosen = dflt;
            Object want = choices.get(prefix + id);
            if (want != null) for (Object c : cs) if (U.str(U.map(c), "value").equals(String.valueOf(want))) chosen = String.valueOf(want);
            issues.add(U.obj("id", prefix + id, "where", wherePrefix + where, "problem", problem, "choices", cs, "chosen", chosen));
            return chosen;
        }
        void note(String id, String where, String problem) { issue(id, where, problem, "ok"); }

        Api.Resp call(String method, Map<String, Object> body, String... parts) {
            try {
                Api.Resp r = Api.handleLocked(new Api.Req(method, List.of(parts), body == null ? new LinkedHashMap<>() : body, new byte[0], null, ""));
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
            if (doc.containsKey("format") && !FORMAT.equals(doc.get("format")))
                note("format", "format", "It says it's “" + doc.get("format") + "”, not a Pixel Studios video (" + FORMAT + "): it's read as one anyway.");
            if (doc.get("version") instanceof Number n && n.intValue() > VERSION)
                note("version", "version", "It was written for a newer version of the format (" + n + "): parts this studio doesn't know are left out.");
            for (String k : doc.keySet()) if (!TOP.contains(k) && !SETUP.contains(k) && !k.equals("project") && !k.equals("stage"))
                note("unknown:" + k, k, "Not a part of a video, so it's left out (the format lists what a video has).");
            for (Map<String, Object> x : U.maps(reel.get("images"))) itemIds.putIfAbsent(U.str(x, "name").toLowerCase(Locale.ROOT), U.str(x, "id"));
            for (Map<String, Object> x : U.maps(project.get("images"))) itemIds.putIfAbsent(U.str(x, "name").toLowerCase(Locale.ROOT), U.str(x, "id"));
            for (Map<String, Object> x : U.maps(reel.get("images"))) if (U.truthy(x, "library")) linked.add(U.str(x, "library"));
            for (Map<String, Object> x : U.maps(project.get("images"))) if (U.truthy(x, "library")) linked.add(U.str(x, "library"));
            for (Object o : U.list(doc.get("images"))) if (o instanceof Map<?, ?> m && U.truthy(U.map(m), "id") && U.truthy(U.map(m), "name"))
                docIds.put(U.str(U.map(m), "id").strip().toLowerCase(Locale.ROOT), U.str(U.map(m), "name").strip().toLowerCase(Locale.ROOT));
            for (Object o : U.list(doc.get("videos"))) if (o instanceof Map<?, ?> m && U.truthy(U.map(m), "id") && U.truthy(U.map(m), "name"))
                docIds.put(U.str(U.map(m), "id").strip().toLowerCase(Locale.ROOT), U.str(U.map(m), "name").strip().toLowerCase(Locale.ROOT));
            readVideoCards();
            video();
            readVideoCards();
            images();
            scenes();
        }

        // ---- the video's own settings: one request with every part that passed its check
        void video() {
            Map<String, Object> b = new LinkedHashMap<>();
            List<String> changed = new ArrayList<>();
            if (doc.containsKey("title")) {
                Object t = doc.get("title");
                if (!(t instanceof String s) || s.isBlank() || s.length() > 200) note("title", "title", "The title must be text of 1 to 200 characters: the video keeps its own.");
                else { b.put("title", s.strip()); changed.add("title"); }
            }
            if (doc.containsKey("script")) {
                if (doc.get("script") != null && !(doc.get("script") instanceof String)) note("script", "script", "The script must be text: left out.");
                else if (U.str(doc, "script").length() > 100_000) note("script", "script", "The script is over 100,000 characters: left out.");
                else { b.put("script", doc.get("script")); changed.add("script"); }
            }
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
                    String near = nearTemplate(String.valueOf(v));
                    String c = issue("setup.template", "setup → template", bad + ".", near == null ? "skip" : "use:" + near,
                            near == null ? new String[]{"skip", "Leave it out (the project's template)"} : new String[]{"use:" + near, "Use “" + tplName(near) + "”", "skip", "Leave it out (the project's template)"});
                    if (c.startsWith("use:")) { b.put("template", c.substring(4)); changed.add("template"); }
                    continue;
                }
                if (bad != null) { note("setup." + k, "setup → " + k, bad + ": left out."); continue; }
                b.put(k, v);
                changed.add(k);
            }
            if (doc.containsKey("templates")) {
                List<Object> ids = new ArrayList<>();
                if (doc.get("templates") != null && !(doc.get("templates") instanceof List)) note("templates", "templates", "templates must be a list of template names: left out.");
                else {
                    int i = 0;
                    for (Object o : U.list(doc.get("templates"))) {
                        String id = Templates.resolve(o);
                        if (id == null) {
                            String near = nearTemplate(String.valueOf(o));
                            String c = issue("templates[" + i + "]", "templates → " + o, "No template called “" + o + "”.", near == null ? "skip" : "use:" + near,
                                    near == null ? new String[]{"skip", "Leave it out"} : new String[]{"use:" + near, "Use “" + tplName(near) + "”", "skip", "Leave it out"});
                            if (c.startsWith("use:")) id = c.substring(4);
                        }
                        if (id != null && !ids.contains(id)) ids.add(id);
                        i++;
                    }
                    b.put("templates", ids);
                    changed.add("templates");
                }
            }
            if (doc.containsKey("videos")) {   // Components → Videos: from Catalog → Videos, by name or id
                List<Object> ids = new ArrayList<>();
                if (doc.get("videos") != null && !(doc.get("videos") instanceof List)) note("videos", "videos", "videos must be a list of names from Catalog → Videos: left out.");
                else {
                    int i = 0;
                    for (Object o : U.list(doc.get("videos"))) {
                        if (o instanceof Map<?, ?> m) {   // a card: {name, notes?, video?: a Catalog video's name or id}
                            Map<String, Object> x = U.map(m), card = U.obj("name", U.str(x, "name"), "notes", U.str(x, "notes"), "video", "");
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
                            if (!U.truthy(card, "name")) card.put("name", U.str(Store.VIDEOS.get(U.str(card, "video")), "name"));
                            if (U.truthy(card, "name")) ids.add(card); else note("videos[" + i + "]", "videos", "A video card needs a name: left out.");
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
            }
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
            if (doc.containsKey("background_music")) {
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
            if (doc.containsKey("audio")) {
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
            summary.put("settings", changed);
            if (apply && !b.isEmpty()) call("POST", b, "reels", rid);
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
                String name = U.str(x, "name").strip();
                if (name.isEmpty()) { note(where, where, "An image needs a name: left out."); continue; }
                if (name.length() > 60) { note(where + ".name", where + " → " + name, "Names are at most 60 characters: cut to 60."); name = name.substring(0, 60); }
                String kind = U.str(x, "kind").toLowerCase(Locale.ROOT);
                if (!Story.KINDS.contains(kind)) {
                    if (!kind.isEmpty()) note(where + ".kind", name, "Its kind “" + kind + "” isn't character, place or thing: it's a thing (change it in its card).");
                    kind = kind.isEmpty() ? "character" : "thing";
                }
                String notes = U.str(x, "notes");
                if (notes.length() > 1000) { note(where + ".notes", name, "Its notes are over 1,000 characters: cut to 1,000."); notes = notes.substring(0, 1000); }
                String pic = null;
                if (U.truthy(x, "picture")) pic = picture(String.valueOf(x.get("picture")), where + ".picture", name);
                if (pic != null && pic.equals("skip-item")) continue;
                Map<String, Object> existing = null;
                for (Map<String, Object> y : U.maps(reel.get("images"))) if (U.str(y, "name").equalsIgnoreCase(name)) existing = y;
                if (existing == null && U.list(reel.get("images")).size() + added >= Story.MAX) { note(where, name, "A video has at most " + Story.MAX + " images: left out."); continue; }
                if (existing != null) updated++; else added++;
                if (!apply) {
                    itemIds.putIfAbsent(name.toLowerCase(Locale.ROOT), existing != null ? U.str(existing, "id") : "new:" + name);
                    if (pic != null && !pic.equals("none")) linked.add(pic);
                    String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
                    if (bad != null) note(where + ".gen", name, bad + ": kept without it.");
                    continue;
                }
                Map<String, Object> body = U.obj("kind", kind, "name", name, "notes", notes);
                if (existing != null) body.put("id", U.str(existing, "id"));
                if (x.containsKey("gen")) {   // got from a prompt at Compile (Generate)
                    String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
                    if (bad != null) note(where + ".gen", name, bad + ": kept without it.");
                    else body.put("gen", x.get("gen"));
                }
                Map<String, Object> got = answer(call("POST", body, "reels", rid, "images"));
                if (got == null) continue;
                String sid = U.str(got, "id");
                itemIds.put(name.toLowerCase(Locale.ROOT), sid);
                if (pic != null && !pic.equals("none") && (existing == null || !pic.equals(U.str(existing, "library")))) {
                    call("POST", U.obj("from_image", pic), "reels", rid, "images", sid, "image");
                    linked.add(pic);
                }
            }
            summary.put("images_added", (long) added);
            summary.put("images_updated", (long) updated);
        }

        // ---- the scenes
        void scenes() {
            if (doc.get("scenes") == null) { summary.put("scenes_new", 0L); summary.put("scenes_updated", 0L); return; }
            if (!(doc.get("scenes") instanceof List)) { note("scenes", "scenes", "scenes must be a list: left out."); return; }
            List<Object> list = new ArrayList<>(U.list(doc.get("scenes")));
            if (list.size() > MAX_SCENES) { note("scenes.max", "scenes", "A video has at most " + MAX_SCENES + " scenes here: the ones after the " + MAX_SCENES + "th are left out."); list = list.subList(0, MAX_SCENES); }
            List<Map<String, Object>> have = new ArrayList<>(U.maps(reel.get("clips")));
            Set<String> haveIds = new HashSet<>(), named = new HashSet<>();
            for (Map<String, Object> c : have) haveIds.add(U.str(c, "id"));
            for (Object o : list) if (o instanceof Map<?, ?> m && haveIds.contains(String.valueOf(m.get("id")))) named.add(String.valueOf(m.get("id")));
            List<Map<String, Object>> pool = new ArrayList<>();   // the video's scenes no scene of the document names, in order
            if (mode.equals("update")) for (Map<String, Object> c : have) if (!named.contains(U.str(c, "id"))) pool.add(c);
            List<String> order = new ArrayList<>();
            int fresh = 0, updated = 0;
            for (int i = 0; i < list.size(); i++) {
                String where = "scenes[" + i + "]", label = "scene " + (i + 1);
                Object o = list.get(i);
                Map<String, Object> s = o instanceof String str ? U.obj("prompt", str) : o instanceof Map<?, ?> m ? new LinkedHashMap<>(U.map(m)) : null;
                if (s == null) { note(where, label, "A scene must be an object (or the idea as text): left out."); continue; }
                for (var a : SCENE_ALIASES.entrySet()) if (s.containsKey(a.getKey()) && !s.containsKey(a.getValue())) s.put(a.getValue(), s.remove(a.getKey()));
                Map<String, Object> target = null;
                if (mode.equals("update")) {
                    String id = U.str(s, "id");
                    if (!id.isEmpty() && haveIds.contains(id)) target = have.stream().filter(c -> U.str(c, "id").equals(id)).findFirst().orElse(null);
                    else {
                        if (!id.isEmpty()) note(where + ".id", label, "No scene “" + id + "” in this video: it's put in the next scene in order (or added).");
                        if (!pool.isEmpty()) target = pool.remove(0);
                    }
                } else if (U.truthy(s, "id")) s.remove("id");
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
                if (apply) { linkImages(); if (!body.isEmpty()) call("POST", body, "reels", rid, "clips", cid); }
            }
            if (!apply) linkImages();
            List<String> extra = new ArrayList<>();
            if (mode.equals("update")) for (Map<String, Object> c : pool) extra.add(U.str(c, "id"));
            summary.put("scenes_new", (long) fresh);
            summary.put("scenes_updated", (long) updated);
            summary.put(removeExtra ? "scenes_removed" : "scenes_kept", (long) extra.size());
            if (!apply) return;
            if (removeExtra) for (String id : extra) call("DELETE", null, "reels", rid, "clips", id);
            if (mode.equals("update")) {   // the document's order first, then the video's scenes it didn't have
                List<String> o = new ArrayList<>(order);
                if (!removeExtra) o.addAll(extra);
                for (Map<String, Object> c : U.maps(reel.get("clips"))) if (!o.contains(U.str(c, "id"))) o.add(U.str(c, "id"));
                o.removeIf(id -> U.maps(reel.get("clips")).stream().noneMatch(c -> U.str(c, "id").equals(id)));
                call("POST", U.obj("clip_ids", new ArrayList<Object>(o)), "reels", rid, "order");
            }
        }

        /** A scene's fields, each checked on its own: a bad one becomes an issue and is left out. */
        Map<String, Object> sceneBody(Map<String, Object> s, String where, String label, Map<String, Object> target) {
            Map<String, Object> b = new LinkedHashMap<>();
            for (String k : s.keySet()) if (!SCENE.contains(k) && !List.of("characters", "places", "things").contains(k))
                note(where + "." + k, label + " → " + k, "Not a part of a scene, so it's left out.");
            if (s.containsKey("name")) {
                String n = U.str(s, "name").strip();
                if (n.length() > 60) note(where + ".name", label, "A scene's name is at most 60 characters: cut to 60.");
                b.put("name", n.length() > 60 ? n.substring(0, 60) : n);
            }
            for (String[] t : new String[][]{{"prompt", "2000"}, {"description", "500"}}) if (s.containsKey(t[0])) {
                Object v = s.get(t[0]);
                int max = Integer.parseInt(t[1]);
                if (v != null && !(v instanceof String)) { note(where + "." + t[0], label + " → " + t[0], t[0] + " must be text: left out."); continue; }
                String str = v == null ? "" : (String) v;
                if (str.length() > max) { note(where + "." + t[0], label + " → " + t[0], "Over " + max + " characters: cut to " + max + "."); str = str.substring(0, max); }
                b.put(t[0], str);
            }
            for (String k : Scenes.SCENE_KEYS) if (s.containsKey(k)) {
                String bad = s.get(k) == null ? null : Scenes.sceneError(U.obj(k, s.get(k)));
                if (bad != null) note(where + "." + k, label + " → " + k, bad + ": left out.");
                else b.put(k, s.get(k));
            }
            if (s.containsKey("template")) {
                Object v = s.get("template");
                if (v != null && !"".equals(v) && Templates.resolve(v) == null) {
                    String near = nearTemplate(String.valueOf(v));
                    String c = issue(where + ".template", label + " → template", "No template called “" + v + "”.", near == null ? "skip" : "use:" + near,
                            near == null ? new String[]{"skip", "Leave it out (the video's template)"} : new String[]{"use:" + near, "Use “" + tplName(near) + "”", "skip", "Leave it out (the video's template)"});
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
                Map<String, Object> probe = new LinkedHashMap<>(b);
                probe.put("template_settings", s.get("template_settings"));
                String bad = Templates.tweaksError(reel, target == null ? new LinkedHashMap<>() : target, probe);
                if (bad != null) note(where + ".template_settings", label + " → template_settings", bad + ": left out.");
                else b.put("template_settings", s.get("template_settings"));
            }
            // who and what is in it: the video's or project's images by name (or names listed as characters, places, things)
            if (s.containsKey("image_refs") || s.containsKey("characters") || s.containsKey("places") || s.containsKey("things") && !(s.get("things") instanceof Map)) {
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
                        if (c.equals("add")) {
                            if (apply) {
                                Map<String, Object> got = answer(call("POST", U.obj("kind", w[1], "name", w[0].length() > 60 ? w[0].substring(0, 60) : w[0], "notes", ""), "reels", rid, "images"));
                                if (got != null) { id = U.str(got, "id"); itemIds.put(w[0].toLowerCase(Locale.ROOT), id); }
                            } else { id = "new:" + w[0]; itemIds.put(w[0].toLowerCase(Locale.ROOT), id); }
                        }
                    }
                    if (id != null && !refs.contains(id)) refs.add(id);
                    j++;
                }
                if (apply) b.put("image_refs", refs);
            }
            // its own pictures: your images (by name or id, or a video's or project's image by name)
            if (s.get("images") != null || s.containsKey("images")) {
                Object v = s.get("images");
                if (v == null) b.put("images", new LinkedHashMap<>());
                else if (!(v instanceof Map)) note(where + ".images", label + " → images", "images must be {place, characters, things, thing_sizes}: left out.");
                else {
                    Map<String, Object> m = U.map(v), out = new LinkedHashMap<>();
                    for (String k : m.keySet()) if (!List.of("place", "characters", "things", "thing_sizes", "morphs", "layers").contains(k)) note(where + ".images." + k, label + " → images → " + k, "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers): left out.");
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
                    if (U.truthy(m, "place")) { String p = scenePic(String.valueOf(m.get("place")), where + ".images.place", label + " → place"); if (p != null && !p.equals("none") && !p.equals("skip-item")) { out.put("place", p); want(p, "place"); } }
                    for (String[] part : new String[][]{{"characters", String.valueOf(Templates.MAX_CHARS), "character"}, {"things", String.valueOf(Templates.MAX_THINGS), "thing"}}) {
                        if (m.get(part[0]) == null) continue;
                        List<Object> ids = new ArrayList<>();
                        int k = 0;
                        for (Object r : m.get(part[0]) instanceof List<?> l ? l : List.of(m.get(part[0]))) {
                            String p = scenePic(String.valueOf(r), where + ".images." + part[0] + "[" + k + "]", label + " → " + r);
                            k++;
                            if (p == null || p.equals("none") || p.equals("skip-item")) continue;
                            if (ids.size() >= Integer.parseInt(part[1])) { note(where + ".images." + part[0] + ".max", label + " → " + part[0], "A scene has at most " + part[1] + " " + part[0] + ": the ones after are left out."); break; }
                            ids.add(p);
                            want(p, part[2]);
                        }
                        out.put(part[0], ids);
                    }
                    if (m.get("thing_sizes") != null) {
                        List<Object> sz = new ArrayList<>();
                        for (Object o : U.list(m.get("thing_sizes"))) sz.add(o instanceof Number n ? Math.max(50, Math.min(200, n.doubleValue())) : 100.0);
                        if (sz.size() > 10) sz = sz.subList(0, 10);
                        if (!sz.equals(U.list(m.get("thing_sizes")))) note(where + ".images.thing_sizes", label + " → thing_sizes", "Thing sizes are 50 to 200 (%), at most 10: changed to fit.");
                        out.put("thing_sizes", sz);
                    }
                    Map<String, Object> chk = new LinkedHashMap<>(out);   // a card this import adds isn't there yet while checking
                    if (U.str(chk, "place").startsWith("new:")) chk.remove("place");
                    for (String k : List.of("characters", "things")) if (chk.get(k) != null) chk.put(k, new ArrayList<>(U.list(chk.get(k)).stream().filter(o -> !String.valueOf(o).startsWith("new:")).toList()));
                    String bad = Templates.picturesError(chk, reel);
                    if (bad != null) note(where + ".images.check", label + " → images", "Images: " + bad + ": left out.");
                    else b.put("images", out);
                }
            }
            if (s.containsKey("bg")) {   // its background besides the place: a video (by name or id from Catalog → Videos), start, motion
                Object v = s.get("bg");
                if (v == null) b.put("bg", new LinkedHashMap<>());
                else if (!(v instanceof Map)) note(where + ".bg", label + " → bg", "bg must be {video, start, motion}: left out.");
                else {
                    Map<String, Object> m = new LinkedHashMap<>(U.map(v));
                    String card = U.truthy(m, "video") ? videoCardId(String.valueOf(m.get("video"))) : null;
                    if (card != null) m.put("video", card);   // a video card: the document's, the video's or its project's
                    else if (U.truthy(m, "video")) {
                        String id = videoId(m.get("video"));
                        if (id == null) { note(where + ".bg.video", label + " → bg → video", "No video called “" + m.get("video") + "” in Catalog → Videos: the background stays a picture."); m.remove("video"); m.remove("start"); }
                        else m.put("video", id);
                    }
                    Map<String, Object> chk = new LinkedHashMap<>(m);
                    if (U.str(chk, "video").startsWith("new:")) chk.remove("video");
                    String bad = Videos.bgError(chk, reel);
                    if (bad != null) note(where + ".bg", label + " → bg", "BG: " + bad + ": left out.");
                    else b.put("bg", Videos.cleanBg(m));
                }
            }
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
            if (s.containsKey("cast")) {   // its own cast (its template pop-up → Cast), instead of its template's; null = the template's
                if (s.get("cast") == null) b.put("cast", null);
                else { String bad = Templates.castError(s.get("cast")); if (bad != null) note(where + ".cast", label + " → cast", "Its cast: " + bad + ": left out."); else b.put("cast", s.get("cast")); }
            }
            if (s.containsKey("sfx")) {   // its own sound effects, pinned to moments (sounds by name or id); null = the template's
                if (s.get("sfx") == null) b.put("sfx", null);
                else if (!(s.get("sfx") instanceof List)) note(where + ".sfx", label + " → sfx", "sfx must be a list of {audio, when, offset?, volume?}: left out.");
                else {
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
            }
            if (s.containsKey("voice_pick")) {   // who speaks it: "" (the project's default voice), "same" (the scene before's) or one of the project's voices by name or id
                String vp = s.get("voice_pick") == null ? "" : String.valueOf(s.get("voice_pick")).strip();
                if (vp.isEmpty() || vp.equals("same")) b.put("voice_pick", vp);
                else {
                    Map<String, Object> v = U.maps(project.get("voices")).stream().filter(x -> U.str(x, "id").equals(vp) || U.str(x, "name").equalsIgnoreCase(vp)).findFirst().orElse(null);
                    if (v == null) note(where + ".voice_pick", label + " → voice_pick", "The project has no voice called “" + vp + "” (its page → Default settings → Voice → Voices of this project): it speaks with the default voice.");
                    else if (U.truthy(v, "id")) b.put("voice_pick", U.str(v, "id"));
                }
            }
            return b;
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
        void linkImages() {
            for (var e : new ArrayList<>(toLink.entrySet())) {
                toLink.remove(e.getKey());
                if (linked.contains(e.getKey())) continue;
                linked.add(e.getKey());
                summary.merge("images_added", 1L, (a, b) -> ((Number) a).longValue() + 1);
                if (!apply) continue;
                Map<String, Object> img = Store.IMAGES.get(e.getKey());
                String name = img == null ? e.getKey() : U.str(img, "name");
                Map<String, Object> got = answer(call("POST", U.obj("kind", e.getValue(), "name", name.length() > 60 ? name.substring(0, 60) : name, "notes", ""), "reels", rid, "images"));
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
                else if (n.equalsIgnoreCase(r) || slug(n).equals(slug(r))) near.add(e.getKey());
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
            for (var e : Store.AUDIO.entrySet()) if (U.str(e.getValue(), "name").equalsIgnoreCase(r) || slug(U.str(e.getValue(), "name")).equals(slug(r))) hits.add(e.getKey());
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

        static String slug(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", ""); }
        /** The template whose name is nearest: the same letters, one name starting with the other, or a couple of letters
         *  off (a typo); null when none is close. */
        static String nearTemplate(String name) {
            String s = slug(name), best = null;
            if (s.isEmpty()) return null;
            int bestD = 3;
            for (Object o : Templates.allTemplates()) {
                Map<String, Object> t = U.map(o);
                String n = slug(U.str(t, "name"));
                if (n.equals(s) || n.startsWith(s) || s.startsWith(n)) return U.str(t, "id");
                int d = distance(n, s);
                if (d < bestD && d <= Math.max(1, Math.min(n.length(), s.length()) / 4)) { bestD = d; best = U.str(t, "id"); }
            }
            return best;
        }
        /** How many letters to change, add or take away to turn a into b. */
        static int distance(String a, String b) {
            int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
            for (int j = 0; j <= b.length(); j++) prev[j] = j;
            for (int i = 1; i <= a.length(); i++) {
                cur[0] = i;
                for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                int[] t = prev; prev = cur; cur = t;
            }
            return prev[b.length()];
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
        Object doc = body.get("doc");
        if (doc instanceof String str) {
            if (str.length() > MAX_CHARS) return Api.Resp.err(400, "That's too long to be a video (over 2 MB).");
            try { doc = Json.parse(str); } catch (RuntimeException e) { return Api.Resp.err(400, "That isn't JSON: " + e.getMessage()); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return Api.Resp.err(400, "doc must be a JSON object: a video (see the format: /video-format.json)");
        Map<String, Object> vd = U.map(dm);
        if (PROJECT_FORMAT.equals(vd.get("format"))) return Api.Resp.err(400, "That's a whole project, not a video: use New project → Import from JSON.");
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
            String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= 200 ? U.str(vd, "title").strip() : "Untitled video";
            String stage = "script".equals(vd.get("stage")) ? "script" : "making";
            Api.Resp nr = Api.handleLocked(new Api.Req("POST", List.of("reels"), U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), new byte[0], null, ""));
            if (nr == null || nr.status() != 200) return nr == null ? Api.Resp.err(500, "The video couldn't be made.") : nr;
            Map<String, Object> reel = Store.REELS.get(U.str(U.map(nr.body()), "id"));
            Run r = new Run(reel, vd, choices, true, "append", false);
            r.go();
            List<Object> left = new ArrayList<>();
            for (Object o : r.issues) if (U.str(U.map(o), "id").startsWith("apply:")) left.add(o);
            return Api.Resp.ok(U.obj("ok", true, "applied", true, "summary", r.summary, "issues", left, "reel", Model.reelOut(reel)));
        } catch (IOException e) { return Api.Resp.err(500, "The video couldn't be made: " + e.getMessage()); }
    }

    // ------------------------------------------------------------ a whole new project (New project → Import from JSON)

    static final String PROJECT_FORMAT = "pixel-studios-project";
    static final List<String> PROJECT_TOP = List.of("format", "version", "exported", "project", "images", "videos");

    /** POST /projects/import {doc, apply?, choices?}: a new project from one document ({project: its settings, images: its
     *  common characters, places and things, videos: [a video each, in the video format]}), checked the same way as a
     *  video (every problem an issue with a fix), then made: the project, its images, and each video with its scenes. */
    static Api.Resp projectRoute(Api.Req q) {
        if (!q.is("POST", "projects", "import")) return null;
        Map<String, Object> body = q.body();
        Object doc = body.get("doc");
        if (doc instanceof String str) {
            if (str.length() > MAX_CHARS * 4) return Api.Resp.err(400, "That's too long to be a project (over 8 MB).");
            try { doc = Json.parse(str); } catch (RuntimeException e) { return Api.Resp.err(400, "That isn't JSON: " + e.getMessage()); }
        }
        if (!(doc instanceof Map<?, ?> dm)) return Api.Resp.err(400, "doc must be a JSON object: a project (see the format: /project-format.json)");
        try { return new ProjectRun(U.map(dm), U.map(body.get("choices")), Boolean.TRUE.equals(body.get("apply"))).go(); }
        catch (IOException e) { return Api.Resp.err(500, "The project couldn't be made: " + e.getMessage()); }
    }

    static final class ProjectRun {
        final Map<String, Object> doc, choices;
        final boolean apply;
        final List<Object> issues = new ArrayList<>();
        final Map<String, Object> summary = new LinkedHashMap<>();
        ProjectRun(Map<String, Object> doc, Map<String, Object> choices, boolean apply) { this.doc = doc; this.choices = choices; this.apply = apply; }

        String issue(String id, String where, String problem, String dflt, String... opts) {
            List<Object> cs = new ArrayList<>();
            for (int i = 0; i + 1 < opts.length; i += 2) cs.add(U.obj("value", opts[i], "label", opts[i + 1]));
            String chosen = dflt;
            Object want = choices.get(id);
            if (want != null) for (Object c : cs) if (U.str(U.map(c), "value").equals(String.valueOf(want))) chosen = String.valueOf(want);
            issues.add(U.obj("id", id, "where", where, "problem", problem, "choices", cs, "chosen", chosen));
            return chosen;
        }
        void note(String id, String where, String problem) { issue(id, where, problem, "ok"); }

        Api.Resp go() throws IOException {
            if (doc.containsKey("format") && !PROJECT_FORMAT.equals(doc.get("format"))) {
                if ("pixel-studios-video".equals(doc.get("format"))) return Api.Resp.err(400, "That's one video, not a project: import it in a video's editor (⤓ Import), or put it in a project's videos list.");
                note("format", "format", "It says it's “" + doc.get("format") + "”, not a Pixel Studios project (" + PROJECT_FORMAT + "): it's read as one anyway.");
            }
            for (String k : doc.keySet()) if (!PROJECT_TOP.contains(k)) note("unknown:" + k, k, "Not a part of a project (project, images, videos), so it's left out.");
            Map<String, Object> pin = doc.get("project") instanceof Map<?, ?> m ? U.map(m) : null;
            if (pin == null) return Api.Resp.err(400, "A project needs its settings in \"project\": {name, site, …} (see the format: /project-format.json).");
            instructions.clear();
            Map<String, Object> pb = projectBody(pin);
            if (pb == null) return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues, "blocked", "The project needs a name and a site."));
            // its common images, checked the way a video's are (a stand-in video that's never kept)
            Map<String, Object> stub = U.obj("id", "new-video", "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", "");
            Map<String, Object> standIn = new LinkedHashMap<>(pb);
            standIn.put("images", new ArrayList<Object>());
            List<Map<String, Object>> images = new ArrayList<>();   // {name, kind, notes, picture (library id or null)}
            if (doc.get("images") != null && !(doc.get("images") instanceof List)) note("images", "images", "images must be a list of {name, kind, notes, picture}: left out.");
            else {
                Run r = new Run(stub, U.obj("images", doc.get("images")), choices, false, "update", false);
                r.project = new LinkedHashMap<>();
                r.prefix = "project.";
                r.wherePrefix = "project → ";
                int i = 0;
                for (Object o : U.list(doc.get("images"))) {
                    String where = "images[" + i + "]";
                    i++;
                    Map<String, Object> x = o instanceof String str ? U.obj("name", str) : o instanceof Map<?, ?> mm ? U.map(mm) : null;
                    if (x == null || U.str(x, "name").isBlank()) { note("project." + where, "project → " + where, "An image needs a name: left out."); continue; }
                    String name = U.str(x, "name").strip();
                    if (name.length() > 60) name = name.substring(0, 60);
                    String kind = Story.KINDS.contains(U.str(x, "kind")) ? U.str(x, "kind") : "character";
                    if (U.truthy(x, "kind") && !Story.KINDS.contains(U.str(x, "kind"))) { note("project." + where + ".kind", "project → " + name, "Its kind isn't character, place or thing: it's a thing."); kind = "thing"; }
                    String notes = U.str(x, "notes");
                    if (notes.length() > 1000) notes = notes.substring(0, 1000);
                    String pic = U.truthy(x, "picture") ? r.picture(String.valueOf(x.get("picture")), where + ".picture", name) : null;
                    if ("skip-item".equals(pic)) continue;
                    Map<String, Object> card = U.obj("name", name, "kind", kind, "notes", notes, "picture", pic == null || pic.equals("none") ? null : pic);
                    if (x.get("gen") != null) {   // got from a prompt at Compile (Generate), as on a video's cards
                        String bad = Generate.specError(x.get("gen"), "image", kind);
                        if (bad != null) note("project." + where + ".gen", "project → " + name, bad + ": kept without it."); else card.put("gen", x.get("gen"));
                    }
                    images.add(card);
                    U.list(standIn.get("images")).add(U.obj("id", "new:" + name, "name", name, "kind", kind, "library", pic == null || pic.equals("none") ? "" : pic));
                }
                issues.addAll(r.issues);
            }
            summary.put("project", U.str(pb, "name"));
            summary.put("images_added", (long) images.size());
            summary.put("instructions", (long) instructions.size());
            summary.put("styles", (long) stylePicks.size());
            // each video, checked against the project-to-be (or, when importing, made in it)
            List<Object> videos = doc.get("videos") instanceof List<?> l ? new ArrayList<>(l) : new ArrayList<>();
            if (doc.get("videos") != null && !(doc.get("videos") instanceof List)) note("videos", "videos", "videos must be a list of videos (each in the video format): left out.");
            if (videos.size() > 200) { note("videos.max", "videos", "At most 200 videos at once: the ones after the 200th are left out."); videos = videos.subList(0, 200); }
            long scenes = 0;
            List<Map<String, Object>> vdocs = new ArrayList<>();
            for (int i = 0; i < videos.size(); i++) {
                if (!(videos.get(i) instanceof Map<?, ?> vm)) { note("videos[" + i + "]", "video " + (i + 1), "A video must be an object (the video format): left out."); continue; }
                Map<String, Object> vd = U.map(vm);
                vdocs.add(vd);
                if (apply) continue;
                Map<String, Object> vstub = U.obj("id", "new-video-" + i, "title", "", "clips", new ArrayList<Object>(), "images", new ArrayList<Object>(), "project", "");
                Run vr = new Run(vstub, vd, choices, false, "append", false);
                vr.project = standIn;
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + (U.truthy(vd, "title") ? " (" + U.str(vd, "title") + ")" : "") + " → ";
                vr.go();
                issues.addAll(vr.issues);
                scenes += (long) U.num(vr.summary, "scenes_new");
            }
            summary.put("videos", (long) vdocs.size());
            if (!apply) { summary.put("scenes", scenes); return Api.Resp.ok(U.obj("ok", true, "applied", false, "summary", summary, "issues", issues)); }

            // ---- make it
            Api.Resp made = Api.handleLocked(new Api.Req("POST", List.of("projects"), new LinkedHashMap<>(pb), new byte[0], null, ""));
            if (made == null || made.status() != 200) return made == null ? Api.Resp.err(500, "The project couldn't be made.") : made;
            String pid = U.str(U.map(made.body()), "id");
            if (!stylePicks.isEmpty()) {   // its creation style: new styles made first (as your cards), then the picks
                Map<String, Object> picks = new LinkedHashMap<>();
                for (var e : stylePicks.entrySet()) {
                    String sid = e.getValue() instanceof String x ? x : null;
                    if (sid == null) {
                        Map<String, Object> body = new LinkedHashMap<>(U.map(e.getValue())); body.put("header", e.getKey()); body.put("by", "import");
                        Api.Resp sr = Api.handleLocked(new Api.Req("POST", List.of("styles"), body, new byte[0], null, ""));
                        if (sr != null && sr.status() == 200) sid = U.str(U.map(sr.body()), "id");
                    }
                    if (sid != null) picks.put(e.getKey(), sid);
                }
                if (!picks.isEmpty()) Api.handleLocked(new Api.Req("POST", List.of("projects"), U.obj("id", pid, "styles", picks), new byte[0], null, ""));
            }
            for (Map<String, Object> ins : instructions) {   // its own user instructions, as cards of this project
                Map<String, Object> body = new LinkedHashMap<>(ins); body.put("project", pid); body.put("by", "import");
                Api.handleLocked(new Api.Req("POST", List.of("instructions"), body, new byte[0], null, ""));
            }
            for (Map<String, Object> im : images) {
                Api.Resp r = Api.handleLocked(new Api.Req("POST", List.of("projects", pid, "images"), im.get("gen") == null ? U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"))
                        : U.obj("kind", im.get("kind"), "name", im.get("name"), "notes", im.get("notes"), "gen", im.get("gen")), new byte[0], null, ""));
                if (r != null && r.status() == 200 && im.get("picture") != null)
                    Api.handleLocked(new Api.Req("POST", List.of("projects", pid, "images", U.str(U.map(r.body()), "id"), "image"), U.obj("from_image", im.get("picture")), new byte[0], null, ""));
            }
            List<Object> rids = new ArrayList<>();
            for (int i = 0; i < vdocs.size(); i++) {
                Map<String, Object> vd = vdocs.get(i);
                String title = U.truthy(vd, "title") && U.str(vd, "title").length() <= 200 ? U.str(vd, "title").strip() : "Video " + (i + 1);
                String stage = "script".equals(vd.get("stage")) ? "script" : "making";
                Api.Resp nr = Api.handleLocked(new Api.Req("POST", List.of("reels"), U.obj("project_id", pid, "title", title, "stage", stage, "prompts", new ArrayList<Object>()), new byte[0], null, ""));
                if (nr == null || nr.status() != 200) { note("videos[" + i + "].apply", "video " + (i + 1), "Couldn't be made: " + (nr == null ? "no answer" : U.map(nr.body()).get("error"))); continue; }
                String rid = U.str(U.map(nr.body()), "id");
                rids.add(rid);
                Map<String, Object> reel = Store.REELS.get(rid);
                Run vr = new Run(reel, vd, choices, true, "append", false);
                vr.prefix = "videos[" + i + "].";
                vr.wherePrefix = "video " + (i + 1) + " → ";
                vr.go();
                for (Object o : vr.issues) if (U.str(U.map(o), "id").contains("apply:")) issues.add(o);
            }
            summary.put("video_ids", rids);
            Map<String, Object> project = Store.PROJECTS.get(pid);
            return Api.Resp.ok(U.obj("ok", true, "applied", true, "summary", summary, "issues", issues, "project", project == null ? U.obj("id", pid) : project));
        }

        /** The project's own user instructions from the document, made as its cards once it exists. */
        final List<Map<String, Object>> instructions = new ArrayList<>();
        /** Its creation style: header → a style's id, or {title, text} for a style to make first (2026-11-30). */
        final Map<String, Object> stylePicks = new LinkedHashMap<>();

        /** The project's settings, each checked on its own as New project checks it; a bad one is an issue and left out.
         *  Null when it can't be made (no name, or no video or clipping site). */
        Map<String, Object> projectBody(Map<String, Object> in) {
            Map<String, Object> b = new LinkedHashMap<>();
            List<String> known = new ArrayList<>(Api.PROJECT_FIELDS);
            known.addAll(Scenes.VIDEO_KEYS);
            known.addAll(List.of("templates", "videos", "emotions", "id", "audios", "instructions", "styles", "voices"));
            for (String k : in.keySet()) if (!known.contains(k)) note("project." + k, "project → " + k, "Not a setting of a project, so it's left out.");
            String name = U.str(in, "name").strip();
            if (name.isEmpty()) { note("project.name", "project → name", "A project needs a name."); return null; }
            if (name.length() > 80) { note("project.name.long", "project → name", "Names are at most 80 characters: cut to 80."); name = name.substring(0, 80); }
            b.put("name", name);
            // its site: a video or clipping site, by id or name
            String sref = U.str(in, "site").strip(), site = null;
            List<String> ok = new ArrayList<>();
            for (var e : Config.allSites().entrySet()) if (List.of("video", "clipping", "render").contains(Config.siteKind(e.getValue()))) ok.add(e.getKey());
            if (ok.contains(sref)) site = sref;
            else for (String id : ok) if (U.str(Config.allSites().get(id), "name").equalsIgnoreCase(sref) || Run.slug(U.str(Config.allSites().get(id), "name")).equals(Run.slug(sref))) site = id;
            if (site == null) {
                List<String> opts = new ArrayList<>();
                List<String> near = new ArrayList<>();
                for (String id : ok) { String n = Run.slug(U.str(Config.allSites().get(id), "name")); if (!Run.slug(sref).isEmpty() && (n.contains(Run.slug(sref)) || Run.slug(sref).contains(n) || Run.distance(n, Run.slug(sref)) <= 2)) near.add(id); }
                if (near.isEmpty()) near.addAll(ok.subList(0, Math.min(6, ok.size())));
                for (String id : near) { opts.add(id); opts.add("Use " + U.str(Config.allSites().get(id), "name")); }
                if (opts.isEmpty()) { note("project.site", "project → site", "There's no video or clipping site in Connections to make it on."); return null; }
                site = issue("project.site", "project → site", sref.isEmpty() ? "A project needs its video site (or clipping site): pick one." : "No video or clipping site called “" + sref + "” in Connections.", near.get(0), opts.toArray(new String[0]));
            }
            b.put("site", site);
            for (String k : List.of("topic", "description", "folder", "prompt_prefix", "prompt_suffix", "caption_template", "yt_title_template", "yt_description_template", "yt_tags", "source_url", "credit")) {
                if (!in.containsKey(k) || in.get(k) == null) continue;
                if (!(in.get(k) instanceof String v) || v.length() > 5000) { note("project." + k, "project → " + k, k + " must be text (at most 5,000 characters): left out."); continue; }
                b.put(k, v);
            }
            if (in.containsKey("format")) { if (Model.MAIN_FORMATS.contains(U.str(in, "format"))) b.put("format", in.get("format")); else note("project.format", "project → format", "format must be vertical or landscape: it's vertical."); }
            if (in.containsKey("color")) { if (U.str(in, "color").matches("#[0-9a-fA-F]{6}")) b.put("color", in.get("color")); else note("project.color", "project → color", "color must be like #6aa8ff: left out."); }
            if (in.containsKey("clip_length")) { if (in.get("clip_length") instanceof Number) b.put("clip_length", in.get("clip_length")); else note("project.clip_length", "project → clip_length", "clip_length must be a number: left out."); }
            if (in.containsKey("crop")) { String bad = in.get("crop") instanceof Map ? Api.cropError(U.map(in.get("crop"))) : "crop must be an object"; if (bad == null) b.put("crop", in.get("crop")); else note("project.crop", "project → crop", "Crop: " + bad + ": its site's crop is used."); }
            if (in.containsKey("brand")) { String bad = Brand.error(in.get("brand")); if (bad == null) b.put("brand", in.get("brand")); else note("project.brand", "project → brand", "Watermark: " + bad + ": left out."); }
            if (in.containsKey("audio")) { String bad = Library.projectAudioError(in.get("audio")); if (bad == null) b.put("audio", in.get("audio")); else note("project.audio", "project → audio", "Sound: " + bad + ": left out."); }
            if (in.containsKey("times")) { String bad = Config.timesError(in.get("times")); if (bad == null) b.put("times", in.get("times")); else note("project.times", "project → times", "Timed marks: " + bad + ": its site's are used."); }
            if (in.containsKey("crops")) { if (in.get("crops") instanceof List<?> l && l.size() <= 4) b.put("crops", in.get("crops")); else note("project.crops", "project → crops", "crops must be a list of at most 4 crop versions: left out."); }
            if (in.containsKey("caption_site")) {
                String c = U.str(in, "caption_site"), id = null;
                if (c.equals("none") || c.isEmpty()) id = c;
                else for (var e : Config.allSites().entrySet()) if ("captions".equals(Config.siteKind(e.getValue())) && (e.getKey().equals(c) || U.str(e.getValue(), "name").equalsIgnoreCase(c))) id = e.getKey();
                if (id != null) { if (!id.isEmpty()) b.put("caption_site", id); } else note("project.caption_site", "project → caption_site", "No caption site called “" + c + "” in Connections → Captions: left out.");
            }
            if (in.containsKey("thumb_mode")) { if (List.of("template", "pool", "none").contains(U.str(in, "thumb_mode"))) b.put("thumb_mode", in.get("thumb_mode")); else note("project.thumb_mode", "project → thumb_mode", "thumb_mode must be template, pool or none: left out."); }
            if (in.containsKey("thumb_pool")) {
                Run r = new Run(U.obj("id", "x", "images", new ArrayList<Object>(), "clips", new ArrayList<Object>(), "project", ""), new LinkedHashMap<>(), choices, false, "update", false);
                r.project = new LinkedHashMap<>(); r.prefix = "project."; r.wherePrefix = "project → ";
                List<Object> ids = new ArrayList<>();
                int i = 0;
                for (Object o : U.list(in.get("thumb_pool"))) { String id = r.picture(String.valueOf(o), "thumb_pool[" + i + "]", "thumbnail pictures → " + o); i++; if (id != null && !id.equals("none") && !id.equals("skip-item")) ids.add(id); }
                issues.addAll(r.issues);
                b.put("thumb_pool", ids);
            }
            if (in.containsKey("yt_privacy")) { if (Api.PRIVACY.contains(U.str(in, "yt_privacy"))) b.put("yt_privacy", in.get("yt_privacy")); else note("project.yt_privacy", "project → yt_privacy", "yt_privacy must be public, unlisted or private: left out."); }
            for (String k : List.of("yt_category")) if (in.containsKey(k)) b.put(k, String.valueOf(in.get(k)));
            for (String k : List.of("yt_made_for_kids", "yt_synthetic")) if (in.containsKey(k)) { if (in.get(k) instanceof Boolean) b.put(k, in.get(k)); else note("project." + k, "project → " + k, k + " must be true or false: left out."); }
            if (in.get("yt_thumb_style") instanceof Map) b.put("yt_thumb_style", in.get("yt_thumb_style"));
            if (in.containsKey("accounts")) {   // where its videos may be posted: the accounts there are (others are left out)
                Map<String, Object> links = new LinkedHashMap<>();
                for (String pl : Store.PLATFORMS) {
                    List<Object> ids = new ArrayList<>();
                    for (Object o : U.list(U.map(in.get("accounts")).get(pl))) { if (Accounts.get(pl, String.valueOf(o)) != null) ids.add(String.valueOf(o)); else note("project.accounts." + pl + "." + o, "project → accounts", "No " + Connections.name(pl) + " account “" + o + "”: left out (connect it, then add it in Edit project)."); }
                    links.put(pl, ids);
                }
                b.put("accounts", links);
            }
            for (String k : Scenes.VIDEO_KEYS) if (in.containsKey(k)) {
                Object v = in.get(k);
                if (k.equals("subtitles") && v instanceof String str && List.of("on", "off", "true", "false").contains(str.toLowerCase(Locale.ROOT))) v = str.equalsIgnoreCase("on") || str.equalsIgnoreCase("true");
                String bad = Scenes.videoError(U.obj(k, v));
                if (bad != null && k.equals("template")) {
                    String near = Run.nearTemplate(String.valueOf(v));
                    String c = issue("project.template", "project → template", bad + ".", near == null ? "skip" : "use:" + near, near == null ? new String[]{"skip", "Leave it out"} : new String[]{"use:" + near, "Use “" + tplName(near) + "”", "skip", "Leave it out"});
                    if (c.startsWith("use:")) b.put("template", c.substring(4));
                    continue;
                }
                if (bad != null) { note("project." + k, "project → " + k, bad + ": left out."); continue; }
                b.put(k, v);
            }
            if (in.containsKey("templates")) {
                List<Object> ids = new ArrayList<>();
                int i = 0;
                for (Object o : U.list(in.get("templates"))) {
                    String id = Templates.resolve(o);
                    if (id == null) {
                        String near = Run.nearTemplate(String.valueOf(o));
                        String c = issue("project.templates[" + i + "]", "project → templates → " + o, "No template called “" + o + "”.", near == null ? "skip" : "use:" + near,
                                near == null ? new String[]{"skip", "Leave it out"} : new String[]{"use:" + near, "Use “" + tplName(near) + "”", "skip", "Leave it out"});
                        if (c.startsWith("use:")) id = c.substring(4);
                    }
                    if (id != null && !ids.contains(id)) ids.add(id);
                    i++;
                }
                b.put("templates", ids);
            }
            if (in.containsKey("videos")) {   // Defaults for every video → Videos: from Catalog → Videos, by name or id
                List<Object> ids = new ArrayList<>();
                int i = 0;
                for (Object o : U.list(in.get("videos"))) {
                    String id = videoId(o);
                    if (id == null) note("project.videos[" + i + "]", "project → videos → " + o, "No video called “" + o + "” in Catalog → Videos (add it there first): left out.");
                    else if (!ids.contains(id)) ids.add(id);
                    i++;
                }
                b.put("videos", ids);
            }
            if (in.containsKey("audios")) {   // Components → Audio: sounds from Catalog → Audios, by name or id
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
            if (in.containsKey("instructions")) {   // the project's own user instructions (its User instructions tab)
                int i = 0;
                if (!(in.get("instructions") instanceof List) || U.list(in.get("instructions")).size() > 50) note("project.instructions", "project → instructions", "instructions must be a list of at most 50 {title, text, group?, enabled?}: left out.");
                else for (Object o : U.list(in.get("instructions"))) {
                    Map<String, Object> x = U.map(o);
                    String t = U.str(x, "title").strip(), tx = U.str(x, "text").strip();
                    if (t.isEmpty() || t.length() > 100 || tx.isEmpty() || tx.length() > 4000) note("project.instructions[" + i + "]", "project → instructions", "Each needs a title (at most 100 characters) and its text (at most 4,000): left out.");
                    else instructions.add(U.obj("title", t, "text", tx, "group", U.str(x, "group").isBlank() ? "Other" : U.str(x, "group").strip(), "enabled", !Boolean.FALSE.equals(x.get("enabled"))));
                    i++;
                }
            }
            if (in.containsKey("voices")) {   // its named voices (Default settings → Voice → Voices of this project)
                String bad = Voice.voicesError(in.get("voices"));
                if (bad != null) note("project.voices", "project → voices", "Voices: " + bad + ": left out.");
                else b.put("voices", Voice.cleanVoices(in.get("voices")));
            }
            if (in.containsKey("styles")) {   // its creation style: {header: a style's title (one of yours) or {title, text} (made if you don't have it)}
                if (!(in.get("styles") instanceof Map)) note("project.styles", "project → styles", "styles must be {header: style title or {title, text}}: left out.");
                else for (var e : U.map(in.get("styles")).entrySet()) {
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
            if (in.containsKey("emotions")) { String bad = Voice.emotionsError(in.get("emotions")); if (bad == null) b.put("emotions", in.get("emotions")); else note("project.emotions", "project → emotions", bad + ": left out."); }
            return b;
        }
    }

}
