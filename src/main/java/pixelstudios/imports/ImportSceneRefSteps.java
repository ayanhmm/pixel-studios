package pixelstudios.imports;

import pixelstudios.util.Keys;
import pixelstudios.videos.VideoBuild;
import pixelstudios.videos.Model;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.catalog.Videos;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One import: a scene's template, cards, pictures and background. */
final class ImportSceneRefSteps {
    /** Who and what is in it: the video's or project's images by name (or names listed as characters, places,
     *  things); one that isn't there is added (no picture yet) unless the owner leaves it out. */
    static void sceneRefs(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (!(s.containsKey(Keys.IMAGE_REFS) || s.containsKey(Keys.CHARACTERS) || s.containsKey(Keys.PLACES) || s.containsKey(Keys.THINGS) && !(s.get(Keys.THINGS) instanceof Map))) return;
        List<Object> refs = new ArrayList<>();
        List<String[]> wanted = new ArrayList<>();
        for (Object n : Scenes.namesOf(s.get(Keys.IMAGE_REFS))) wanted.add(new String[]{String.valueOf(n), "character"});
        for (String[] kv : new String[][]{{"characters", "character"}, {"places", "place"}, {"things", "thing"}})
            if (!(s.get(kv[0]) instanceof Map)) for (Object n : Scenes.namesOf(s.get(kv[0]))) wanted.add(new String[]{String.valueOf(n), kv[1]});
        int j = 0;
        for (String[] w : wanted) {
            String id = ImportFileSteps.itemId(imp, w[0]);
            if (id == null) {
                String c = imp.issue(where + ".image_refs[" + j + "]", label + " → " + w[0], "“" + w[0] + "” isn't one of this video's or project's images.", "add",
                        "add", "Add it as a new " + w[1] + " (no picture yet)", "skip", "Leave it out");
                if (c.equals("add")) id = addCard(imp, w[0], w[1]);
            }
            if (id != null && !refs.contains(id)) refs.add(id);
            j++;
        }
        if (imp.apply) b.put(Keys.IMAGE_REFS, refs);
    }

    /** A card a scene names that isn't there: added to the video (importing) or noted as to be added (checking). Its id, or null. */
    static String addCard(ImportRun.Run imp, String name, String kind) {
        String id = null;
        if (imp.apply) {
            Map<String, Object> got = ImportRun.Run.answer(imp.call("POST", Util.obj(Keys.KIND, kind, Keys.NAME, name.length() > 60 ? Util.head(name, 60) : name, Keys.NOTES, ""), "reels", imp.rid, "images"));
            if (got != null) { id = Util.str(got, Keys.ID); imp.itemIds.put(name.toLowerCase(Locale.ROOT), id); }
        } else { id = "new:" + name; imp.itemIds.put(name.toLowerCase(Locale.ROOT), id); }
        return id;
    }

