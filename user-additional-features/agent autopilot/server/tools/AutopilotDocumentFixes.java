package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import static pixelstudios.addons.autopilot.tools.AutopilotTools.*;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.ImageWarnings;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Auto-pilot: checks and small repairs of a video document a model wrote. */
public final class AutopilotDocumentFixes {
    private AutopilotDocumentFixes() {}

    /*
     * (2026-12-09, owner: "make sure the agent has all the resources and proper instructions to write a complete script
     * utilizing all of the resources") Everything a video document can name, in short lines: templates and blocks, the
     * project's voice cards and the voice emotions, movements and movable aspects, the Catalog's pictures (3D, rigged,
     * variants), sounds and music, background videos, watermarks, generators and the models on this Mac.
     */
    /** A Catalog picture that looks like an emoji: the "(bold)" glow props (tag bold). The owner dislikes them in videos (2026-12-09). */
    public static boolean icon(Map<String, Object> x) {
        return Util.list(x.get(Keys.TAGS)).contains("bold") || Util.str(x, Keys.NAME).matches("(?s).*\\((moving, )?bold\\)\\s*");
    }

    /**
     * (2026-12-09, found testing: the writing model gave a voice the model "lm-goonj", not the goonj model's id) A voices
     * entry whose model isn't a voice model's id gets the voice model its words name (goonj, kokoro…), else the first one.
     * Returns a note for the draft's line ("" when nothing changed).
     */
    public static String fixVoiceModels(Map<String, Object> doc) {
        List<Map<String, Object>> voices = Util.maps(doc.get(Keys.VOICES));
        if (voices.isEmpty()) return "";
        List<Map<String, Object>> vm = new ArrayList<>();
        try {
            for (Map<String, Object> m : Util.maps(Util.map(api("GET", null, Map.of(Keys.LIGHT, "1"), "state").body()).get(Keys.LOCAL_MODELS))) if (Util.str(m, Keys.ROLE).equals("voice")) vm.add(m);
        } catch (IOException e) { return ""; }
        if (vm.isEmpty()) return "";
        List<String> fixed = new ArrayList<>();
        for (Map<String, Object> v : voices) {
            String given = Util.str(v, Keys.MODEL);
            if (vm.stream().anyMatch(m -> Util.str(m, Keys.ID).equals(given))) continue;
            Map<String, Object> pick = vm.get(0);
            for (String w : given.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+"))
                if (w.length() > 2 && !w.equals("lm")) for (Map<String, Object> m : vm) if (Util.str(m, Keys.NAME).toLowerCase(java.util.Locale.ROOT).contains(w)) { pick = m; break; }
            v.put(Keys.MODEL, Util.str(pick, Keys.ID));
            fixed.add("“" + Util.str(v, Keys.NAME) + "” " + (given.isBlank() ? "(none)" : given) + " → " + Util.str(pick, Keys.ID));
        }
        return fixed.isEmpty() ? "" : " Voice models corrected to real ones: " + String.join(", ", fixed) + ".";
    }

    static final List<String> CAST_KEYS = List.of("x", "lift", "size", "faces", "talks", "lipsync", "delay", "block", "settings", "moves", "enter", "exit", "path", "turn", "tilt", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose");

    /**
     * (2026-12-09, found testing: one wrong field — "name", an action like "talk" in moves, a "hide" that wasn't a list —
     * made the studio leave a scene's whole cast out, so nobody moved) keeps each cast character's good parts: drops keys
     * the studio doesn't know, moves that aren't movements made of steps, and a hide that isn't a short list of names.
     * Returns a note ("" when nothing changed).
     */
    public static String cleanCasts(Map<String, Object> doc) {
        List<String> dropped = new ArrayList<>();
        boolean wrongMove = false;
        int i = 0;
        for (Map<String, Object> sc : Util.maps(doc.get(Keys.SCENES))) {
            i++;
            for (Map<String, Object> m : Util.maps(Util.map(sc.get(Keys.CAST)).get(Keys.CHARACTERS))) {
                String asked = Util.str(m, "move").strip();   // (2026-12-24) a thing's word (move) on a character: the movement it names goes in moves
                if (!asked.isEmpty()) {
                    String id = movementNamed(asked);
                    if (id.isEmpty()) wrongMove = true;
                    else { List<Object> ms = new ArrayList<>(Util.list(m.get(Keys.MOVES))); if (!ms.contains(id)) ms.add(id); m.put(Keys.MOVES, ms); m.remove("move"); }
                }
                for (String k : new ArrayList<>(m.keySet())) if (!CAST_KEYS.contains(k)) { m.remove(k); dropped.add(i + ":" + k); }
                if (m.containsKey(Keys.MOVES)) {
                    List<Object> keep = new ArrayList<>();
                    for (Object given : Util.list(m.get(Keys.MOVES))) {
                        String byName = Movements.get(String.valueOf(given)) == null ? movementNamed(String.valueOf(given)) : "";   // (2026-12-24) "Nod while talking", "head bob"
                        Object mv = byName.isEmpty() ? given : byName;
                        Map<String, Object> found = Movements.get(String.valueOf(mv));
                        if (found != null && !Util.truthy(found, Keys.ACTION)) keep.add(mv);
                        else { dropped.add(i + ":move " + mv); wrongMove = true; if (found != null && Util.str(found, Keys.ID).equals("talk")) m.put(Keys.TALKS, true); }
                    }
                    if (keep.isEmpty()) m.remove(Keys.MOVES); else m.put(Keys.MOVES, keep);
                }
                if (m.containsKey(Keys.HIDE) && !(m.get(Keys.HIDE) instanceof List<?> h && h.size() <= 40 && h.stream().allMatch(o -> o instanceof String))) { m.remove(Keys.HIDE); dropped.add(i + ":hide"); }
            }
        }
        return dropped.isEmpty() ? "" : " Cast fields the studio doesn't take were dropped so the casts stay (scene:field): " + String.join(", ", dropped.subList(0, Math.min(20, dropped.size()))) + "."
                + (wrongMove ? MOVES_SHAPE : "");
    }

    /** (2026-12-24, found testing: a writer tried "breathe", then "breathing", in six rewrites, never told what is right) how a character is given a movement. */
    public static final String MOVES_SHAPE = " A character moves with a list of movement ids, never a word: \"moves\": [\"m-head-bob\"] or [\"m-arm-swing\"] (its face: m-face-smile, m-face-worried, m-face-surprised, m-face-angry), or holds a \"pose\": \"pose-point\" (pose-pray, pose-hands-on-hips, pose-fight, pose-sit); search_studio source movements finds more. The one speaking has \"talks\": true.";

    /** The id of the one movement made of steps called this (its id or name, whatever its capitals), or "". */
    static String movementNamed(String word) {
        String w = word.strip().toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s_-]+", " "), hit = "";
        for (Map<String, Object> m : Util.maps(Movements.list())) {
            if (Util.truthy(m, Keys.ACTION)) continue;
            String id = Util.str(m, Keys.ID), name = Util.str(m, Keys.NAME).toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s_-]+", " ");
            if (!name.equals(w) && !id.replace('-', ' ').equalsIgnoreCase(w)) continue;
            if (!hit.isEmpty()) return "";   // two of that name: not a guess
            hit = id;
        }
        return hit;
    }

