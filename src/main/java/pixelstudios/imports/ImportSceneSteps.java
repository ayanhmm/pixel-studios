package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.scenes.Overlaps;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.TemplateScene;
import pixelstudios.templates.Templates;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One import: the scenes. */
final class ImportSceneSteps {
    // ---- the scenes

    static void scenes(ImportRun.Run imp) {
        if (imp.doc.get(Keys.SCENES) == null) { imp.summary.put(ImportKeys.SCENES_NEW, 0L); imp.summary.put(ImportKeys.SCENES_UPDATED, 0L); return; }
        if (!(imp.doc.get(Keys.SCENES) instanceof List)) { imp.note("scenes", "scenes", "scenes must be a list: left out."); return; }
        List<Object> list = new ArrayList<>(Util.list(imp.doc.get(Keys.SCENES)));
        List<Map<String, Object>> have = new ArrayList<>(Util.maps(imp.reel.get(Keys.CLIPS)));
        // (code review 2026-12-02 #20h) at most MAX_SCENES in the video: appending counts the scenes it has; a list cut
        // short never removes the video's scenes past it
        int room = imp.mode.equals("update") ? Scenes.MAX_SCENES : Math.max(0, Scenes.MAX_SCENES - have.size());
        if (list.size() > room) {
            imp.note("scenes.max", "scenes", "A video has at most " + Scenes.MAX_SCENES + " scenes: " + (list.size() - room) + " of this file's are left out" + (imp.mode.equals("update") ? "" : " (the video has " + have.size() + " already)") + (imp.removeExtra ? ", and the video's other scenes are kept." : "."));
            list = list.subList(0, room);
            imp.removeExtra = false;
        }
        Set<String> haveIds = new HashSet<>(), named = new HashSet<>();
        for (Map<String, Object> c : have) haveIds.add(Util.str(c, Keys.ID));
        for (Object o : list) if (o instanceof Map<?, ?> m && haveIds.contains(String.valueOf(m.get(Keys.ID)))) named.add(String.valueOf(m.get(Keys.ID)));
        List<Map<String, Object>> pool = new ArrayList<>();   // the video's scenes no scene of the document names, in order
        if (imp.mode.equals("update")) for (Map<String, Object> c : have) if (!named.contains(Util.str(c, Keys.ID))) pool.add(c);
        List<String> order = new ArrayList<>();
        Set<String> used = new HashSet<>();   // (code review 2026-12-02 #20a) a video scene named by two of the file's scenes
        int fresh = 0, updated = 0;
        for (int i = 0; i < list.size(); i++) {
            String where = "scenes[" + i + "]", label = "scene " + (i + 1);
            Object o = list.get(i);
            Map<String, Object> s = o instanceof String str ? Util.obj(Keys.PROMPT, str) : o instanceof Map<?, ?> m ? new LinkedHashMap<>(Util.map(m)) : null;
            if (s == null) { imp.note(where, label, "A scene must be an object (or the idea as text): left out."); continue; }
            for (var a : Import.SCENE_ALIASES.entrySet()) if (s.containsKey(a.getKey()) && !s.containsKey(a.getValue())) s.put(a.getValue(), s.remove(a.getKey()));
            if (imp.mode.equals("update") && Util.truthy(s, Keys.ID) && !used.add(Util.str(s, Keys.ID))) {
                imp.note(where + ".id", label, "Scene “" + Util.str(s, Keys.ID) + "” is named twice in this file: this one is put in the next scene in order (or added).");
                s.remove(Keys.ID);
            }
            Map<String, Object> target = sceneTarget(imp, s, where, label, have, haveIds, pool);
            if (target != null) used.add(Util.str(target, Keys.ID));
            Map<String, Object> body = sceneBody(imp, s, where, label, target);
            String cid;
            if (target != null) { cid = Util.str(target, Keys.ID); updated++; }
            else {
                fresh++;
                if (!imp.apply) { order.add("new"); continue; }
                Map<String, Object> made = ImportRun.Run.answer(imp.call("POST", new LinkedHashMap<>(), "reels", imp.rid, "clips"));
                if (made == null) continue;
                cid = Util.str(made, Keys.ID);
            }
            order.add(cid);
            if (imp.apply) { ImportFileSteps.linkImages(imp); ImportSoundSteps.linkOthers(imp); if (!body.isEmpty()) imp.call("POST", body, "reels", imp.rid, "clips", cid); }
        }
        if (!imp.apply) { ImportFileSteps.linkImages(imp); ImportSoundSteps.linkOthers(imp); }
        List<String> extra = new ArrayList<>();
        if (imp.mode.equals("update")) for (Map<String, Object> c : pool) extra.add(Util.str(c, Keys.ID));
        imp.summary.put(ImportKeys.SCENES_NEW, (long) fresh);
        imp.summary.put(ImportKeys.SCENES_UPDATED, (long) updated);
        imp.summary.put(imp.removeExtra ? "scenes_removed" : "scenes_kept", (long) extra.size());
        if (imp.apply) finishScenes(imp, order, extra);
    }