    /** Its own pictures: your images (by name or id, or a video's or project's image by name), with their layers,
     *  morphs and thing sizes. */
    static void scenePictures(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (!(s.get(Keys.IMAGES) != null || s.containsKey(Keys.IMAGES))) return;
        Object v = s.get(Keys.IMAGES);
        if (v == null) { b.put(Keys.IMAGES, new LinkedHashMap<>()); return; }
        if (!(v instanceof Map)) { imp.note(where + ".images", label + " → images", "images must be {place, characters, things, thing_sizes}: left out."); return; }
        Map<String, Object> m = Util.map(v), out = new LinkedHashMap<>();
        for (String k : m.keySet()) if (!List.of("place", "characters", "things", "thing_sizes", "morphs", "layers", "variants").contains(k)) imp.note(where + ".images." + k, label + " → images → " + k, "Not a part of a scene's images (place, characters, things, thing_sizes, morphs, layers, variants): left out.");
        if (m.get(Keys.LAYERS) != null) {   // where each picture ends up (its Layers): checked; bad ones are left out
            String bad = TemplateLayerChecks.layersError(m.get(Keys.LAYERS));
            if (bad != null) imp.note(where + ".images.layers", label + " → layers", "Layers: " + bad + ": left out.");
            else out.put(Keys.LAYERS, m.get(Keys.LAYERS));
        }
        if (m.get(Keys.MORPHS) != null) {   // each picture's morph: checked; a bad one is left out
            String bad = TemplateLayerChecks.morphsError(m.get(Keys.MORPHS));
            if (bad != null) imp.note(where + ".images.morphs", label + " → morphs", "Morphs: " + bad + ": left out.");
            else out.put(Keys.MORPHS, m.get(Keys.MORPHS));
        }
        scenePictureRefs(imp, m, out, where, label);
        ImportPictureSteps.sceneVariants(imp, m, out, where, label);
        if (m.get(Keys.THING_SIZES) != null) {
            // (code review 2026-12-02 #20e) compared as numbers (100 and 100.0 are the same size), at most MAX_THINGS (was 10)
            List<Object> given = Util.list(m.get(Keys.THING_SIZES)), sz = new ArrayList<>();
            boolean changed = given.size() > Cards.MAX_THINGS;
            for (Object o : given.subList(0, Math.min(given.size(), Cards.MAX_THINGS))) {
                double size = o instanceof Number n ? Math.max(50, Math.min(200, n.doubleValue())) : 100.0;
                if (!(o instanceof Number n) || n.doubleValue() != size) changed = true;
                sz.add(size);
            }
            if (changed) imp.note(where + ".images.thing_sizes", label + " → thing_sizes", "Thing sizes are 50 to 200 (%), at most " + Cards.MAX_THINGS + ": changed to fit.");
            out.put(Keys.THING_SIZES, sz);
        }
        Map<String, Object> chk = new LinkedHashMap<>(out);   // a card this import adds isn't there yet while checking
        chk.remove(Keys.VARIANTS);   // (checked as they were made from names: a pending card would shift the places)
        if (Util.truthy(chk, Keys.PLACE) && pendingPic(imp, chk.get(Keys.PLACE))) chk.remove(Keys.PLACE);   // (a card this import adds isn't there yet)
        for (String k : List.of("characters", "things")) if (chk.get(k) != null) chk.put(k, new ArrayList<>(Util.list(chk.get(k)).stream().filter(o -> !pendingPic(imp, o)).toList()));
        String bad = TemplateLayerChecks.picturesError(chk, imp.reel);
        if (bad != null) imp.note(where + ".images.check", label + " → images", "Images: " + bad + ": left out.");
        else b.put(Keys.IMAGES, out);
    }

    /** A scene's place, characters and things (at most Templates.MAX_CHARS / MAX_THINGS), each a card or one of your images. */
    static void scenePictureRefs(ImportRun.Run imp, Map<String, Object> m, Map<String, Object> out, String where, String label) {
        if (Util.truthy(m, Keys.PLACE)) { String p = ImportSoundSteps.scenePic(imp, String.valueOf(m.get(Keys.PLACE)), where + ".images.place", label + " → place"); if (p != null && !p.equals("none") && !p.equals("skip-item") && ownOrAdd(imp, p, where + ".images.place", label + " → place")) { out.put(Keys.PLACE, p); ImportSoundSteps.want(imp, p, "place"); } }
        for (String[] part : new String[][]{{"characters", String.valueOf(Cards.MAX_CHARS), "character"}, {"things", String.valueOf(Cards.MAX_THINGS), "thing"}}) {
            if (m.get(part[0]) == null) continue;
            List<Object> ids = new ArrayList<>();
            int k = 0;
            for (Object r : m.get(part[0]) instanceof List<?> l ? l : List.of(m.get(part[0]))) {
                String p = ImportSoundSteps.scenePic(imp, String.valueOf(r), where + ".images." + part[0] + "[" + k + "]", label + " → " + r);
                k++;
                if (p == null || p.equals("none") || p.equals("skip-item")) continue;
                if (!ownOrAdd(imp, p, where + ".images." + part[0] + "[" + (k - 1) + "]", label + " → " + r)) continue;
                if (ids.size() >= Integer.parseInt(part[1])) { imp.note(where + ".images." + part[0] + ".max", label + " → " + part[0], "A scene has at most " + part[1] + " " + part[0] + ": the ones after are left out."); break; }
                ids.add(p);
                ImportSoundSteps.want(imp, p, part[2]);
            }
            out.put(part[0], ids);
        }
    }

