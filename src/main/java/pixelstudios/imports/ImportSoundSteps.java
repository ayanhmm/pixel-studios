package pixelstudios.imports;

import pixelstudios.templates.TemplateElements;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One import: a scene's sounds and voice. */
final class ImportSoundSteps {
    /** Its own cast (its template pop-up → Cast) and sound effects pinned to moments (sounds by name or id); null =
     *  the template's. */
    static void sceneSounds(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label, Map<String, Object> target) {
        if (s.containsKey("cast")) {
            if (s.get("cast") == null) b.put("cast", null);
            else { ImportPictureSteps.dropFlips(imp, s.get("cast"), where, label); String bad = TemplateNeeds.castError(s.get("cast")); if (bad != null) imp.note(where + ".cast", label + " → cast", "Its cast: " + bad + ": left out."); else b.put("cast", s.get("cast")); }
        }
        if (s.containsKey("elements")) {   // its own background elements (its template pop-up → Background → Elements); null = the template's
            if (s.get("elements") == null) b.put("elements", null);
            else {
                List<String> bad = new ArrayList<>();
                List<Object> els = ImportRefs.elementsIn(s.get("elements"), false, TemplateElements.MAX_ELEMENTS, bad);
                for (String x : bad) imp.note(where + ".elements", label + " → elements", "Its background elements: " + x + ".");
                if (els != null) {   // (2026-12-01) only the video's or project's ready elements (or ones the owner adds to the video now)
                    List<Object> kept = new ArrayList<>();
                    int i = 0;
                    // its template's own elements count too: the file's, else the scene's own, else the video's (as the
                    // server checks it; code review 2026-12-02 #20f: an existing scene's own template was skipped)
                    Object tref = s.get("template") != null ? TemplateNeeds.resolve(s.get("template"))
                            : target != null && U.truthy(target, "template") ? U.str(target, "template") : Records.effective(imp.project, imp.view).get("template");
                    List<Map<String, Object>> tplEls = U.maps(U.map(Templates.rawTemplate(String.valueOf(tref))).get("elements"));
                    for (Map<String, Object> e : U.maps(els)) {
                        i++;
                        if (TemplateElements.ownElement(imp.view, imp.project, e) || TemplateElements.sameEl(imp.elsToAdd, e) || TemplateElements.sameEl(imp.elsAdded, e) || TemplateElements.sameEl(tplEls, e)) { kept.add(e); continue; }
                        String blk = U.str(Templates.block(U.str(e, "element")), "name"), pic = U.truthy(e, "image") ? U.str(Store.IMAGES.get(U.str(e, "image")), "name") : "no picture";
                        if (imp.issue(where + ".elements[" + (i - 1) + "].own", label + " → elements → " + blk, "“" + blk + " · " + pic + "” isn't one of this video's or its project's ready elements (Components → Elements): a scene only shows those.", "add",
                                "add", "Add it to this video's Components → Elements", "skip", "Leave it out of this scene").equals("add")) {
                            Map<String, Object> ready = new LinkedHashMap<>(e);
                            ready.remove("carry");
                            String nm = blk + (U.truthy(e, "image") ? " · " + pic : "");
                            ready.put("name", nm.length() > 80 ? U.head(nm, 80) : nm);
                            imp.elsToAdd.add(ready);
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
                String id = ImportFileSteps.audio(imp, U.str(x, "audio"), where + ".voice_more[" + k + "].audio", label + " → voice_more → " + U.str(x, "audio"), "voice");
                k++;
                if (id == null) continue;
                Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", id);
                Map<String, Object> au = Store.AUDIO.get(id);
                if (au != null && U.num(au, "duration") > 0) o.put("duration", U.round3(U.num(au, "duration")));
                l.add(o);
            }
            String bad = VoiceMore.error(l, true);
            if (bad != null) imp.note(where + ".voice_more", label + " → voice_more", "Its voice pieces: " + bad + ": left out."); else if (!l.isEmpty()) b.put("voice_more", l);
        } else if (s.containsKey("voice_more") && s.get("voice_more") != null) imp.note(where + ".voice_more", label + " → voice_more", "voice_more must be a list of {audio, start, offset?, text?}: left out.");
        if (!s.containsKey("sfx")) return;
        if (s.get("sfx") == null) { b.put("sfx", null); return; }
        if (!(s.get("sfx") instanceof List)) { imp.note(where + ".sfx", label + " → sfx", "sfx must be a list of {audio, when, offset?, volume?}: left out."); return; }
        List<Object> l = new ArrayList<>();
        int k = 0;
        for (Map<String, Object> x : U.maps(s.get("sfx"))) {
            String id = ImportFileSteps.audio(imp, U.str(x, "audio"), where + ".sfx[" + k + "].audio", label + " → sfx → " + U.str(x, "audio"), "effect");
            k++;
            if (id == null) continue;
            Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", id); l.add(o);
        }
        String bad = TemplateElements.sfxError(l);
        if (bad != null) imp.note(where + ".sfx", label + " → sfx", "Its sounds: " + bad + ": left out."); else b.put("sfx", l);
    }

    /** Who speaks it: "" (the project's default voice), "same" (the scene before's) or one of the project's voices by name or id. */
    static void sceneVoice(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (!s.containsKey("voice_pick")) return;
        String vp = s.get("voice_pick") == null ? "" : String.valueOf(s.get("voice_pick")).strip();
        if (vp.isEmpty() || vp.equals("same")) { b.put("voice_pick", vp); return; }
        // the video's own voices, then the project's (the one being read: a project import's isn't in the studio yet)
        List<Map<String, Object>> docVoices = ImportVideoSteps.docVoices(imp) != null ? U.maps(ImportVideoSteps.docVoices(imp)) : U.maps(imp.reel.get("voices"));
        Map<String, Object> v = java.util.stream.Stream.concat(docVoices.stream(), U.maps(imp.project.get("voices")).stream()).filter(x -> U.str(x, "id").equals(vp) || U.str(x, "name").equalsIgnoreCase(vp)).findFirst().orElse(null);
        if (v == null) imp.note(where + ".voice_pick", label + " → voice_pick", "Neither the video nor its project has a voice called “" + vp + "” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.");
        else if (U.truthy(v, "id")) b.put("voice_pick", U.str(v, "id"));
    }

    /** A picture a scene uses that isn't one of the video's or project's images yet: added to the video's. */
    static void want(ImportRun.Run imp, String libraryId, String kind) { if (Store.IMAGES.containsKey(libraryId) && !imp.linked.contains(libraryId)) imp.toLink.putIfAbsent(libraryId, kind); }

    /** What a scene's Images name: a card (the video's or its project's, or one this document adds, by name or by
     *  the id the document gives it), even before it has its picture; else one of your images (as picture()). */
    static String scenePic(ImportRun.Run imp, String ref, String id, String where) {
        String r = ref.strip(), low = r.toLowerCase(Locale.ROOT);
        if (Store.IMAGES.containsKey(r) && imp.item(r) == null) return r;
        String card = ImportFileSteps.itemId(imp, r);
        if (card == null && imp.docIds.containsKey(low)) card = imp.itemIds.get(imp.docIds.get(low));
        if (card != null) return card;
        return ImportFileSteps.picture(imp, r, id, where);
    }
    /** The Catalog videos and ready elements the owner chose to add: onto the video before its scenes use them. */
    static void linkOthers(ImportRun.Run imp) {
        for (String v : new ArrayList<>(imp.vidsToAdd)) {
            imp.vidsToAdd.remove(v); imp.vidsAdded.add(v);
            imp.summary.merge("videos_added", 1L, (a, b) -> ((Number) a).longValue() + 1);
            String nm = U.str(Store.VIDEOS.get(v), "name");
            if (imp.apply) imp.call("POST", U.obj("video", v, "name", nm.isEmpty() ? "Video" : nm.length() > 60 ? U.head(nm, 60) : nm), "reels", imp.rid, "videos");
        }
        if (imp.elsToAdd.isEmpty()) return;
        imp.summary.merge("elements_added", (long) imp.elsToAdd.size(), (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        if (imp.apply) {
            Map<String, Object> now = Store.REELS.getOrDefault(imp.rid, imp.reel);
            List<Object> all = new ArrayList<>(U.list(now.get("elements")));
            all.addAll(imp.elsToAdd);
            imp.call("POST", U.obj("elements", all), "reels", imp.rid);
        }
        imp.elsAdded.addAll(imp.elsToAdd); imp.elsToAdd.clear();
    }
}
