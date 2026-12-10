package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pixelstudios.addons.autopilot.ApTools.*;
import pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.ApTools.*;
import static pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApDocFixes.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;

/** Auto-pilot: the guides, and what a video can use, as short text for a model. */
public final class ApResources {
    private ApResources() {}

    /** A guide file for agents (main.md…) or one of the owner's guides (gd-…): used by the guides' tools and by the writing model. */
    public static String guideText(String name) throws IOException {
        if (name.matches("gd-[a-z0-9]{4,12}")) {
            Map<String, Object> g = U.map(api("GET", null, "guides").body());
            for (Map<String, Object> x : U.maps(g.get(Keys.GUIDES))) if (U.str(x, Keys.ID).equals(name)) return "# " + U.str(x, Keys.TITLE) + "\n\n" + U.str(x, Keys.TEXT);
            return null;
        }
        Path dir = AddOns.agentDocs();
        if (dir == null || !name.matches("[a-z0-9-]{1,60}\\.md")) return null;
        Path f = dir.resolve(name);
        return Files.isRegularFile(f) ? Files.readString(f) : null;
    }

    /** The studio's format guides the writing model may ask for by name, besides video-json.md and rules.md it always gets. */
    public static final List<String> FORMAT_GUIDES = List.of("templates.md", "media.md", "local-models.md", "scripts.md", "lessons.md", "main.md");

