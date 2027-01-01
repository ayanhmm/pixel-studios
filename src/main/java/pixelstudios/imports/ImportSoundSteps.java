package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.templates.TemplateElements;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.Util;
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
        if (s.containsKey(Keys.CAST)) {
            if (s.get(Keys.CAST) == null) b.put(Keys.CAST, null);
            else { ImportPictureSteps.dropFlips(imp, s.get(Keys.CAST), where, label); String bad = TemplateNeeds.castError(s.get(Keys.CAST)); if (bad != null) imp.note(where + ".cast", label + " → cast", "Its cast: " + bad + ": left out."); else b.put(Keys.CAST, s.get(Keys.CAST)); }
        }
        if (s.containsKey(Keys.ELEMENTS)) {   // its own background elements (its template pop-up → Background → Elements); null = the template's
            if (s.get(Keys.ELEMENTS) == null) b.put(Keys.ELEMENTS, null);
            else {
                List<String> bad = new ArrayList<>();
                List<Object> els = ImportRefs.elementsIn(s.get(Keys.ELEMENTS), false, TemplateElements.MAX_ELEMENTS, bad);
                for (String x : bad) imp.note(where + ".elements", label + " → elements", "Its background elements: " + x + ".");
                if (els != null) {   // (2026-12-01) only the video's or project's ready elements (or ones the owner adds to the video now)
                    List<Object> kept = new ArrayList<>();
                    int i = 0;
                    // its template's own elements count too: the file's, else the scene's own, else the video's (as the
                    // server checks it; code review 2026-12-02 #20f: an existing scene's own template was skipped)
                    Object tref = s.get(Keys.TEMPLATE) != null ? TemplateNeeds.resolve(s.get(Keys.TEMPLATE))
                            : target != null && Util.truthy(target, Keys.TEMPLATE) ? Util.str(target, Keys.TEMPLATE) : Records.effective(imp.project, imp.view).get(Keys.TEMPLATE);
                    List<Map<String, Object>> tplEls = Util.maps(Util.map(Templates.rawTemplate(String.valueOf(tref))).get(Keys.ELEMENTS));
                    for (Map<String, Object> e : Util.maps(els)) {
                        i++;
                        if (TemplateElements.ownElement(imp.view, imp.project, e) || TemplateElements.sameEl(imp.elsToAdd, e) || TemplateElements.sameEl(imp.elsAdded, e) || TemplateElements.sameEl(tplEls, e)) { kept.add(e); continue; }
                        String blk = Util.str(Templates.block(Util.str(e, Keys.ELEMENT)), Keys.NAME), pic = Util.truthy(e, Keys.IMAGE) ? Util.str(Store.IMAGES.get(Util.str(e, Keys.IMAGE)), Keys.NAME) : "no picture";
                        if (imp.issue(where + ".elements[" + (i - 1) + "].own", label + " → elements → " + blk, "“" + blk + " · " + pic + "” isn't one of this video's or its project's ready elements (Components → Elements): a scene only shows those.", "add",
                                "add", "Add it to this video's Components → Elements", "skip", "Leave it out of this scene").equals("add")) {
                            Map<String, Object> ready = new LinkedHashMap<>(e);
                            ready.remove(Keys.CARRY);
                            String nm = blk + (Util.truthy(e, Keys.IMAGE) ? " · " + pic : "");
                            ready.put(Keys.NAME, nm.length() > 80 ? Util.head(nm, 80) : nm);
                            imp.elsToAdd.add(ready);
                            kept.add(e);
                        }
                    }
                    b.put(Keys.ELEMENTS, kept);
                }
            }
        }
        if (s.get(Keys.VOICE_MORE) instanceof List<?> vm) {   // (2026-12-08) its voice pieces after the first, their audio by name or id
            List<Object> l = new ArrayList<>();
            int k = 0;
            for (Map<String, Object> x : Util.maps(vm)) {
                String id = ImportFileSteps.audio(imp, Util.str(x, Keys.AUDIO), where + ".voice_more[" + k + "].audio", label + " → voice_more → " + Util.str(x, Keys.AUDIO), "voice");
                k++;
                if (id == null) continue;
                Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, id);
                Map<String, Object> au = Store.AUDIO.get(id);
                if (au != null && Util.num(au, Keys.DURATION) > 0) o.put(Keys.DURATION, Util.round3(Util.num(au, Keys.DURATION)));
                l.add(o);
            }
            String bad = VoiceMore.error(l, true);
            if (bad != null) imp.note(where + ".voice_more", label + " → voice_more", "Its voice pieces: " + bad + ": left out."); else if (!l.isEmpty()) b.put(Keys.VOICE_MORE, l);
        } else if (s.containsKey(Keys.VOICE_MORE) && s.get(Keys.VOICE_MORE) != null) imp.note(where + ".voice_more", label + " → voice_more", "voice_more must be a list of {audio, start, offset?, text?}: left out.");
        emotionRecordings(imp, b, where, label);
        if (!s.containsKey(Keys.SFX)) return;
        if (s.get(Keys.SFX) == null) { b.put(Keys.SFX, null); return; }
        if (!(s.get(Keys.SFX) instanceof List)) { imp.note(where + ".sfx", label + " → sfx", "sfx must be a list of {audio, when, offset?, volume?}: left out."); return; }
        List<Object> l = new ArrayList<>();
        int k = 0;
        for (Map<String, Object> x : Util.maps(s.get(Keys.SFX))) {
            String id = ImportFileSteps.audio(imp, Util.str(x, Keys.AUDIO), where + ".sfx[" + k + "].audio", label + " → sfx → " + Util.str(x, Keys.AUDIO), "effect");
            k++;
            if (id == null) continue;
            Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, id); l.add(o);
        }
        String bad = TemplateElements.sfxError(l);
        if (bad != null) imp.note(where + ".sfx", label + " → sfx", "Its sounds: " + bad + ": left out."); else b.put(Keys.SFX, l);
    }

    /** (2027-01-01) The recordings the scene's and its lines' emotions are borrowed from, by name or id ("vs-…": a voice sample). One that isn't here is left out. */
    private static void emotionRecordings(ImportRun.Run imp, Map<String, Object> b, String where, String label) {
        if (b.get(Keys.EMOTION_SAMPLE) instanceof String ref && !ref.isBlank()) b.put(Keys.EMOTION_SAMPLE, recording(imp, ref, where + ".emotion_sample", label));
        if (!(b.get(Keys.LINES) instanceof List<?> ls) || Util.maps(ls).stream().noneMatch(x -> Util.truthy(x, Keys.EMOTION_SAMPLE))) return;
        List<Object> out = new ArrayList<>();
        for (Object l : ls) {
            if (!(l instanceof Map<?, ?> m) || !Util.truthy(Util.map(m), Keys.EMOTION_SAMPLE)) { out.add(l); continue; }
            Map<String, Object> o = new LinkedHashMap<>(Util.map(m));
            String id = recording(imp, Util.str(o, Keys.EMOTION_SAMPLE), where + ".lines[" + out.size() + "].emotion_sample", label);
            if (id == null) o.remove(Keys.EMOTION_SAMPLE); else o.put(Keys.EMOTION_SAMPLE, id);
            out.add(o);
        }
        b.put(Keys.LINES, out);
    }

    private static String recording(ImportRun.Run imp, String ref, String id, String label) {
        return pixelstudios.catalog.VoiceSamples.names(ref) ? ref : ImportFileSteps.audio(imp, ref, id, label + " → emotion recording → " + ref, "voice");
    }

    /** Who speaks it: "" (the project's default voice), "same" (the scene before's) or one of the project's voices by name or id. */
    static void sceneVoice(ImportRun.Run imp, Map<String, Object> s, Map<String, Object> b, String where, String label) {
        if (!s.containsKey(Keys.VOICE_PICK)) return;
        String vp = s.get(Keys.VOICE_PICK) == null ? "" : String.valueOf(s.get(Keys.VOICE_PICK)).strip();
        if (vp.isEmpty() || vp.equals("same")) { b.put(Keys.VOICE_PICK, vp); return; }
        // the video's own voices, then the project's (the one being read: a project import's isn't in the studio yet)
        List<Map<String, Object>> docVoices = ImportVideoSteps.docVoices(imp) != null ? Util.maps(ImportVideoSteps.docVoices(imp)) : Util.maps(imp.reel.get(Keys.VOICES));
        Map<String, Object> v = java.util.stream.Stream.concat(docVoices.stream(), Util.maps(imp.project.get(Keys.VOICES)).stream()).filter(x -> Util.str(x, Keys.ID).equals(vp) || Util.str(x, Keys.NAME).equalsIgnoreCase(vp)).findFirst().orElse(null);
        if (v == null) imp.note(where + ".voice_pick", label + " → voice_pick", "Neither the video nor its project has a voice called “" + vp + "” (the video's Setup → Voice, or the project's page → Default settings → Voice): it speaks with the default voice.");
        else if (Util.truthy(v, Keys.ID)) b.put(Keys.VOICE_PICK, Util.str(v, Keys.ID));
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
            imp.summary.merge(ImportKeys.VIDEOS_ADDED, 1L, (a, b) -> ((Number) a).longValue() + 1);
            String nm = Util.str(Store.VIDEOS.get(v), Keys.NAME);
            if (imp.apply) imp.call("POST", Util.obj(Keys.VIDEO, v, Keys.NAME, nm.isEmpty() ? "Video" : nm.length() > 60 ? Util.head(nm, 60) : nm), "reels", imp.rid, "videos");
        }
        if (imp.elsToAdd.isEmpty()) return;
        imp.summary.merge(ImportKeys.ELEMENTS_ADDED, (long) imp.elsToAdd.size(), (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        if (imp.apply) {
            Map<String, Object> now = Store.REELS.getOrDefault(imp.rid, imp.reel);
            List<Object> all = new ArrayList<>(Util.list(now.get(Keys.ELEMENTS)));
            all.addAll(imp.elsToAdd);
            imp.call("POST", Util.obj(Keys.ELEMENTS, all), "reels", imp.rid);
        }
        imp.elsAdded.addAll(imp.elsToAdd); imp.elsToAdd.clear();
    }
}
