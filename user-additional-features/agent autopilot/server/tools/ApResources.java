package pixelstudios.addons.autopilot.tools;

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
            for (Map<String, Object> x : U.maps(g.get("guides"))) if (U.str(x, "id").equals(name)) return "# " + U.str(x, "title") + "\n\n" + U.str(x, "text");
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
        Map<String, Object> t = U.map(st.get("templates"));
        b.append("## Templates (scene → template)\n");
        for (Map<String, Object> x : U.maps(t.get("templates")))
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.str(x, "name")).append(U.truthy(x, "builtin") ? "" : " (the owner's)").append(" — ").append(U.cut(U.str(x, "note"), 160))
             .append(" needs ").append(Json.write(x.get("needs"))).append("\n");
        b.append("\n## Blocks by slot (a template's parts; a scene can change its template's settings)\n");
        Map<String, List<String>> bySlot = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(t.get("blocks"))) bySlot.computeIfAbsent(U.str(x, "kind"), k -> new ArrayList<>()).add(U.str(x, "id") + " (" + U.cut(U.str(x, "name"), 40) + ")");
        for (Map.Entry<String, List<String>> e : bySlot.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        for (Map<String, Object> p : U.maps(st.get("projects"))) if (U.str(p, "id").equals(pid)) {
            b.append("\n## This project's voice cards (voice_pick)\n");
            for (Map<String, Object> v : U.maps(p.get("voices"))) b.append("- ").append(U.str(v, "id")).append(": ").append(U.str(v, "name")).append(" ").append(U.cut(Json.write(U.clean(new LinkedHashMap<>(v))), 200)).append("\n");
            if (U.maps(p.get("voices")).isEmpty()) b.append("(none: scenes use the project's default voice; leave voice_pick out)\n");
            b.append("This project's cards (characters, places, things): ");
            List<String> cards = new ArrayList<>();
            for (Map<String, Object> i : U.maps(p.get("images"))) cards.add(U.str(i, "id") + " " + U.str(i, "name") + " (" + U.str(i, "kind") + ")");
            b.append(cards.isEmpty() ? "none" : String.join("; ", cards)).append("\n");
        }
        b.append("\n## Voice emotions (a scene's emotion)\n").append(String.join(", ", U.map(st.get("voice_emotions")).keySet())).append("\n");
        // (2026-12-09, found testing: a writer put "talk", "nod" and "idle" in a cast's moves; those are actions, not movements
        // made of steps, so every scene's cast was left out) only movements made of steps go in moves, by type
        Map<String, List<String>> byType = new LinkedHashMap<>();
        List<String> actions = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("movements"))) {
            String line = U.str(x, "id") + " (" + U.cut(U.str(x, "name"), 30) + ")";
            if (U.truthy(x, "action")) actions.add(line);
            else byType.computeIfAbsent(U.str(x, "type").isBlank() ? "rigged-2d" : U.str(x, "type"), k -> new ArrayList<>()).add(line);
        }
        b.append("\n## Movements for a cast member's moves (made of steps; only these ids go in moves, of the picture's type)\n");
        for (Map.Entry<String, List<String>> e : byType.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        b.append("\n## Actions (never in moves: talks: true makes the speaker talk and blink; a cast block such as talking, wave-hello or walk-in does the others)\n")
         .append(String.join(", ", actions)).append("\n");
        List<String> asp = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("aspects"))) asp.add(U.str(x, "id"));
        b.append("\n## Movable aspects (named parts a drawing may have)\n").append(String.join(", ", asp)).append("\n");
        b.append("\n## Catalog → Images (Catalog image ids; 3D = a .glb model, rigged = has movable parts, icon = emoji-like, don't use)\n");
        int n = 0;
        for (Map<String, Object> x : U.maps(st.get("images"))) {
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            List<String> flags = new ArrayList<>();
            if (U.truthy(x, "model")) flags.add("3D");
            if (!U.list(x.get("rig")).isEmpty()) flags.add("rigged");
            if (U.truthy(x, "lottie")) flags.add("lottie");
            if (icon(x)) flags.add("icon");
            List<String> vs = new ArrayList<>();
            for (Map<String, Object> v : U.maps(x.get("variants"))) vs.add(U.str(v, "name"));
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.cut(U.str(x, "name"), 60)).append(flags.isEmpty() ? "" : " [" + String.join(", ", flags) + "]")
             .append(U.list(x.get("tags")).isEmpty() ? "" : " tags " + U.list(x.get("tags"))).append(vs.isEmpty() ? "" : " variants " + vs).append("\n");
        }
        b.append("\n## Catalog → Audios (sfx and music by id)\n");
        n = 0;
        for (Map<String, Object> x : U.maps(st.get("audio"))) {
            if (U.list(x.get("tags")).contains("scene voice")) continue;
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.cut(U.str(x, "name"), 60)).append(" (").append(U.str(x, "kind")).append(U.num(x, "duration") > 0 ? String.format(java.util.Locale.ROOT, ", %.1f s", U.num(x, "duration")) : "").append(")\n");
        }
        List<String> vids = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("videos"))) if (vids.size() < 80) vids.add(U.str(x, "id") + " " + U.cut(U.str(x, "name"), 40));
        b.append("\n## Catalog → Videos (scene backgrounds)\n").append(vids.isEmpty() ? "none" : String.join("; ", vids)).append("\n");
        List<String> wm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("watermarks"))) wm.add(U.str(x, "id") + " " + U.cut(U.str(x, "name"), 40) + " (" + U.str(x, "kind") + ")");
        b.append("\n## Watermarks (brand)\n").append(wm.isEmpty() ? "none" : String.join("; ", wm)).append("\n");
        List<String> gens = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("generators"))) gens.add(U.str(x, "id") + " (" + U.str(x, "medium") + ", " + U.str(x, "kind") + ")");
        b.append("\n## Generators (a card's gen.via)\n").append(String.join(", ", gens)).append("\n");
        List<String> lm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("local_models"))) lm.add(U.str(x, "id") + " " + U.str(x, "name") + " (" + U.str(x, "role") + ", " + U.str(x, "status") + ")");
        b.append("\n## Models on this Mac\n").append(lm.isEmpty() ? "none" : String.join("; ", lm)).append("\n");
        return b.toString();
    }

    /** (2026-12-09, Ayan) The owner's own guides as an index only (id, group, title, when to use it): the models get this
     *  and ask for a guide when they need it (read_guide, or the writing model's need_guides), instead of every guide's text. */
    public static String guideIndex() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Map<String, Object> x : U.maps(U.map(api("GET", null, "guides").body()).get("guides"))) {
                sb.append("- ").append(U.str(x, "id")).append(": ");
                if (!U.str(x, "group").isBlank()) sb.append("[").append(U.str(x, "group")).append("] ");
                sb.append(U.str(x, "title"));
                if (!U.str(x, "when").isBlank()) sb.append(" (when: ").append(U.cut(U.str(x, "when"), 200)).append(")");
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
        Map<String, Object> o = U.obj("summary", body.get("summary"), "issues", body.get("issues"));
        if (body.containsKey("blocked")) o.put("blocked", body.get("blocked"));
        // (2026-12-09, found testing: a model rewrote a draft four times for issues that had default fixes, then never created it)
        int lost = lossy(body).size(), all = U.maps(body.get("issues")).size();
        Object blk = body.get("blocked");
        String note = !(blk == null || blk.equals(Boolean.FALSE) || String.valueOf(blk).isBlank()) ? "\nSomething blocks creating it (blocked): fix that first."
                : all == 0 ? "\nNo issues: it can be created."
                : (lost > 0 ? "\n" + lost + " issue(s) would leave something out (their problem ends “left out”): fix those with write_video_document (draft_id + fix) unless losing it is fine. " : "\n")
                  + (all - lost > 0 ? (all - lost) + " issue(s) have a default fix that create_video applies; they don't block creating." : "");
        return part(json(o), Map.of()) + note;
    }

    /** issue id → choice, from a tool's choices_json (empty when missing or unreadable). */
    public static Map<String, Object> choices(Map<String, Object> a) {
        String c = U.str(a, "choices_json");
        if (c.isBlank()) return new LinkedHashMap<>();
        try { return U.map(Json.parse(c)); } catch (RuntimeException e) { return new LinkedHashMap<>(); }
    }
}
