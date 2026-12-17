package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.AddOns;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Building a video step by step (2026-12-17, owner: "split the agents' guide into stages … a route that returns only that
 * stage's rules, the ids made so far and a few-line story so far"). The four stages are files in agents/steps/ (Setup,
 * Audio, Scenes, Check); each step's answer is that file alone, what the video has so far in one line each (cards, voices,
 * scenes, warnings) and, from the scenes step on, the last scenes' narration, so an agent working scene by scene keeps the
 * story without reading the whole guide or the whole video. The whole-document import stays as it was.
 * GET /api/docs/agents/steps lists the stages; GET /api/docs/agents/steps/&lt;stage&gt;?video=&amp;project= is one step.
 * Auto-pilot's step_guide tool answers the same.
 */
public final class AutopilotSteps {
    private AutopilotSteps() {}

    /** The stages in order: id, title, what it is for. */
    public static final List<List<String>> STAGES = List.of(
            List.of("setup", "Setup", "the project, the video, its voice, and the cast and places as cards"),
            List.of("audio", "Audio", "background music, sound effects, voices and the credit"),
            List.of("scenes", "Scenes", "the scenes one at a time (append import or add_scene), with the story so far"),
            List.of("check", "Check", "warnings, read-through, cover and credit, then compile and measure"));
    /** At most this many lines of each list, and this many scenes in the story so far. */
    static final int MAX_LINES = 40, STORY_SCENES = 6, STORY_CHARS = 200;