    public static String studioResources(String pid) throws IOException {
        Map<String, Object> st = U.map(api("GET", null, "state").body());
        StringBuilder b = new StringBuilder();
        Map<String, Object> t = U.map(st.get(Keys.TEMPLATES));
        b.append("## Templates (scene → template)\n");
        for (Map<String, Object> x : U.maps(t.get(Keys.TEMPLATES)))
            b.append("- ").append(U.str(x, Keys.ID)).append(": ").append(U.str(x, Keys.NAME)).append(U.truthy(x, Keys.BUILTIN) ? "" : " (the owner's)").append(" — ").append(U.cut(U.str(x, Keys.NOTE), 160))
             .append(" needs ").append(Json.write(x.get(Keys.NEEDS))).append("\n");
        b.append("\n## Blocks by slot (a template's parts; a scene can change its template's settings)\n");
        Map<String, List<String>> bySlot = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(t.get(Keys.BLOCKS))) bySlot.computeIfAbsent(U.str(x, Keys.KIND), k -> new ArrayList<>()).add(U.str(x, Keys.ID) + " (" + U.cut(U.str(x, Keys.NAME), 40) + ")");
        for (Map.Entry<String, List<String>> e : bySlot.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        for (Map<String, Object> p : U.maps(st.get(Keys.PROJECTS))) if (U.str(p, Keys.ID).equals(pid)) {
            b.append("\n## This project's voice cards (voice_pick)\n");
            for (Map<String, Object> v : U.maps(p.get(Keys.VOICES))) b.append("- ").append(U.str(v, Keys.ID)).append(": ").append(U.str(v, Keys.NAME)).append(" ").append(U.cut(Json.write(U.clean(new LinkedHashMap<>(v))), 200)).append("\n");
            if (U.maps(p.get(Keys.VOICES)).isEmpty()) b.append("(none: scenes use the project's default voice; leave voice_pick out)\n");
            b.append("This project's cards (characters, places, things): ");
            List<String> cards = new ArrayList<>();
            for (Map<String, Object> i : U.maps(p.get(Keys.IMAGES))) cards.add(U.str(i, Keys.ID) + " " + U.str(i, Keys.NAME) + " (" + U.str(i, Keys.KIND) + ")");
            b.append(cards.isEmpty() ? "none" : String.join("; ", cards)).append("\n");
        }
        b.append("\n## Voice emotions (a scene's emotion)\n").append(String.join(", ", U.map(st.get(Keys.VOICE_EMOTIONS)).keySet())).append("\n");
        // (2026-12-09, found testing: a writer put "talk", "nod" and "idle" in a cast's moves; those are actions, not movements
        // made of steps, so every scene's cast was left out) only movements made of steps go in moves, by type
        Map<String, List<String>> byType = new LinkedHashMap<>();
        List<String> actions = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.MOVEMENTS))) {
            String line = U.str(x, Keys.ID) + " (" + U.cut(U.str(x, Keys.NAME), 30) + ")";
            if (U.truthy(x, Keys.ACTION)) actions.add(line);
            else byType.computeIfAbsent(U.str(x, Keys.TYPE).isBlank() ? "rigged-2d" : U.str(x, Keys.TYPE), k -> new ArrayList<>()).add(line);
        }
        b.append("\n## Movements for a cast member's moves (made of steps; only these ids go in moves, of the picture's type)\n");
        for (Map.Entry<String, List<String>> e : byType.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        b.append("\n## Actions (never in moves: talks: true makes the speaker talk and blink; a cast block such as talking, wave-hello or walk-in does the others)\n")
         .append(String.join(", ", actions)).append("\n");
        List<String> asp = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.ASPECTS))) asp.add(U.str(x, Keys.ID));
        b.append("\n## Movable aspects (named parts a drawing may have)\n").append(String.join(", ", asp)).append("\n");
        b.append("\n## Catalog → Images (Catalog image ids; 3D = a .glb model, rigged = has movable parts, icon = emoji-like, don't use)\n");
        int n = 0;
        for (Map<String, Object> x : U.maps(st.get(Keys.IMAGES))) {
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            List<String> flags = new ArrayList<>();
            if (U.truthy(x, Keys.MODEL)) flags.add("3D");
            if (!U.list(x.get(Keys.RIG)).isEmpty()) flags.add("rigged");
            if (U.truthy(x, Keys.LOTTIE)) flags.add("lottie");
            if (icon(x)) flags.add("icon");
            List<String> vs = new ArrayList<>();
            for (Map<String, Object> v : U.maps(x.get(Keys.VARIANTS))) vs.add(U.str(v, Keys.NAME));
            b.append("- ").append(U.str(x, Keys.ID)).append(": ").append(U.cut(U.str(x, Keys.NAME), 60)).append(flags.isEmpty() ? "" : " [" + String.join(", ", flags) + "]")
             .append(U.list(x.get(Keys.TAGS)).isEmpty() ? "" : " tags " + U.list(x.get(Keys.TAGS))).append(vs.isEmpty() ? "" : " variants " + vs).append("\n");
        }
        b.append("\n## Catalog → Audios (sfx and music by id)\n");
        n = 0;
        for (Map<String, Object> x : U.maps(st.get(Keys.AUDIO))) {
            if (U.list(x.get(Keys.TAGS)).contains("scene voice")) continue;
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            b.append("- ").append(U.str(x, Keys.ID)).append(": ").append(U.cut(U.str(x, Keys.NAME), 60)).append(" (").append(U.str(x, Keys.KIND)).append(U.num(x, Keys.DURATION) > 0 ? String.format(java.util.Locale.ROOT, ", %.1f s", U.num(x, Keys.DURATION)) : "").append(")\n");
        }
        List<String> vids = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.VIDEOS))) if (vids.size() < 80) vids.add(U.str(x, Keys.ID) + " " + U.cut(U.str(x, Keys.NAME), 40));
        b.append("\n## Catalog → Videos (scene backgrounds)\n").append(vids.isEmpty() ? "none" : String.join("; ", vids)).append("\n");
        List<String> wm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.WATERMARKS))) wm.add(U.str(x, Keys.ID) + " " + U.cut(U.str(x, Keys.NAME), 40) + " (" + U.str(x, Keys.KIND) + ")");
        b.append("\n## Watermarks (brand)\n").append(wm.isEmpty() ? "none" : String.join("; ", wm)).append("\n");
        List<String> gens = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.GENERATORS))) gens.add(U.str(x, Keys.ID) + " (" + U.str(x, Keys.MEDIUM) + ", " + U.str(x, Keys.KIND) + ")");
        b.append("\n## Generators (a card's gen.via)\n").append(String.join(", ", gens)).append("\n");
        List<String> lm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.LOCAL_MODELS))) lm.add(U.str(x, Keys.ID) + " " + U.str(x, Keys.NAME) + " (" + U.str(x, Keys.ROLE) + ", " + U.str(x, Keys.STATUS) + ")");
        b.append("\n## Models on this Mac\n").append(lm.isEmpty() ? "none" : String.join("; ", lm)).append("\n");
        return b.toString();
    }

    /** (2026-12-09, Ayan) The owner's own guides as an index only (id, group, title, when to use it): the models get this
     *  and ask for a guide when they need it (read_guide, or the writing model's need_guides), instead of every guide's text. */
    public static String guideIndex() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Map<String, Object> x : U.maps(U.map(api("GET", null, "guides").body()).get(Keys.GUIDES))) {
                sb.append("- ").append(U.str(x, Keys.ID)).append(": ");
                if (!U.str(x, Keys.GROUP).isBlank()) sb.append("[").append(U.str(x, Keys.GROUP)).append("] ");
                sb.append(U.str(x, Keys.TITLE));
                if (!U.str(x, Keys.WHEN).isBlank()) sb.append(" (when: ").append(U.cut(U.str(x, Keys.WHEN), 200)).append(")");
                sb.append("\n");
            }
            return sb.toString();
        } catch (IOException | RuntimeException e) { return ""; }
    }

    /** (2026-12-09, Ayan) A project's own instructions and its Creation style picks (its page → User instructions), as the
     *  agents' project-instructions/<id>.md has them; "" for no such project. */
    public static String projectInstructions(String pid) {
        if (pid == null || pid.isBlank()) return "";
        synchronized (Store.LOCK) { return Store.PROJECTS.containsKey(pid) ? Instructions.projectText(pid) : ""; }
    }

    /** A check's summary and issues, as a tool's answer. */
    public static String issues(Map<String, Object> body) {
        Map<String, Object> o = U.obj(Keys.SUMMARY, body.get(Keys.SUMMARY), Keys.ISSUES, body.get(Keys.ISSUES));
        if (body.containsKey(Keys.BLOCKED)) o.put(Keys.BLOCKED, body.get(Keys.BLOCKED));
        // (2026-12-09, found testing: a model rewrote a draft four times for issues that had default fixes, then never created it)
        int lost = lossy(body).size(), all = U.maps(body.get(Keys.ISSUES)).size();
        Object blk = body.get(Keys.BLOCKED);
        String note = !(blk == null || blk.equals(Boolean.FALSE) || String.valueOf(blk).isBlank()) ? "\nSomething blocks creating it (blocked): fix that first."
                : all == 0 ? "\nNo issues: it can be created."
                : (lost > 0 ? "\n" + lost + " issue(s) would leave something out (their problem ends “left out”): fix those with write_video_document (draft_id + fix) unless losing it is fine. " : "\n")
                  + (all - lost > 0 ? (all - lost) + " issue(s) have a default fix that create_video applies; they don't block creating." : "");
        return part(json(o), Map.of()) + note;
    }

    /** issue id → choice, from a tool's choices_json (empty when missing or unreadable). */
    public static Map<String, Object> choices(Map<String, Object> a) {
        String c = U.str(a, AutopilotKeys.CHOICES_JSON);
        if (c.isBlank()) return new LinkedHashMap<>();
        try { return U.map(Json.parse(c)); } catch (RuntimeException e) { return new LinkedHashMap<>(); }
    }
}