    /** The video's scene a document's scene goes into: the one with its id, else (updating) the next one no scene
     *  names; null for a new scene. Appending, its id is dropped. */
    static Map<String, Object> sceneTarget(ImportRun.Run imp, Map<String, Object> s, String where, String label, List<Map<String, Object>> have, Set<String> haveIds, List<Map<String, Object>> pool) {
        if (!imp.mode.equals("update")) {
            if (Util.truthy(s, Keys.ID)) s.remove(Keys.ID);
            return null;
        }
        String id = Util.str(s, Keys.ID);
        if (!id.isEmpty() && haveIds.contains(id)) return have.stream().filter(c -> Util.str(c, Keys.ID).equals(id)).findFirst().orElse(null);
        if (!id.isEmpty()) imp.note(where + ".id", label, "No scene “" + id + "” in this video: it's put in the next scene in order (or added).");
        return pool.isEmpty() ? null : pool.remove(0);
    }

    /** Importing: the scenes the document doesn't have removed (remove_extra), and (updating) the document's order
     *  first, then the video's scenes it didn't have. */
    static void finishScenes(ImportRun.Run imp, List<String> order, List<String> extra) {
        if (imp.removeExtra) for (String id : extra) imp.call("DELETE", null, "reels", imp.rid, "clips", id);
        if (imp.mode.equals("update")) {
            List<String> o = new ArrayList<>(order);
            if (!imp.removeExtra) o.addAll(extra);
            for (Map<String, Object> c : Util.maps(imp.reel.get(Keys.CLIPS))) if (!o.contains(Util.str(c, Keys.ID))) o.add(Util.str(c, Keys.ID));
            o.removeIf(id -> Util.maps(imp.reel.get(Keys.CLIPS)).stream().noneMatch(c -> Util.str(c, Keys.ID).equals(id)));
            imp.call("POST", Util.obj(Keys.CLIP_IDS, new ArrayList<Object>(o)), "reels", imp.rid, "order");
        }
    }

    /** A scene's fields, each checked on its own: a bad one becomes an issue and is left out. The parts are checked
     *  (and put in the body) in this order. */
    static Map<String, Object> sceneBody(ImportRun.Run imp, Map<String, Object> s, String where, String label, Map<String, Object> target) {
        Map<String, Object> b = new LinkedHashMap<>();
        for (String k : s.keySet()) if (!Import.SCENE.contains(k) && !List.of("characters", "places", "things").contains(k))
            imp.note(where + "." + k, label + " → " + k, "Not a part of a scene, so it's left out.");
        sceneTexts(imp, s, b, where, label);
        sceneTemplate(imp, s, b, where, label, target);
        ImportSceneRefSteps.sceneRefs(imp, s, b, where, label);
        ImportSceneRefSteps.scenePictures(imp, s, b, where, label);
        ImportSceneRefSteps.sceneBg(imp, s, b, where, label);
        ImportSceneRefSteps.sceneLooks(imp, s, b, where, label);
        ImportSoundSteps.sceneSounds(imp, s, b, where, label, target);
        ImportSoundSteps.sceneVoice(imp, s, b, where, label);
        sceneOverlaps(imp, b, where, label, target);
        return b;
    }

