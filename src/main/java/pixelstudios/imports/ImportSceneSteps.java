package pixelstudios.imports;

import pixelstudios.scenes.Overlaps;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.TemplateScene;
import pixelstudios.templates.Templates;
import pixelstudios.util.U;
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
        if (imp.doc.get("scenes") == null) { imp.summary.put("scenes_new", 0L); imp.summary.put("scenes_updated", 0L); return; }
        if (!(imp.doc.get("scenes") instanceof List)) { imp.note("scenes", "scenes", "scenes must be a list: left out."); return; }
        List<Object> list = new ArrayList<>(U.list(imp.doc.get("scenes")));
        List<Map<String, Object>> have = new ArrayList<>(U.maps(imp.reel.get("clips")));
        // (code review 2026-12-02 #20h) at most MAX_SCENES in the video: appending counts the scenes it has; a list cut
        // short never removes the video's scenes past it
        int room = imp.mode.equals("update") ? Scenes.MAX_SCENES : Math.max(0, Scenes.MAX_SCENES - have.size());
        if (list.size() > room) {
            imp.note("scenes.max", "scenes", "A video has at most " + Scenes.MAX_SCENES + " scenes: " + (list.size() - room) + " of this file's are left out" + (imp.mode.equals("update") ? "" : " (the video has " + have.size() + " already)") + (imp.removeExtra ? ", and the video's other scenes are kept." : "."));
            list = list.subList(0, room);
            imp.removeExtra = false;
        }
        Set<String> haveIds = new HashSet<>(), named = new HashSet<>();
        for (Map<String, Object> c : have) haveIds.add(U.str(c, "id"));
        for (Object o : list) if (o instanceof Map<?, ?> m && haveIds.contains(String.valueOf(m.get("id")))) named.add(String.valueOf(m.get("id")));
        List<Map<String, Object>> pool = new ArrayList<>();   // the video's scenes no scene of the document names, in order
        if (imp.mode.equals("update")) for (Map<String, Object> c : have) if (!named.contains(U.str(c, "id"))) pool.add(c);
        List<String> order = new ArrayList<>();
        Set<String> used = new HashSet<>();   // (code review 2026-12-02 #20a) a video scene named by two of the file's scenes
        int fresh = 0, updated = 0;
        for (int i = 0; i < list.size(); i++) {
            String where = "scenes[" + i + "]", label = "scene " + (i + 1);
            Object o = list.get(i);
            Map<String, Object> s = o instanceof String str ? U.obj("prompt", str) : o instanceof Map<?, ?> m ? new LinkedHashMap<>(U.map(m)) : null;
            if (s == null) { imp.note(where, label, "A scene must be an object (or the idea as text): left out."); continue; }
            for (var a : Import.SCENE_ALIASES.entrySet()) if (s.containsKey(a.getKey()) && !s.containsKey(a.getValue())) s.put(a.getValue(), s.remove(a.getKey()));
            if (imp.mode.equals("update") && U.truthy(s, "id") && !used.add(U.str(s, "id"))) {
                imp.note(where + ".id", label, "Scene “" + U.str(s, "id") + "” is named twice in this file: this one is put in the next scene in order (or added).");
                s.remove("id");
            }
            Map<String, Object> target = sceneTarget(imp, s, where, label, have, haveIds, pool);
            if (target != null) used.add(U.str(target, "id"));
            Map<String, Object> body = sceneBody(imp, s, where, label, target);
            String cid;
            if (target != null) { cid = U.str(target, "id"); updated++; }
            else {
                fresh++;
                if (!imp.apply) { order.add("new"); continue; }
                Map<String, Object> made = ImportRun.Run.answer(imp.call("POST", new LinkedHashMap<>(), "reels", imp.rid, "clips"));
                if (made == null) continue;
                cid = U.str(made, "id");
            }
            order.add(cid);
            if (imp.apply) { ImportFileSteps.linkImages(imp); ImportSoundSteps.linkOthers(imp); if (!body.isEmpty()) imp.call("POST", body, "reels", imp.rid, "clips", cid); }
        }
        if (!imp.apply) { ImportFileSteps.linkImages(imp); ImportSoundSteps.linkOthers(imp); }
        List<String> extra = new ArrayList<>();
        if (imp.mode.equals("update")) for (Map<String, Object> c : pool) extra.add(U.str(c, "id"));
        imp.summary.put("scenes_new", (long) fresh);
        imp.summary.put("scenes_updated", (long) updated);
        imp.summary.put(imp.removeExtra ? "scenes_removed" : "scenes_kept", (long) extra.size());
        if (imp.apply) finishScenes(imp, order, extra);
    }

    /** The video's scene a document's scene goes into: the one with its id, else (updating) the next one no scene
     *  names; null for a new scene. Appending, its id is dropped. */
    static Map<String, Object> sceneTarget(ImportRun.Run imp, Map<String, Object> s, String where, String label, List<Map<String, Object>> have, Set<String> haveIds, List<Map<String, Object>> pool) {
        if (!imp.mode.equals("update")) {
            if (U.truthy(s, "id")) s.remove("id");
            return null;
        }
        String id = U.str(s, "id");
        if (!id.isEmpty() && haveIds.contains(id)) return have.stream().filter(c -> U.str(c, "id").equals(id)).findFirst().orElse(null);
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
            for (Map<String, Object> c : U.maps(imp.reel.get("clips"))) if (!o.contains(U.str(c, "id"))) o.add(U.str(c, "id"));
            o.removeIf(id -> U.maps(imp.reel.get("clips")).stream().noneMatch(c -> U.str(c, "id").equals(id)));
            imp.call("POST", U.obj("clip_ids", new ArrayList<Object>(o)), "reels", imp.rid, "order");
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
        Map<String, Object> images = b.get("images") instanceof Map ? U.map(b.get("images")) : target != null ? U.map(target.get("images")) : U.obj();
        if (U.list(images.get("characters")).size() + U.list(images.get("things")).size() < 2) return;
        String tid = b.containsKey("template") ? U.str(b, "template") : target != null && U.truthy(target, "template") ? U.str(target, "template") : U.truthy(imp.reel, "template") ? U.str(imp.reel, "template") : U.str(imp.project, "template");
        Map<String, Object> t0 = Templates.rawTemplate(TemplateNeeds.resolve(tid) == null ? tid : TemplateNeeds.resolve(tid));
        if (t0 == null) return;
        Map<String, Object> tpl = new LinkedHashMap<>(t0), slots = new LinkedHashMap<>(U.map(t0.get("slots")));
        Map<String, Object> ov = b.containsKey("overrides") ? U.map(b.get("overrides")) : target != null ? U.map(target.get("overrides")) : U.obj();
        slots.putAll(ov);
        tpl.put("slots", slots);
        Object cast = b.containsKey("cast") ? b.get("cast") : target != null ? target.get("cast") : null;
        List<Map<String, Object>> found = Overlaps.check(imp.reel, tpl, cast instanceof Map ? U.map(cast) : null, images, imp.newPics);
        int k = 0;
        for (Map<String, Object> o : found) {
            String a = U.str(o, "a"), c = U.str(o, "b");
            Map<String, Object> apart = U.map(o.get("apart")), smaller = U.map(o.get("smaller"));
            String chosen = imp.issue(where + ".overlap[" + k++ + "]", label + " → " + a + " and " + c,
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
    static void sceneTexts(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (s.containsKey("name")) {
            String n = U.str(s, "name").strip();
            if (n.length() > Scenes.MAX_NAME) imp.note(where + ".name", label, "A scene's name is at most " + Scenes.MAX_NAME + " characters: cut to " + Scenes.MAX_NAME + ".");
            b.put("name", n.length() > Scenes.MAX_NAME ? U.head(n, Scenes.MAX_NAME) : n);
        }
        for (String[] t : new String[][]{{"prompt", "" + Scenes.MAX_PROMPT}, {"description", "" + Scenes.MAX_DESCRIPTION}}) if (s.containsKey(t[0])) {
            Object v = s.get(t[0]);
            int max = Integer.parseInt(t[1]);
            if (v != null && !(v instanceof String)) { imp.note(where + "." + t[0], label + " → " + t[0], t[0] + " must be text: left out."); continue; }
            String str = v == null ? "" : (String) v;
            if (str.length() > max) { imp.note(where + "." + t[0], label + " → " + t[0], "Over " + max + " characters: cut to " + max + "."); str = U.head(str, max); }
            b.put(t[0], str);
        }
        for (String k : Scenes.SCENE_KEYS) if (s.containsKey(k)) {
            String bad = s.get(k) == null ? null : Scenes.sceneError(U.obj(k, s.get(k)));
            if (bad != null) imp.note(where + "." + k, label + " → " + k, bad + ": left out.");
            else b.put(k, s.get(k));
        }
    }

    /** Its template (a near name to choose), its slots' blocks (overrides) and its template settings. */
    static void sceneTemplate(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label, Map<String, Object> target) {
        if (s.containsKey("template")) {
            Object v = s.get("template");
            if (v != null && !"".equals(v) && TemplateNeeds.resolve(v) == null) {
                String c = imp.templateIssue(where + ".template", label + " → template", "No template called “" + v + "”.", String.valueOf(v), "Leave it out (the video's template)");
                if (c.startsWith("use:")) b.put("template", c.substring(4));
            } else b.put("template", v);
        }
        if (s.containsKey("overrides")) {
            Object v = s.get("overrides");
            if (v != null && !(v instanceof Map)) imp.note(where + ".overrides", label + " → overrides", "overrides must be {slot: block}: left out.");
            else {
                Map<String, Object> o = new LinkedHashMap<>();
                for (var e : U.map(v).entrySet()) {
                    String bad = TemplateScene.sceneError(U.obj("overrides", U.obj(e.getKey(), e.getValue())));
                    if (bad != null) imp.note(where + ".overrides." + e.getKey(), label + " → " + e.getKey(), bad + ": left out.");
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
                    if (!ImportSceneRefSteps.ownOrAdd(imp, pic, where + ".template_settings." + e.getKey() + "." + k, label + " → " + e.getKey() + " → " + k)) { vals.remove(k); cv.remove(k); }
                    else {
                        ImportSoundSteps.want(imp, pic, "place");   // added to the video's images (as a place: it's a background), unless already its own
                        if (ImportSceneRefSteps.pendingPic(imp, pic) || imp.toLink.containsKey(pic)) cv.remove(k);
                    }
                }
                ts.put(e.getKey(), vals);
                chk.put(e.getKey(), cv);
            }
            if (s.get("template_settings") instanceof Map) s.put("template_settings", ts);
            Map<String, Object> probe = new LinkedHashMap<>(b);
            probe.put("template_settings", s.get("template_settings") instanceof Map ? chk : s.get("template_settings"));
            String bad = TemplateLayerChecks.tweaksError(imp.view, target == null ? new LinkedHashMap<>() : target, probe);
            if (bad != null) imp.note(where + ".template_settings", label + " → template_settings", bad + ": left out.");
            else b.put("template_settings", s.get("template_settings"));
        }
    }
}