    public static Map<String, Object> list() {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < STAGES.size(); i++) out.add(Util.obj(Keys.ID, STAGES.get(i).get(0), Keys.TITLE, STAGES.get(i).get(1), Keys.DESCRIPTION, STAGES.get(i).get(2),
                "route", "GET /api/docs/agents/steps/" + STAGES.get(i).get(0) + "?video=<rid>", "n", (long) (i + 1)));
        return Util.obj("stages", out, Keys.NOTE, "Build a video one step at a time: each step's answer has only that step's rules, what the video has so far and the story so far. "
                + "The whole video document (POST /api/reels/<rid>/import) still works.");
    }

    /** One step: {stage, n, of, title, text, next, state, story_so_far}; null when there's no such stage. */
    public static Map<String, Object> step(String stage, String video, String project) throws IOException {
        int at = -1;
        for (int i = 0; i < STAGES.size(); i++) if (STAGES.get(i).get(0).equals(stage)) at = i;
        if (at < 0) return null;
        Path dir = AddOns.agentDocs();
        Path f = dir == null ? null : dir.resolve("steps").resolve(stage + ".md");
        String text = f != null && Files.isRegularFile(f) ? Files.readString(f) : "";
        Map<String, Object> out = new LinkedHashMap<>(Util.obj("stage", stage, "n", (long) (at + 1), "of", (long) STAGES.size(), Keys.TITLE, STAGES.get(at).get(1), Keys.TEXT, text));
        out.put("next", at + 1 < STAGES.size() ? STAGES.get(at + 1).get(0) : null);
        out.put(Keys.STATE, state(video, project, at >= 2));
        return out;
    }

    /** What the video (or project) has so far, in short lines; with story, the last scenes' narration too. */
    public static Map<String, Object> state(String video, String project, boolean story) throws IOException {
        Map<String, Object> st = new LinkedHashMap<>();
        Map<String, Object> reel = null;
        for (String id : List.of(video, project))   // ids only: nothing else reaches a path
            if (!id.isBlank() && !id.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return Util.obj(Keys.ERROR, "“" + Util.cut(id, 40) + "” isn't an id.");
        if (!video.isBlank()) {
            Response r = AutopilotTools.api("GET", null, "reels", video);
            if (r.status() != 200) return Util.obj(Keys.ERROR, "No video " + Util.cut(video, 40) + ": " + AutopilotTools.bad(r));
            reel = Util.map(r.body());
            if (project.isBlank()) project = Util.str(reel, Keys.PROJECT_ID);
            st.put(Keys.VIDEO, video + " “" + Util.str(reel, Keys.TITLE) + "”");
        }
        Map<String, Object> proj = null;
        long videos = 0;
        if (!project.isBlank()) {
            synchronized (Store.LOCK) {
                Map<String, Object> live = Store.PROJECTS.get(project);
                if (live != null) proj = Json.copy(live);
                for (Map<String, Object> r : Store.REELS.values()) if (Util.str(r, Keys.PROJECT_ID).equals(project)) videos++;
            }
            st.put(Keys.PROJECT, project + (proj == null ? " (no such project)" : " “" + Util.str(proj, Keys.NAME) + "”" + (Util.num(proj, Keys.CLIP_LENGTH) > 0 ? ", target length " + one(Util.num(proj, Keys.CLIP_LENGTH)) + " s" : "")));
        }
        if (reel == null && proj == null) { st.put(Keys.NOTE, "No video or project given: ?video=<rid> (or ?project=<pid> before the video exists)."); return st; }
        List<String> cards = new ArrayList<>();
        if (reel != null) for (Map<String, Object> c : Util.maps(reel.get(Keys.IMAGES))) cards.add(card(c, "video"));
        if (proj != null) for (Map<String, Object> c : Util.maps(proj.get(Keys.IMAGES))) cards.add(card(c, "project"));
        st.put("cards", cut(cards));
        List<String> voices = new ArrayList<>();
        if (proj != null) for (Map<String, Object> v : Util.maps(proj.get(Keys.VOICES))) {
            String model = Util.str(v, Keys.MODEL).isBlank() ? Util.str(v, Keys.VOICE_MODEL) : Util.str(v, Keys.MODEL);
            voices.add(Util.str(v, Keys.NAME) + (model.isBlank() ? "" : " (" + model + ")"));
        }
        st.put(Keys.VOICES, cut(voices));
        if (reel == null) {
            st.put("videos", videos);
            return st;
        }
        if (!Util.str(reel, Keys.CREDIT).isBlank()) st.put(Keys.CREDIT, Util.cut(Util.str(reel, Keys.CREDIT), 300));
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        List<String> scenes = new ArrayList<>();
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            String words = Util.str(c, Keys.NARRATION).isBlank() ? Util.str(c, Keys.PROMPT) : Util.str(c, Keys.NARRATION);
            scenes.add((i + 1) + ". " + Util.str(c, Keys.ID) + (Util.str(c, Keys.TEMPLATE).isBlank() ? "" : " [" + Util.str(c, Keys.TEMPLATE) + "]") + ": " + Util.cut(words.strip().replaceAll("\\s+", " "), 80));
        }
        st.put(Keys.SCENES, cut(scenes));
        List<String> warnings = new ArrayList<>();
        long mustFix = 0;
        for (Map<String, Object> w : AutopilotWarnings.fetch(video)) {
            boolean must = Util.truthy(w, "must_fix") && !Util.truthy(w, "build_makes");
            if (must) mustFix++;
            warnings.add((must ? "MUST FIX " : "") + Util.str(w, "scene") + ", " + Util.str(w, Keys.KIND) + ": " + Util.cut(Util.str(w, Keys.TEXT), 140));
        }
        st.put("warnings", cut(warnings));
        st.put("must_fix", mustFix);
        if (story) st.put("story_so_far", story(clips));
        return st;
    }

    /** The last scenes' narration, a line each: what the next scene follows on from. */
    static String story(List<Map<String, Object>> clips) {
        if (clips.isEmpty()) return "No scenes yet: the next one is the first (hook the viewer in two seconds).";
        StringBuilder b = new StringBuilder();
        int from = Math.max(0, clips.size() - STORY_SCENES);
        if (from > 0) b.append("(Scenes 1–").append(from).append(" before these.)\n");
        for (int i = from; i < clips.size(); i++) {
            String words = Util.str(clips.get(i), Keys.NARRATION).isBlank() ? Util.str(clips.get(i), Keys.PROMPT) : Util.str(clips.get(i), Keys.NARRATION);
            b.append("Scene ").append(i + 1).append(": ").append(Util.cut(words.strip().replaceAll("\\s+", " "), STORY_CHARS)).append('\n');
        }
        return b.toString().strip();
    }

    private static String card(Map<String, Object> c, String whose) {
        boolean pic = !Util.str(c, Keys.IMAGE).isBlank() || !Util.str(c, Keys.LIBRARY).isBlank();
        boolean gen = !Util.map(c.get(Keys.GEN)).isEmpty();
        return Util.str(c, Keys.ID) + " " + Util.str(c, Keys.KIND) + " “" + Util.str(c, Keys.NAME) + "” (" + whose + "'s; " + (pic ? "has a picture" : gen ? "Generate settings, no picture yet" : "NO picture and no Generate settings") + ")";
    }

    private static String one(double s) { return s == Math.rint(s) ? String.valueOf((long) s) : String.format(java.util.Locale.ROOT, "%.1f", s); }

    private static List<String> cut(List<String> l) {
        if (l.size() <= MAX_LINES) return l;
        List<String> out = new ArrayList<>(l.subList(0, MAX_LINES));
        out.add("… and " + (l.size() - MAX_LINES) + " more");
        return out;
    }

    /** The step as text, for a model (Auto-pilot's step_guide): the rules, then the state in lines. */
    public static String asText(Map<String, Object> step) {
        StringBuilder b = new StringBuilder(Util.str(step, Keys.TEXT).strip()).append("\n\n# What the video has so far\n");
        Map<String, Object> st = Util.map(step.get(Keys.STATE));
        for (Map.Entry<String, Object> e : st.entrySet()) {
            if (e.getValue() instanceof List<?> l) {
                b.append("\n").append(e.getKey()).append(": ").append(l.isEmpty() ? "none" : "").append('\n');
                for (Object x : l) b.append("- ").append(x).append('\n');
            } else if (!e.getKey().equals("story_so_far")) b.append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        }
        if (st.containsKey("story_so_far")) b.append("\n# The story so far\n").append(st.get("story_so_far")).append('\n');
        if (step.get("next") != null) b.append("\nNext: step_guide stage ").append(step.get("next")).append(" when this step is done.");
        return b.toString();
    }
}