    /** Characters (and things placed by hand) that would overlap (2026-12-01, Overlaps): an issue each, to move them
     *  apart (the default), make both smaller, or keep as is. The fix goes into the scene's own layers. */
    static void sceneOverlaps(ImportRun.Run imp, Map<String, Object> b, String where, String label, Map<String, Object> target) {
        Map<String, Object> images = b.get(Keys.IMAGES) instanceof Map ? Util.map(b.get(Keys.IMAGES)) : target != null ? Util.map(target.get(Keys.IMAGES)) : Util.obj();
        if (Util.list(images.get(Keys.CHARACTERS)).size() + Util.list(images.get(Keys.THINGS)).size() < 2) return;
        String tid = b.containsKey(Keys.TEMPLATE) ? Util.str(b, Keys.TEMPLATE) : target != null && Util.truthy(target, Keys.TEMPLATE) ? Util.str(target, Keys.TEMPLATE) : Util.truthy(imp.reel, Keys.TEMPLATE) ? Util.str(imp.reel, Keys.TEMPLATE) : Util.str(imp.project, Keys.TEMPLATE);
        Map<String, Object> t0 = Templates.rawTemplate(TemplateNeeds.resolve(tid) == null ? tid : TemplateNeeds.resolve(tid));
        if (t0 == null) return;
        Map<String, Object> tpl = new LinkedHashMap<>(t0), slots = new LinkedHashMap<>(Util.map(t0.get(Keys.SLOTS)));
        Map<String, Object> ov = b.containsKey(Keys.OVERRIDES) ? Util.map(b.get(Keys.OVERRIDES)) : target != null ? Util.map(target.get(Keys.OVERRIDES)) : Util.obj();
        slots.putAll(ov);
        tpl.put(Keys.SLOTS, slots);
        Object cast = b.containsKey(Keys.CAST) ? b.get(Keys.CAST) : target != null ? target.get(Keys.CAST) : null;
        List<Map<String, Object>> found = Overlaps.check(imp.reel, tpl, cast instanceof Map ? Util.map(cast) : null, images, imp.newPics);
        int k = 0;
        for (Map<String, Object> o : found) {
            String a = Util.str(o, Keys.A), c = Util.str(o, Keys.B);
            Map<String, Object> apart = Util.map(o.get(Keys.APART)), smaller = Util.map(o.get(Keys.SMALLER));
            String chosen = imp.issue(where + ".overlap[" + k++ + "]", label + " → " + a + " and " + c,
                    a + " (" + Util.str(o, Keys.A_NAME) + ") overlaps " + c + " (" + Util.str(o, Keys.B_NAME) + ") by " + o.get(Keys.ACROSS) + "% of the frame's width"
                            + " (estimated from where the template and layers put them and how much of each picture is drawn; a rigged one as far as its moving parts reach)."
                            + " If it's meant (a crowd, a thing held), keep it and mark it overlap_ok on its cast member or layer.",
                    apart.isEmpty() ? "smaller" : "apart",
                    "apart", apart.isEmpty() ? "Move them apart (no room in the frame: both would stand partly outside it, so it does nothing)" : "Move them apart (" + a + " to x " + apart.get(a) + ", " + c + " to x " + apart.get(c) + ")",
                    "smaller", smaller.size() == 2 ? "Make both smaller (size " + smaller.get(a) + " and " + smaller.get(c) + ")" : "Make the thing smaller (" + smaller + "); the character keeps its size", "keep", "Keep as is");
            if (chosen.equals("keep") || chosen.equals("apart") && apart.isEmpty()) continue;
            Map<String, Object> img = b.get(Keys.IMAGES) instanceof Map ? Util.map(b.get(Keys.IMAGES)) : new LinkedHashMap<>(images);
            Map<String, Object> layers = new LinkedHashMap<>(Util.map(img.get(Keys.LAYERS)));
            for (String key : chosen.equals("apart") ? List.of(a, c) : List.copyOf(smaller.keySet())) {
                Map<String, Object> l = new LinkedHashMap<>(Util.map(layers.get(key)));
                if (chosen.equals("apart")) l.put(Keys.X, apart.get(key)); else l.put(Keys.SIZE, smaller.get(key));
                layers.put(key, l);
            }
            img.put(Keys.LAYERS, layers);
            b.put(Keys.IMAGES, img);
        }
    }

    /** Its name, prompt and description (cut to fit), and its narration, length and the other scene settings. */
    static void sceneTexts(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (s.containsKey(Keys.NAME)) {
            String n = Util.str(s, Keys.NAME).strip();
            if (n.length() > Scenes.MAX_NAME) imp.note(where + ".name", label, "A scene's name is at most " + Scenes.MAX_NAME + " characters: cut to " + Scenes.MAX_NAME + ".");
            b.put(Keys.NAME, n.length() > Scenes.MAX_NAME ? Util.head(n, Scenes.MAX_NAME) : n);
        }
        for (String[] t : new String[][]{{"prompt", "" + Scenes.MAX_PROMPT}, {"description", "" + Scenes.MAX_DESCRIPTION}}) if (s.containsKey(t[0])) {
            Object v = s.get(t[0]);
            int max = Integer.parseInt(t[1]);
            if (v != null && !(v instanceof String)) { imp.note(where + "." + t[0], label + " → " + t[0], t[0] + " must be text: left out."); continue; }
            String str = v == null ? "" : (String) v;
            if (str.length() > max) { imp.note(where + "." + t[0], label + " → " + t[0], "Over " + max + " characters: cut to " + max + "."); str = Util.head(str, max); }
            b.put(t[0], str);
        }
        for (String k : Scenes.SCENE_KEYS) if (s.containsKey(k)) {
            String bad = s.get(k) == null ? null : Scenes.sceneError(Util.obj(k, s.get(k)));
            if (bad != null) imp.note(where + "." + k, label + " → " + k, bad + ": left out.");
            else b.put(k, s.get(k));
        }
    }

