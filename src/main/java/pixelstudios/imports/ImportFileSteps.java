package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One import: linking pictures, and fetching pictures and audio. */
final class ImportFileSteps {
    static void linkImages(ImportRun.Run imp) {
        for (var e : new ArrayList<>(imp.toLink.entrySet())) {
            imp.toLink.remove(e.getKey());
            if (imp.linked.contains(e.getKey())) continue;
            imp.linked.add(e.getKey());
            imp.summary.merge(ImportKeys.IMAGES_ADDED, 1L, (a, b) -> ((Number) a).longValue() + 1);
            if (!imp.apply) continue;
            Map<String, Object> img = Store.IMAGES.get(e.getKey());
            String name = img == null ? e.getKey() : Util.str(img, Keys.NAME);
            Map<String, Object> got = ImportRun.Run.answer(imp.call("POST", Util.obj(Keys.KIND, e.getValue(), Keys.NAME, name.length() > 60 ? Util.head(name, 60) : name, Keys.NOTES, ""), "reels", imp.rid, "images"));
            if (got != null) imp.call("POST", Util.obj(Keys.FROM_IMAGE, e.getKey()), "reels", imp.rid, "images", Util.str(got, Keys.ID), "image");
        }
    }

    /** One of the video's or project's images by name or id, or null. */
    static String itemId(ImportRun.Run imp, String ref) {
        String r = ref.strip();
        if (imp.item(r) != null) return r;
        return imp.itemIds.get(r.toLowerCase(Locale.ROOT));
    }

    /** A picture from your images (Catalog → Images) by id or name (or a video's or project's image by name); the
     *  library id, "none" (keep it without a picture), "skip-item" (leave it out), or null (nothing to use). */
    static String picture(ImportRun.Run imp, String ref, String id, String where) {
        String r = ref.strip();
        if (Store.IMAGES.containsKey(r)) return r;
        List<String> exact = new ArrayList<>(), near = new ArrayList<>();
        for (var e : Store.IMAGES.entrySet()) {
            String n = Util.str(e.getValue(), Keys.NAME);
            if (n.equals(r)) exact.add(e.getKey());
            else if (n.equalsIgnoreCase(r) || ImportRun.Run.sameSlug(n, r)) near.add(e.getKey());
        }
        if (exact.size() == 1) return exact.get(0);
        if (exact.isEmpty() && near.size() == 1) return near.get(0);
        String item = itemId(imp, r);   // a video's or project's image by name: its picture
        if (item != null) { Map<String, Object> x = imp.item(item); if (x != null && Util.truthy(x, Keys.LIBRARY)) return Util.str(x, Keys.LIBRARY); }   // (a "new:" one is a project image still to be made)
        List<String> cands = new ArrayList<>(exact.isEmpty() ? near : exact);
        if (cands.isEmpty()) for (var e : Store.IMAGES.entrySet()) {   // the start of the name, or a word of it
            String n = ImportRun.Run.slug(Util.str(e.getValue(), Keys.NAME)), s = ImportRun.Run.slug(r);
            if (!s.isEmpty() && (n.startsWith(s) || s.startsWith(n) && n.length() >= 3 || n.contains(s) && s.length() >= 4)) cands.add(e.getKey());
            if (cands.size() >= 4) break;
        }
        List<String> opts = new ArrayList<>();
        for (String c : cands.subList(0, Math.min(4, cands.size()))) { opts.add(c); opts.add("Use “" + Util.str(Store.IMAGES.get(c), Keys.NAME) + "”"); }
        boolean isItem = id.matches("images\\[\\d+]\\.picture");
        opts.add(isItem ? "none" : "skip");
        opts.add(isItem ? "Add it without a picture (pick or make one later)" : "Leave it out");
        if (isItem) { opts.add("skip-item"); opts.add("Leave this image out"); }
        String dflt = exact.size() > 1 ? cands.get(0) : isItem ? "none" : "skip";
        String c = imp.issue(id, where, exact.size() > 1 ? "Several of your images are called “" + r + "”: the first is used unless you pick another."
                : "There's no picture “" + r + "” in your images (Catalog → Images).", dflt, opts.toArray(new String[0]));
        return c.equals("skip") ? null : c;
    }

    /** The keys a sound track or the background music may name its sound with: track is the format's own, the others are what writers use. */
    static final List<String> SOUND_NAMES = List.of(Keys.TRACK, Keys.ID, Keys.AUDIO);

    /** (2026-12-24, found in Auto-pilot's videos: {"audio": "aud-…"} was read as “null”, so the video lost its music) the sound a track names, or "". */
    static String soundNamed(Map<String, Object> m) {
        for (String k : SOUND_NAMES) if (m.get(k) != null && !String.valueOf(m.get(k)).isBlank()) return String.valueOf(m.get(k));
        return "";
    }

    static void dropSoundNames(Map<String, Object> m) { for (String k : SOUND_NAMES) m.remove(k); }

    /** Your audio by id or name; null (with an issue) when there's none. */
    static String audio(ImportRun.Run imp, String ref, String id, String where, String kind) {
        String r = ref.strip();
        if (r.isEmpty()) { imp.note(id, where, "It names no sound: give track, a sound's name or id (Catalog → Audios): left out."); return null; }
        if (Store.AUDIO.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (var e : Store.AUDIO.entrySet()) if (Util.str(e.getValue(), Keys.NAME).equalsIgnoreCase(r) || ImportRun.Run.sameSlug(Util.str(e.getValue(), Keys.NAME), r)) hits.add(e.getKey());
        if (hits.size() == 1) return hits.get(0);
        List<String> opts = new ArrayList<>();
        if (hits.isEmpty()) for (var e : Store.AUDIO.entrySet()) {
            if (!kind.isEmpty() && !kind.equals(Util.str(e.getValue(), Keys.KIND).isEmpty() ? "music" : Util.str(e.getValue(), Keys.KIND))) continue;
            String n = ImportRun.Run.slug(Util.str(e.getValue(), Keys.NAME));
            if (!ImportRun.Run.slug(r).isEmpty() && (n.contains(ImportRun.Run.slug(r)) || ImportRun.Run.slug(r).contains(n) && n.length() >= 3)) hits.add(e.getKey());
            if (hits.size() >= 4) break;
        }
        for (String h : hits.subList(0, Math.min(4, hits.size()))) { opts.add(h); opts.add("Use “" + Util.str(Store.AUDIO.get(h), Keys.NAME) + "”"); }
        opts.add("skip"); opts.add("Leave it out");
        // (2026-12-24) one near name only ("Question 1" for "Question 1 (Kenney)"): that one is used unless you pick otherwise (never a voice: another scene's words)
        boolean near = hits.size() == 1 && !kind.equals("voice");
        String dflt = near ? hits.get(0) : "skip";
        String c = imp.issue(id, where, hits.size() > 1 && Store.AUDIO.values().stream().filter(x -> Util.str(x, Keys.NAME).equalsIgnoreCase(r)).count() > 1
                ? "Several of your sounds are called “" + r + "”: pick one." : "There's no sound “" + r + "” in your audio (Catalog → Audios)." + (near ? " The one with nearly that name is used unless you pick otherwise." : ""), dflt, opts.toArray(new String[0]));
        return c.equals("skip") ? null : c;
    }
}
