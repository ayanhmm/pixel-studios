package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import pixelstudios.addons.autopilot.ApTools.*;
import pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.ApTools.*;
import static pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApResources.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;

/** Auto-pilot: checks and small repairs of a video document a model wrote. */
public final class ApDocFixes {
    private ApDocFixes() {}

    /**
     * (2026-12-09, Ayan: "make sure the agent has all the resources and proper instructions to write a complete script
     * utilizing all of the resources") Everything a video document can name, in short lines: templates and blocks, the
     * project's voice cards and the voice emotions, movements and movable aspects, the Catalog's pictures (3D, rigged,
     * variants), sounds and music, background videos, watermarks, generators and the models on this Mac.
     */
    /** A Catalog picture that looks like an emoji: the "(bold)" glow props (tag bold). The owner dislikes them in videos (2026-12-09). */
    public static boolean icon(Map<String, Object> x) {
        return U.list(x.get(Keys.TAGS)).contains("bold") || U.str(x, Keys.NAME).matches("(?s).*\\((moving, )?bold\\)\\s*");
    }

    /**
     * (2026-12-09, found testing: the writing model gave a voice the model "lm-goonj", not the goonj model's id) A voices
     * entry whose model isn't a voice model's id gets the voice model its words name (goonj, kokoro…), else the first one.
     * Returns a note for the draft's line ("" when nothing changed).
     */
    public static String fixVoiceModels(Map<String, Object> doc) {
        List<Map<String, Object>> voices = U.maps(doc.get(Keys.VOICES));
        if (voices.isEmpty()) return "";
        List<Map<String, Object>> vm = new ArrayList<>();
        try {
            for (Map<String, Object> m : U.maps(U.map(api("GET", null, "state").body()).get(Keys.LOCAL_MODELS))) if (U.str(m, Keys.ROLE).equals("voice")) vm.add(m);
        } catch (IOException e) { return ""; }
        if (vm.isEmpty()) return "";
        List<String> fixed = new ArrayList<>();
        for (Map<String, Object> v : voices) {
            String given = U.str(v, Keys.MODEL);
            if (vm.stream().anyMatch(m -> U.str(m, Keys.ID).equals(given))) continue;
            Map<String, Object> pick = vm.get(0);
            for (String w : given.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+"))
                if (w.length() > 2 && !w.equals("lm")) for (Map<String, Object> m : vm) if (U.str(m, Keys.NAME).toLowerCase(java.util.Locale.ROOT).contains(w)) { pick = m; break; }
            v.put(Keys.MODEL, U.str(pick, Keys.ID));
            fixed.add("“" + U.str(v, Keys.NAME) + "” " + (given.isBlank() ? "(none)" : given) + " → " + U.str(pick, Keys.ID));
        }
        return fixed.isEmpty() ? "" : " Voice models corrected to real ones: " + String.join(", ", fixed) + ".";
    }

    static final List<String> CAST_KEYS = List.of("x", "lift", "size", "faces", "talks", "delay", "block", "settings", "moves", "enter", "exit", "path", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose");

    /**
     * (2026-12-09, found testing: one wrong field — "name", an action like "talk" in moves, a "hide" that wasn't a list —
     * made the studio leave a scene's whole cast out, so nobody moved) keeps each cast character's good parts: drops keys
     * the studio doesn't know, moves that aren't movements made of steps, and a hide that isn't a short list of names.
     * Returns a note ("" when nothing changed).
     */
    public static String cleanCasts(Map<String, Object> doc) {
        List<String> dropped = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : U.maps(doc.get(Keys.SCENES))) {
            i++;
            for (Map<String, Object> m : U.maps(U.map(sc.get(Keys.CAST)).get(Keys.CHARACTERS))) {
                for (String k : new ArrayList<>(m.keySet())) if (!CAST_KEYS.contains(k)) { m.remove(k); dropped.add(i + ":" + k); }
                if (m.containsKey(Keys.MOVES)) {
                    List<Object> keep = new ArrayList<>();
                    for (Object mv : U.list(m.get(Keys.MOVES))) {
                        Map<String, Object> found = Movements.get(String.valueOf(mv));
                        if (found != null && !U.truthy(found, Keys.ACTION)) keep.add(mv);
                        else { dropped.add(i + ":move " + mv); if (found != null && U.str(found, Keys.ID).equals("talk")) m.put(Keys.TALKS, true); }
                    }
                    if (keep.isEmpty()) m.remove(Keys.MOVES); else m.put(Keys.MOVES, keep);
                }
                if (m.containsKey(Keys.HIDE) && !(m.get(Keys.HIDE) instanceof List<?> h && h.size() <= 40 && h.stream().allMatch(o -> o instanceof String))) { m.remove(Keys.HIDE); dropped.add(i + ":hide"); }
            }
        }
        return dropped.isEmpty() ? "" : " Cast fields the studio doesn't take were dropped so the casts stay (scene:field): " + String.join(", ", dropped.subList(0, Math.min(20, dropped.size()))) + ".";
    }

    /** The issues whose fix loses something (no choices, "left out"), as "where: problem" lines, at most 15. */
    public static List<String> lossy(Map<String, Object> body) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> i : U.maps(body.get(Keys.ISSUES)))
            if (U.list(i.get(Keys.CHOICES)).isEmpty() && U.str(i, Keys.PROBLEM).contains("left out") && out.size() < 15) out.add(U.str(i, Keys.WHERE) + ": " + U.cut(U.str(i, Keys.PROBLEM), 300));
        return out;
    }

    /** (2026-12-09, found testing) scenes that show characters but give none of them a movement or pose: a note for the draft's line. */
    /** (2026-12-09, Ayan: write covers too) a note when the cover maker is installed and the document has no cover or covers. */
    public static String coverNote(Map<String, Object> doc) {
        if (!AddOns.has("cover-maker")) return "";
        boolean cover = doc.get(AutopilotKeys.COVER) instanceof Map<?, ?> m && !m.isEmpty(), more = !U.list(doc.get(AutopilotKeys.COVERS)).isEmpty();
        return cover && more ? "" : " It has no " + (!cover ? "cover" : "covers (one or two more)") + ": add " + (!cover ? "cover" : "covers") + " (the cover design, see the owner's format) so every video has its thumbnails.";
    }

    public static String stillCharacters(Map<String, Object> doc) {
        List<String> still = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : U.maps(doc.get(Keys.SCENES))) {
            i++;
            if (U.list(U.map(sc.get(Keys.IMAGES)).get(Keys.CHARACTERS)).isEmpty()) continue;
            boolean acts = false;
            for (Map<String, Object> m : U.maps(U.map(sc.get(Keys.CAST)).get(Keys.CHARACTERS)))
                if (U.truthy(m, Keys.TALKS) || !U.list(m.get(Keys.MOVES)).isEmpty() || !U.str(m, Keys.POSE).isBlank() || !U.str(m, Keys.BLOCK).isBlank() || !U.map(m.get(Keys.PATH)).isEmpty() || !U.list(m.get(Keys.ACTIONS)).isEmpty()) acts = true;
            if (!acts) still.add(String.valueOf(i));
        }
        return still.isEmpty() ? "" : " Scene(s) " + String.join(", ", still) + " show characters that don't move or act (none talks or has moves or a pose): give a fix so each acts (the speaker talking, the others reacting).";
    }

    /** The emoji-like icon pictures a video document uses (by Catalog id or name), at most 12. */
    public static List<String> iconsIn(Map<String, Object> doc) {
        String text = Json.write(doc);
        List<String> out = new ArrayList<>();
        try {
            for (Map<String, Object> x : U.maps(U.map(api("GET", null, "state").body()).get(Keys.IMAGES)))
                if (icon(x) && out.size() < 12 && (text.contains("\"" + U.str(x, Keys.ID) + "\"") || text.contains("\"" + U.str(x, Keys.NAME).replace("\"", "\\\"") + "\""))) out.add(U.str(x, Keys.NAME));
        } catch (IOException e) { return out; }
        for (Map<String, Object> i : U.maps(doc.get(Keys.IMAGES)))   // ones the document brings itself, named like the icon set
            if (icon(i) && !out.contains(U.str(i, Keys.NAME)) && out.size() < 12) out.add(U.str(i, Keys.NAME));
        return out;
    }
}