    /** (2026-12-01) A picture a scene names: the video's or its project's (a card, or a Catalog picture one of them
     *  uses), one this import adds, or one of your images the owner chooses to add to the video's images (the
     *  default) or leave out of the scene. True to keep it. */
    static boolean ownOrAdd(ImportRun.Run imp, String p, String id, String where) {
        if (!Store.IMAGES.containsKey(p) || Cards.ownPicture(imp.view, imp.project, p) || imp.linked.contains(p) || imp.toLink.containsKey(p)) return true;
        String name = Util.str(Store.IMAGES.get(p), Keys.NAME);
        return imp.issue(id + ".own", where, "“" + name + "” is one of your images (Catalog → Images), not this video's or its project's: a scene only shows the video's and project's own images.", "add",
                "add", "Add it to this video's images", "skip", "Leave it out of this scene").equals("add");
    }
    static boolean pendingPic(ImportRun.Run imp, Object o) { String x = String.valueOf(o); return x.startsWith("new:") || (!Cards.ownPicture(imp.view, imp.project, x) && (imp.toLink.containsKey(x) || imp.linked.contains(x))); }

    /** Its background besides the place: a video (a card, or by name or id from Catalog → Videos), start, motion. */
    static void sceneBg(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (!s.containsKey(Keys.BG)) return;
        Object v = s.get(Keys.BG);
        if (v == null) { b.put(Keys.BG, new LinkedHashMap<>()); return; }
        if (!(v instanceof Map)) { imp.note(where + ".bg", label + " → bg", "bg must be {video, start, motion}: left out."); return; }
        Map<String, Object> m = new LinkedHashMap<>(Util.map(v));
        String card = Util.truthy(m, Keys.VIDEO) ? imp.videoCardId(String.valueOf(m.get(Keys.VIDEO))) : null;
        if (card != null) m.put(Keys.VIDEO, card);   // a video card: the document's, the video's or its project's
        else if (Util.truthy(m, Keys.VIDEO)) {
            String id = ImportRefs.videoId(m.get(Keys.VIDEO));
            if (id == null) { imp.note(where + ".bg.video", label + " → bg → video", "No video called “" + m.get(Keys.VIDEO) + "” in Catalog → Videos: the background stays a picture."); m.remove(Keys.VIDEO); m.remove(Keys.START); }
            else if (Cards.ownVideo(imp.view, imp.project, id) || imp.vidsToAdd.contains(id) || imp.vidsAdded.contains(id)) m.put(Keys.VIDEO, id);
            else if (imp.issue(where + ".bg.video.own", label + " → bg → video", "“" + Util.str(Store.VIDEOS.get(id), Keys.NAME) + "” is one of your videos (Catalog → Videos), not this video's or its project's: a scene only shows the video's and project's own videos.", "add",
                    "add", "Add it to this video's videos", "skip", "Leave it out (the background stays a picture)").equals("add")) { m.put(Keys.VIDEO, id); imp.vidsToAdd.add(id); }
            else { m.remove(Keys.VIDEO); m.remove(Keys.START); }
        }
        Map<String, Object> chk = new LinkedHashMap<>(m);
        if (Util.str(chk, Keys.VIDEO).startsWith("new:") || imp.vidsToAdd.contains(Util.str(chk, Keys.VIDEO)) || (imp.vidsAdded.contains(Util.str(chk, Keys.VIDEO)) && !Cards.ownVideo(imp.view, imp.project, Util.str(chk, Keys.VIDEO)))) chk.remove(Keys.VIDEO);
        String bad = Videos.bgError(chk, imp.reel);
        if (bad != null) imp.note(where + ".bg", label + " → bg", "BG: " + bad + ": left out.");
        else b.put(Keys.BG, Videos.cleanBg(m));
    }

    /** Its trim (edit), crop and watermark. */
    static void sceneLooks(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (s.containsKey(Keys.EDIT)) {
            String bad = VideoBuild.editError(s.get(Keys.EDIT));
            if (bad != null) imp.note(where + ".edit", label + " → edit", "Its trim: " + bad + ": left out."); else b.put(Keys.EDIT, s.get(Keys.EDIT));
        }
        if (s.containsKey(Keys.CROP)) {
            String bad = s.get(Keys.CROP) == null ? null : s.get(Keys.CROP) instanceof Map ? Model.cropError(Util.map(s.get(Keys.CROP))) : "crop must be an object";
            if (bad != null) imp.note(where + ".crop", label + " → crop", "Crop: " + bad + ": left out."); else b.put(Keys.CROP, s.get(Keys.CROP));
        }
        if (s.containsKey(Keys.BRAND)) {
            String bad = Brand.error(s.get(Keys.BRAND));
            if (bad != null) imp.note(where + ".brand", label + " → brand", "Watermark: " + bad + ": left out."); else b.put(Keys.BRAND, s.get(Keys.BRAND));
        }
    }
}