    /**
     * (2026-12-24, found in the owner's videos: a statue with y: 5 was cut off at the top of the picture) a thing's x and y are
     * its middle, in percent of the frame; one placed so that a good part of it is outside goes back to where the scene's
     * template puts it (its y), or in from the side (its x). Returns a note ("" when nothing changed). tall: a vertical video.
     */
    public static String keepOnScreen(Map<String, Object> doc, boolean tall) {
        List<String> moved = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : Util.maps(doc.get(Keys.SCENES))) {
            i++;
            for (Map<String, Object> t : Util.maps(Util.map(Util.map(sc.get(Keys.CAST)).get(Keys.THINGS)).get(Keys.ITEMS))) {
                if (!Util.map(t.get(Keys.PATH)).isEmpty()) continue;   // it travels: starting outside is meant
                double w = t.get(Keys.SIZE) instanceof Number n ? n.doubleValue() : 30, h = tall ? w * 9 / 16 : w * 16 / 9;
                if (t.get(Keys.Y) instanceof Number y && (y.doubleValue() - h / 2 < -h * 0.2 || y.doubleValue() + h / 2 > 100 + h * 0.2)) { t.remove(Keys.Y); moved.add(i + ":y " + y); }
                if (t.get(Keys.X) instanceof Number x && (x.doubleValue() - w / 2 < -w * 0.25 || x.doubleValue() + w / 2 > 100 + w * 0.25)) {
                    double in = Math.max(w / 2, Math.min(100 - w / 2, x.doubleValue()));
                    t.put(Keys.X, w >= 100 ? 50 : Math.round(in)); moved.add(i + ":x " + x);
                }
            }
        }
        return moved.isEmpty() ? "" : " Things placed partly outside the picture were brought back in (scene:what; x and y are the thing's middle, in percent): " + String.join(", ", moved.subList(0, Math.min(12, moved.size()))) + ".";
    }

    /** (2026-12-24) The Catalog pictures a document uses whose drawing comes out black (the studio's own warning), at most 8. */
    public static List<String> brokenIn(Map<String, Object> doc) {
        String text = Json.write(doc);
        List<String> out = new ArrayList<>();
        try {
            for (Map<String, Object> x : Util.maps(Util.map(api("GET", null, Map.of(Keys.LIGHT, "1"), "state").body()).get(Keys.IMAGES)))
                if (broken(x) && out.size() < 8 && (text.contains("\"" + Util.str(x, Keys.ID) + "\"") || text.contains("\"" + Util.str(x, Keys.NAME).replace("\"", "\\\"") + "\""))) out.add("“" + Util.str(x, Keys.NAME) + "” (" + Util.str(x, Keys.ID) + ")");
        } catch (IOException e) { return out; }
        return out;
    }

    /** Whether a Catalog picture, as /state gives it, carries the warning that it is drawn black. */
    public static boolean broken(Map<String, Object> x) {
        return Util.maps(x.get("warnings")).stream().anyMatch(w -> Util.str(w, Keys.KIND).equals(ImageWarnings.DRAWN_BLACK));
    }

    /** The issues whose fix loses something (no choices, "left out"), as "where: problem" lines, at most 15. */
    public static List<String> lossy(Map<String, Object> body) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> i : Util.maps(body.get(Keys.ISSUES)))
            if (Util.list(i.get(Keys.CHOICES)).isEmpty() && Util.str(i, Keys.PROBLEM).contains("left out") && out.size() < 15) out.add(Util.str(i, Keys.WHERE) + ": " + Util.cut(Util.str(i, Keys.PROBLEM), 300));
        return out;
    }

    /* (2026-12-09, found testing) scenes that show characters but give none of them a movement or pose: a note for the draft's line. */
    /** The exact shape of a cover and covers in a video document (checked by a test against the studio's own check). */
    public static final String COVER_EXAMPLE = "\"cover\": {\"way\": \"layout\", \"size\": {\"w\": 1080, \"h\": 1920}, \"title\": \"The words on it\", \"layout\": {\"bg\": \"frame\", \"dim\": 30, "
            + "\"title\": {\"x\": 50, \"y\": 20, \"w\": 80, \"size\": 10, \"color\": \"#ffffff\", \"outline\": \"#000000\", \"caps\": true}, \"chars\": []}}, "
            + "\"covers\": [{\"name\": \"Square\", \"way\": \"layout\", \"size\": {\"w\": 1080, \"h\": 1080}, \"layout\": {\"bg\": \"frame\", \"dim\": 30, "
            + "\"title\": {\"x\": 50, \"y\": 20, \"w\": 80, \"size\": 10, \"color\": \"#ffffff\"}, \"chars\": []}}]";

    /** The import check's notes about the cover or covers ("where: problem"): a wrong one is left out whole, and the video keeps none. */
    public static List<String> coverIssues(Map<String, Object> check) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> i : Util.maps(check.get(Keys.ISSUES)))
            if (List.of("cover", "covers").contains(Util.str(i, Keys.WHERE)) && out.size() < 4) out.add(Util.str(i, Keys.WHERE) + ": " + Util.cut(Util.str(i, Keys.PROBLEM), 200));
        return out;
    }

    /** For an update: the cover or covers the check would leave out, with the exact shape ("" when none). */
    public static String coverLeftOut(Map<String, Object> check) {
        List<String> bad = coverIssues(check);
        return bad.isEmpty() ? "" : " The studio would leave out the cover design you wrote (" + String.join(" | ", bad) + "). Exact shape, every part needed (size {w, h} in pixels, 200 to 4096): {" + COVER_EXAMPLE + "}.";
    }

    /** (2026-12-09, owner: write covers too) a note when the cover maker is installed and the document has no cover or covers. */
    public static String coverNote(Map<String, Object> doc) { return coverNote(doc, Map.of()); }

    /**
     * (2026-12-15, found supervising a run: a cover without size {w, h} passed this check, the studio's import then left it
     * out, and the video was made with none) also a cover or covers the import check says it leaves out counts as missing; the
     * note gives the exact shape.
     */
    public static String coverNote(Map<String, Object> doc, Map<String, Object> check) {
        if (!AddOns.has("cover-maker")) return "";
        List<String> bad = coverIssues(check);
        boolean cover = doc.get(AutopilotKeys.COVER) instanceof Map<?, ?> m && !m.isEmpty() && bad.stream().noneMatch(x -> x.startsWith("cover:")),
                more = !Util.list(doc.get(AutopilotKeys.COVERS)).isEmpty() && bad.stream().noneMatch(x -> x.startsWith("covers:"));
        if (cover && more) return "";
        return " It has no " + (!cover ? "cover" : "") + (!cover && !more ? " and no " : "") + (!more ? "covers (one or two more)" : "") + " the studio can keep"
                + (bad.isEmpty() ? "" : " (its check says: " + String.join(" | ", bad) + ")") + ": add "
                + (!cover ? "cover" : "") + (!cover && !more ? " and " : "") + (!more ? "covers" : "") + " (the cover design) so every video has its thumbnails. Exact shape, every part needed (size {w, h} in pixels, 200 to 4096): {" + COVER_EXAMPLE + "}.";
    }

    public static String stillCharacters(Map<String, Object> doc) {
        List<String> still = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : Util.maps(doc.get(Keys.SCENES))) {
            i++;
            if (Util.list(Util.map(sc.get(Keys.IMAGES)).get(Keys.CHARACTERS)).isEmpty()) continue;
            boolean acts = false;
            for (Map<String, Object> m : Util.maps(Util.map(sc.get(Keys.CAST)).get(Keys.CHARACTERS)))
                if (Util.truthy(m, Keys.TALKS) || !Util.list(m.get(Keys.MOVES)).isEmpty() || !Util.str(m, Keys.POSE).isBlank() || !Util.str(m, Keys.BLOCK).isBlank() || !Util.map(m.get(Keys.PATH)).isEmpty() || !Util.list(m.get(Keys.ACTIONS)).isEmpty()) acts = true;
            if (!acts) still.add(String.valueOf(i));
        }
        return still.isEmpty() ? "" : " Scene(s) " + String.join(", ", still) + " show characters that don't move or act (none talks or has moves or a pose): give a fix so each acts (the speaker talking, the others reacting).";
    }

    /** What a narrator says in a second, about (measured on built videos, with the pauses between sentences and scenes). */
    static final double WORDS_A_SECOND = 2.0;

    /** (2026-12-24, found in a workflow's video: asked for 30 s, planned as "70 words", it had 92 and came to 47 s) The words the scenes speak, counted, and about how long that is. */
    public static String spokenLength(Map<String, Object> doc) {
        int words = spokenWords(doc);
        return words == 0 ? "" : " Spoken: " + words + " words, about " + Math.round(words / WORDS_A_SECOND) + " seconds. If that is well over the length asked for, give a fix that shortens the lines.";
    }

    /** The words the scenes speak: each scene's lines, else its narration; pause marks and lone punctuation aren't words. */
    static int spokenWords(Map<String, Object> doc) {
        int words = 0;
        for (Map<String, Object> sc : Util.maps(doc.get(Keys.SCENES))) {
            StringBuilder said = new StringBuilder();
            for (Map<String, Object> l : Util.maps(sc.get(Keys.LINES))) said.append(Util.str(l, Keys.TEXT)).append(' ');
            String t = said.toString().isBlank() ? Util.str(sc, Keys.NARRATION) : said.toString();
            for (String w : t.replaceAll("\\[[^\\]]*\\]", " ").split("\\s+")) if (w.codePoints().anyMatch(Character::isLetterOrDigit)) words++;
        }
        return words;
    }

    /** The emoji-like icon pictures a video document uses (by Catalog id or name), at most 12. */
    public static List<String> iconsIn(Map<String, Object> doc) {
        String text = Json.write(doc);
        List<String> out = new ArrayList<>();
        try {
            for (Map<String, Object> x : Util.maps(Util.map(api("GET", null, Map.of(Keys.LIGHT, "1"), "state").body()).get(Keys.IMAGES)))
                if (icon(x) && out.size() < 12 && (text.contains("\"" + Util.str(x, Keys.ID) + "\"") || text.contains("\"" + Util.str(x, Keys.NAME).replace("\"", "\\\"") + "\""))) out.add(Util.str(x, Keys.NAME));
        } catch (IOException e) { return out; }
        for (Map<String, Object> i : Util.maps(doc.get(Keys.IMAGES)))   // ones the document brings itself, named like the icon set
            if (icon(i) && !out.contains(Util.str(i, Keys.NAME)) && out.size() < 12) out.add(Util.str(i, Keys.NAME));
        return out;
    }
}
