package pixelstudios.addons.autopilot.watching;

import pixelstudios.videos.SceneMusic;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot: watching compiled videos (2026-12-14, the owner: autopilot "watches what it made"). One tool, review_video: after
 * a Compile it puts together the studio's checks of the compiled video that need no model, the warnings the video page
 * listed after the build, and pictures of each scene judged by a model that sees against the scene's words. It changes
 * nothing; Auto-pilot fixes what it says and compiles again. Its reviews per owner message are capped (Settings →
 * Reviews after a Compile), so the loop ends.
 */
public final class AutopilotVideoReview implements AddOns.Server, AutopilotTools.Part {
    static final String BIG_TEXT = "big_text", NO_TEXT = "no-text", FOCUS = "focus", KEY = "key", N = AutopilotKeys.N;
    /** The kinds the server's own checks give: the page's copy of them is left out, so they're said once. */
    static final Set<String> SERVER_KINDS = Set.of("Loudness", "Voice and music", "Dead air", "Black picture", "Picture not moving");
    static final int MAX_SCENES = 12, PER_LOOK = 6, HEIGHT = 400;   // (2026-12-24: 240 before, too small to see a badly drawn face)

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("review_video", "pictures", "After a video is compiled (build_status says compiled), watch it before telling the owner it's done: "
                + "the studio's checks (loudness, voice over music, dead air, black or still picture), the warnings the video page lists (words cut off or too small, captions over faces, overlaps), "
                + "and three pictures of each scene judged by a model that sees against the scene's words. Changes nothing: fix what it finds, build_video again, and review again. "
                + "It counts its reviews for each owner message and says when the last one is used.",
            AutopilotTools.schema("video_id", "string", "The video's id (r-…)", true, FOCUS, "string", "Anything to look at closely (\"the chart in scene 3\")", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("review_video") ? "Watched the compiled video " + Util.str(a, Keys.VIDEO_ID) : null; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return name.equals("review_video") ? review(ctx, Util.str(a, Keys.VIDEO_ID), Util.str(a, FOCUS)) : AutopilotTools.Out.err("No tool " + name);
    }

    private static AutopilotTools.Out review(AutopilotContext ctx, String rid, String focus) throws IOException {
        Response g = AutopilotTools.api("GET", null, "reels", rid);
        if (g.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(g));
        Map<String, Object> reel = Util.map(g.body());
        if (!Util.truthy(reel, Keys.FINAL)) return AutopilotTools.Out.err("It isn't compiled yet: build_video first, then review it when build_status says compiled.");
        if (SceneMusic.outOfDate(reel)) return AutopilotTools.Out.err("It changed since it was compiled, so the compiled video is out of date: build_video, then review it when build_status says compiled.");
        int max = Math.max(1, AutopilotChoices.load().reviewRounds()), round = peekRound(ctx.c);
        if (round > max) return AutopilotTools.Out.err("You've already reviewed it " + max + " time(s) for this message, the most allowed. Stop fixing and tell the owner what is still wrong, so they can decide.");

        Response ch = AutopilotTools.api("POST", null, Map.of(Keys.WAIT, "1"), "reels", rid, "final-checks");
        if (ch.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(ch));   // a review that couldn't start isn't counted
        nextRound(ctx.c);
        Map<String, Object> checks = Util.map(ch.body());
        Map<String, String> labels = labels(reel);
        StringBuilder out = new StringBuilder("Review " + round + " of " + max + " for this message, of “" + Util.str(reel, Keys.TITLE) + "” as compiled.\n\n");

        out.append("The studio's checks of the compiled video (exact, no model):\n");
        List<Map<String, Object>> found = Util.maps(checks.get("findings"));
        if (Util.str(checks, Keys.STATE).equals("failed")) out.append("- They couldn't run: ").append(Util.str(checks, Keys.ERROR)).append('\n');
        else if (found.isEmpty()) out.append("- Nothing found.\n");
        for (Map<String, Object> f : found)
            out.append("- ").append(labels.getOrDefault(Util.str(f, "clip"), "The whole video")).append(" · ").append(Util.str(f, Keys.KIND)).append(": ").append(Util.str(f, Keys.TEXT)).append('\n');

        List<Map<String, Object>> page = pageWarnings(ctx.c, rid);
        out.append("\nWarnings the video page lists:\n");
        if (page == null) out.append("- Not known (the page didn't send them with the build).\n");
        else if (page.isEmpty()) out.append("- None.\n");
        else for (Map<String, Object> w : page) out.append("- ").append(Util.str(w, Keys.SCENE)).append(" · ").append(Util.str(w, Keys.KIND)).append(": ").append(Util.str(w, Keys.TEXT)).append('\n');

        out.append("\nWhat a model that sees found, scene by scene:\n").append(look(ctx, rid, reel, labels, Util.maps(checks.get(Keys.SCENES)), focus)).append('\n');
        out.append(round < max
                ? "\nFix what matters (the scene's words, pictures, template or settings; for loudness or music, the video's sound settings), build_video, and review_video again. If nothing needs fixing, tell the owner it's done and what you checked."
                : "\nThat was the last review for this message. Fix only what is quick and sure; then tell the owner what you checked and what is still wrong, rather than compiling again.");
        return AutopilotTools.Out.ok(out.toString());
    }

    /** This review's number for the owner's latest message (Continue doesn't start a new count). The chat's log keeps each
     *  owner message with a number that doesn't change (the messages sent to the model are shortened as a chat grows). */
    static int nextRound(Map<String, Object> c) {
        int n = peekRound(c);
        c.put(AutopilotKeys.REVIEWED, Util.obj(KEY, ownerMessage(c), N, (long) n));
        return n;
    }

    /** The number the next review would have, counting nothing. */
    static int peekRound(Map<String, Object> c) {
        Map<String, Object> r = Util.map(c.get(AutopilotKeys.REVIEWED));
        return r.containsKey(N) && (long) Util.num(r, KEY) == ownerMessage(c) ? (int) Util.num(r, N) + 1 : 1;
    }

    /** The log number of the owner's latest message, or -1. */
    static long ownerMessage(Map<String, Object> c) {
        List<Map<String, Object>> log = Util.maps(c.get(Keys.LOG));
        for (int i = log.size() - 1; i >= 0; i--) if (Util.str(log.get(i), Keys.KIND).equals("user")) return (long) Util.num(log.get(i), AutopilotKeys.N);
        return -1;
    }

    /** Each scene's id → "Scene 3 (title)", as the owner sees it. */
    static Map<String, String> labels(Map<String, Object> reel) {
        Map<String, String> m = new LinkedHashMap<>();
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        for (int i = 0; i < clips.size(); i++) {
            String t = Util.str(clips.get(i), Keys.TITLE).strip();
            m.put(Util.str(clips.get(i), Keys.ID), "Scene " + (i + 1) + (t.isEmpty() ? "" : " (" + Util.cut(t, 40) + ")"));
        }
        return m;
    }

    /** The warnings the page sent with this video's last compiled build, without the server's own kinds; null if it sent none. */
    static List<Map<String, Object>> pageWarnings(Map<String, Object> c, String rid) {
        List<Map<String, Object>> jobs = Util.maps(c.get(AutopilotKeys.PAGE_JOBS));
        for (int i = jobs.size() - 1; i >= 0; i--) {
            Map<String, Object> j = jobs.get(i), rep = Util.map(j.get(AutopilotKeys.REPORT));
            if (!Util.str(j, Keys.VIDEO).equals(rid) || !Util.str(j, Keys.STATE).equals("done") || !Util.truthy(rep, Keys.BUILT)) continue;
            if (!(rep.get(AutopilotKeys.WARNINGS) instanceof List<?>)) return null;
            return Util.maps(rep.get(AutopilotKeys.WARNINGS)).stream().filter(w -> !SERVER_KINDS.contains(Util.str(w, Keys.KIND))).toList();
        }
        return null;
    }

    /** Three pictures of each scene (at a fifth, half and most of its time), judged a few scenes at a time against its words. */
    private static String look(AutopilotContext ctx, String rid, Map<String, Object> reel, Map<String, String> labels, List<Map<String, Object>> scenes, String focus) throws IOException {
        Map<String, Map<String, Object>> clips = new LinkedHashMap<>();
        for (Map<String, Object> cl : Util.maps(reel.get(Keys.CLIPS))) clips.put(Util.str(cl, Keys.ID), cl);
        if (scenes.isEmpty()) return "- No pictures: this video was compiled before the studio kept each scene's time. Compile it again to have its scenes looked at.";
        List<Map<String, Object>> shown = scenes.subList(0, Math.min(scenes.size(), MAX_SCENES));
        StringBuilder all = new StringBuilder();
        Set<String> textless = textless();
        for (int from = 0; from < shown.size(); from += PER_LOOK) {
            List<Object> images = new ArrayList<>();
            StringBuilder text = new StringBuilder("Each picture is one scene of the compiled video: three moments side by side (left to right, early to late). The scenes, in the same order as the pictures:\n");
            for (Map<String, Object> s : shown.subList(from, Math.min(shown.size(), from + PER_LOOK))) {
                double a = Util.num(s, Keys.START), b = Util.num(s, Keys.END), len = Math.max(0.1, b - a);
                String at = String.format(Locale.ROOT, "%.2f,%.2f,%.2f", a + len * 0.2, a + len * 0.5, a + len * 0.85);
                Response f = AutopilotTools.api("GET", null, Map.of(Keys.AT, at, Keys.HEIGHT, String.valueOf(HEIGHT)), "reels", rid, "final-frames");
                String label = labels.getOrDefault(Util.str(s, Keys.ID), "A scene");
                if (f.status() != 200) { all.append("- ").append(label).append(": its pictures couldn't be taken (").append(AutopilotTools.bad(f)).append(")\n"); continue; }
                images.add(Util.obj(Keys.MIME, Util.str(Util.map(f.body()), Keys.MIME), AutopilotKeys.B64, Util.str(Util.map(f.body()), AutopilotKeys.B64)));
                text.append("\n").append(label).append(String.format(Locale.ROOT, ", %.1f–%.1f s of the video. ", a, b)).append(words(clips.get(Util.str(s, Keys.ID)), textless));
            }
            if (images.isEmpty()) continue;
            text.append("\n\nFor each scene write one line: “Scene N: OK” or “Scene N: ” and what's wrong: the picture doesn't show what the words say, "
                    + "text that is cut off, too small, misspelt or covered, a face or the main thing covered or out of frame, an empty, broken or ugly frame, "
                    + "a badly drawn character (no mouth, eyes or neck to be seen, the body or clothes over the face, a limb loose or in the wrong place, clothes that look like a plain block), "
                    + "the wrong character or place, or nothing moving when it should. A character drawn badly is the worst fault: say it first, in every scene it is in. Be exact and short; don't praise.");
            if (!focus.isBlank()) text.append(" Look closely at: ").append(focus);
            AutopilotLlm.Answer ans = ctx.llm("pictures", new AutopilotLlm.Ask("You review the pictures of a finished video against its script, for the person who made it.",
                    List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, text.toString(), Keys.IMAGES, images)), List.of(), 2048));
            all.append(ans.text().strip()).append('\n');
        }
        if (scenes.size() > MAX_SCENES) all.append("- Scenes after the first ").append(MAX_SCENES).append(" weren't looked at (").append(scenes.size() - MAX_SCENES).append(" more): look at those yourself if they matter, from their words and pictures.\n");
        return all.toString().strip();
    }

    /** (2026-12-24, found in a real run: four scenes were "missing" a text their layout never shows, and both reviews went on it) The templates that show no on-screen text. */
    private static Set<String> textless() throws IOException {
        Set<String> out = new java.util.HashSet<>();
        Map<String, Object> all = Util.map(Util.map(AutopilotTools.api("GET", null, "state").body()).get(Keys.TEMPLATES));
        for (Map<String, Object> t : Util.maps(all.get(Keys.TEMPLATES))) if (NO_TEXT.equals(Util.str(Util.map(t.get(Keys.SLOTS)), BIG_TEXT))) out.add(Util.str(t, Keys.ID));
        return out;
    }

    /** Whether the scene shows its on-screen text: its own choice of text style, else its template's. */
    static boolean showsText(Map<String, Object> clip, Set<String> textless) {
        String own = Util.str(Util.map(clip.get(Keys.OVERRIDES)), BIG_TEXT);
        return own.isEmpty() ? !textless.contains(Util.str(clip, Keys.TEMPLATE)) : !own.equals(NO_TEXT);
    }

    /** What the scene should show and say: its narration, on-screen text (when its layout shows one) and the voice's words with their times. */
    static String words(Map<String, Object> clip, Set<String> textless) {
        if (clip == null) return "";
        StringBuilder s = new StringBuilder();
        String nar = Util.str(clip, Keys.NARRATION).strip(), screen = Util.str(clip, Keys.ON_SCREEN_TEXT).strip();
        if (!nar.isEmpty()) s.append("Narration: “").append(Util.cut(nar, 500)).append("” ");
        if (!screen.isEmpty() && showsText(clip, textless)) s.append("On screen: “").append(Util.cut(screen, 200)).append("” ");
        else s.append("This scene's layout shows no title text, only captions: none is missing. ");
        List<Map<String, Object>> w = Util.maps(Util.map(clip.get(Keys.VOICE)).get(Keys.WORDS));
        if (!w.isEmpty()) {
            s.append("Voice words (seconds from the scene's voice start): ");
            for (Map<String, Object> x : w.subList(0, Math.min(w.size(), 60))) s.append(Util.str(x, Keys.WORD)).append(String.format(Locale.ROOT, "@%.1f ", Util.num(x, Keys.START)));
        }
        return s.toString().strip();
    }
}