    /** Its template (a near name to choose), its slots' blocks (overrides) and its template settings. */
    static void sceneTemplate(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label, Map<String, Object> target) {
        if (s.containsKey(Keys.TEMPLATE)) {
            Object v = s.get(Keys.TEMPLATE);
            if (v != null && !"".equals(v) && TemplateNeeds.resolve(v) == null) {
                String c = imp.templateIssue(where + ".template", label + " → template", "No template called “" + v + "”.", String.valueOf(v), "Leave it out (the video's template)");
                if (c.startsWith("use:")) b.put(Keys.TEMPLATE, c.substring(4));
            } else b.put(Keys.TEMPLATE, v);
        }
        if (s.containsKey(Keys.OVERRIDES)) {
            Object v = s.get(Keys.OVERRIDES);
            if (v != null && !(v instanceof Map)) imp.note(where + ".overrides", label + " → overrides", "overrides must be {slot: block}: left out.");
            else {
                Map<String, Object> o = new LinkedHashMap<>();
                for (var e : Util.map(v).entrySet()) {
                    String bad = TemplateScene.sceneError(Util.obj(Keys.OVERRIDES, Util.obj(e.getKey(), e.getValue())));
                    if (bad != null) imp.note(where + ".overrides." + e.getKey(), label + " → " + e.getKey(), bad + ": left out.");
                    else o.put(e.getKey(), e.getValue());
                }
                b.put(Keys.OVERRIDES, v == null ? null : o);
            }
        }
        if (s.containsKey(Keys.TEMPLATE_SETTINGS)) {
            // (code review 2026-12-02 #21) a picture setting that isn't the video's or project's own: add it, or leave the
            // setting out; one being added is left out of the check (it's the video's by the time the scene is saved)
            Map<String, Object> ts = new LinkedHashMap<>(), chk = new LinkedHashMap<>();
            for (var e : Util.map(s.get(Keys.TEMPLATE_SETTINGS)).entrySet()) {
                Map<String, Object> vals = new LinkedHashMap<>(Util.map(e.getValue())), cv = new LinkedHashMap<>(vals);
                for (String k : new ArrayList<>(vals.keySet())) {
                    String pic = String.valueOf(vals.get(k));
                    if (!Store.IMAGES.containsKey(pic)) continue;
                    if (!ImportSceneRefSteps.ownOrAdd(imp, pic, where + ".template_settings." + e.getKey() + "." + k, label + " → " + e.getKey() + " → " + k)) { vals.remove(k); cv.remove(k); }
                    else {
                        ImportSoundSteps.want(imp, pic, "place");   // added to the video's images (as a place: it's a background), unless already its own
                        if (ImportSceneRefSteps.pendingPic(imp, pic) || imp.toLink.containsKey(pic)) cv.remove(k);
                    }
                }
                ts.put(e.getKey(), vals);
                chk.put(e.getKey(), cv);
            }
            if (s.get(Keys.TEMPLATE_SETTINGS) instanceof Map) s.put(Keys.TEMPLATE_SETTINGS, ts);
            Map<String, Object> probe = new LinkedHashMap<>(b);
            probe.put(Keys.TEMPLATE_SETTINGS, s.get(Keys.TEMPLATE_SETTINGS) instanceof Map ? chk : s.get(Keys.TEMPLATE_SETTINGS));
            String bad = TemplateLayerChecks.tweaksError(imp.view, target == null ? new LinkedHashMap<>() : target, probe);
            if (bad != null) imp.note(where + ".template_settings", label + " → template_settings", bad + ": left out.");
            else b.put(Keys.TEMPLATE_SETTINGS, s.get(Keys.TEMPLATE_SETTINGS));
        }
    }
}
