package pixelstudios.addons.autopilot.building;

import pixelstudios.videos.SceneMusic;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.http.Response;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * check_built_video (2026-12-17, owner: "improve auto-pilot efficiency"): facts about a compiled video, measured with
 * ffmpeg and no model, so Auto-pilot's report to the owner quotes numbers instead of "it looks good": its length against
 * the project's target, loudness and peak, each scene's length, scenes whose middle picture looks blank (almost one flat
 * colour), the studio's own findings (black or still picture, dead air), and the sounds and voices it used next to the
 * credit the video states. It gives facts, never a judgement. With look: true, three pictures of each scene also go to
 * the model that reads pictures, which costs tokens. Changes nothing.
 */
final class AutopilotBuiltVideoCheck {
    private AutopilotBuiltVideoCheck() {}

    static final String LOOK = "look", MEASURED = "measured", FINDINGS = "findings", LUFS = "lufs", PEAK_DB = "peak_db";   // the studio's final-checks answer
    /** A frame whose brightness spans fewer levels than this (of 256) looks like one flat colour. */
    static final int FLAT = 18;
    static final int MAX_SCENES = 40, LOOK_SCENES = 12, PER_LOOK = 6;
    private static final Pattern YMIN = Pattern.compile("lavfi\\.signalstats\\.YMIN=([\\d.]+)"), YMAX = Pattern.compile("lavfi\\.signalstats\\.YMAX=([\\d.]+)");

    static final AutopilotTools.Tool TOOL = new AutopilotTools.Tool("check_built_video", "reading",   // it only reads: allowed like the reading tools
           
            "Facts about a compiled video, with no model: length against the target, loudness and peak, scene lengths, blank-looking scenes, the studio's findings, and sounds used next to the credit. Run it once build_status says compiled.",
            AutopilotTools.schema("video_id", "string", "The video's id (r-…)", true, LOOK, "boolean", "true: also show 3 pictures of each scene to the picture model (costs tokens)", false));

    static AutopilotTools.Out run(AutopilotContext ctx, String rid, boolean look) throws IOException {
        Response g = AutopilotTools.api("GET", null, "reels", rid);
        if (g.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(g));
        Map<String, Object> reel = Util.map(g.body());
        if (!Util.truthy(reel, Keys.FINAL)) return AutopilotTools.Out.err("It isn't compiled yet: build_video first, then check it when build_status says compiled.");
        Response ch = AutopilotTools.api("POST", null, Map.of(Keys.WAIT, "1"), "reels", rid, "final-checks");
        if (ch.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(ch));
        Map<String, Object> checks = Util.map(ch.body()), measured = Util.map(checks.get(MEASURED));
        List<Map<String, Object>> scenes = Util.maps(checks.get(Keys.SCENES));

        double target = 0;
        String credit = "", projectName = "";
        Path fin = null, plan = null;
        List<Map<String, Object>> voiceCards = new ArrayList<>();
        synchronized (Store.LOCK) {
            Map<String, Object> live = Store.REELS.get(rid);
            Map<String, Object> project = live == null ? null : Records.project(live);
            if (project != null) {
                target = Util.num(project, Keys.CLIP_LENGTH);
                projectName = Util.str(project, Keys.NAME);
                for (Map<String, Object> v : Util.maps(project.get(Keys.VOICES))) voiceCards.add(new LinkedHashMap<>(v));
            }
            if (live != null) {
                credit = Util.str(live, Keys.CREDIT).isBlank() && project != null ? Util.str(project, Keys.CREDIT) : Util.str(live, Keys.CREDIT);
                for (Map<String, Object> v : Util.maps(live.get(Keys.VOICES))) voiceCards.add(new LinkedHashMap<>(v));
                fin = pixelstudios.videos.FinishedChecks.finalFile(live);
                if (fin != null) plan = fin.resolveSibling("final-plan.json");
            }
        }

        StringBuilder out = new StringBuilder("Facts about the compiled video “" + Util.str(reel, Keys.TITLE) + "” (" + rid + "), measured, no model:\n");
        if (SceneMusic.outOfDate(reel)) out.append("- Note: it changed after it was compiled; these facts are about the compiled file, which is out of date.\n");
        double dur = Util.num(measured, Keys.DURATION);
        out.append("- Length: ").append(one(dur)).append(" s");
        if (target > 0) {
            double off = dur - target;
            out.append("; target ").append(one(target)).append(" s (project ").append(projectName.isBlank() ? "" : "“" + projectName + "” ").append("clip length): ")
                    .append(Math.abs(off) < 0.05 ? "on target" : one(Math.abs(off)) + " s " + (off > 0 ? "over" : "under") + String.format(Locale.ROOT, " (%.0f%%)", Math.abs(off) / target * 100));
        } else out.append("; the project sets no target length");
        out.append(".\n");
        out.append("- Loudness: ").append(measured.get(LUFS) == null ? "not measured" : one(Util.num(measured, LUFS)) + " LUFS (whole video)")
                .append("; peak ").append(measured.get(PEAK_DB) == null ? "not measured" : one(Util.num(measured, PEAK_DB)) + " dBFS").append(".\n");

        // scenes: their lengths and the ones whose middle looks like one flat colour
        Map<String, String> labels = new LinkedHashMap<>();
        if (scenes.isEmpty()) out.append("- Scenes: not known (compiled before the studio kept each scene's time; compile again for per-scene facts).\n");
        else {
            List<String> lens = new ArrayList<>();
            double min = Double.MAX_VALUE, max = 0;
            for (int i = 0; i < scenes.size(); i++) {
                Map<String, Object> s = scenes.get(i);
                double len = Util.num(s, Keys.END) - Util.num(s, Keys.START);
                labels.put(Util.str(s, Keys.ID), "Scene " + (i + 1));
                lens.add((i + 1) + " " + one(len) + " s");
                min = Math.min(min, len); max = Math.max(max, len);
            }
            out.append("- Scenes: ").append(scenes.size()).append(" (shortest ").append(one(min)).append(" s, longest ").append(one(max)).append(" s): ").append(String.join(", ", lens)).append(".\n");
            if (fin != null && Files.isRegularFile(fin)) {
                List<String> blank = new ArrayList<>();
                for (int i = 0; i < Math.min(scenes.size(), MAX_SCENES); i++) {
                    Map<String, Object> s = scenes.get(i);
                    int span = span(fin, (Util.num(s, Keys.START) + Util.num(s, Keys.END)) / 2);
                    if (span >= 0 && span < FLAT) blank.add("scene " + (i + 1) + " (" + Util.str(s, Keys.ID) + ", its middle spans " + span + " brightness levels of 256)");
                }
                out.append("- Blank-looking scenes (middle picture almost one flat colour): ").append(blank.isEmpty() ? "none" : String.join("; ", blank)).append(".\n");
            }
        }

        // the studio's own findings
        List<Map<String, Object>> findings = Util.maps(checks.get(FINDINGS));
        if (findings.isEmpty()) out.append("- The studio's checks (loudness, voice over music, dead air, black or still picture): nothing found.\n");
        else {
            out.append("- The studio's checks found ").append(findings.size()).append(":\n");
            for (Map<String, Object> f : findings.subList(0, Math.min(findings.size(), 20)))
                out.append("  - ").append(labels.getOrDefault(Util.str(f, Keys.CLIP), "Whole video")).append(", ").append(Util.str(f, Keys.KIND)).append(": ").append(Util.cut(Util.str(f, Keys.TEXT), 200)).append('\n');
        }

        // credits: the sounds and voices used, next to the credit the video states
        out.append(credits(plan, credit, voiceCards));
        if (look) out.append(look(ctx, rid, scenes, labels));
        out.append("\nQuote these numbers when you tell the owner about this video (length against the target, loudness and peak, scenes, anything blank, credits); don't call it good without them.");
        return AutopilotTools.Out.ok(out.toString());
    }

    /** The brightness span (YMAX − YMIN) of the frame at t, or -1 when ffmpeg can't say. */
    static int span(Path fin, double t) {
        Util.Run r = Util.run(List.of("ffmpeg", "-hide_banner", "-nostats", "-ss", String.format(Locale.ROOT, "%.3f", Math.max(0, t)), "-i", fin.toString(),
                "-frames:v", "1", "-vf", "signalstats,metadata=print", "-f", "null", "-"), null);
        String log = r.err() + "\n" + r.outText();
        Matcher a = YMIN.matcher(log), b = YMAX.matcher(log);
        if (!a.find() || !b.find()) return -1;
        return (int) Math.round(Double.parseDouble(b.group(1)) - Double.parseDouble(a.group(1)));
    }

    /** The Catalog sounds the compiled video used (its build plan), each with its licence and whether the stated credit names it; then the voices. */
    static String credits(Path plan, String credit, List<Map<String, Object>> voiceCards) {
        StringBuilder out = new StringBuilder("- Credit the video states: ").append(credit.isBlank() ? "none" : "“" + Util.cut(credit.strip(), 300) + "”").append(".\n");
        Map<String, Object> p = plan == null ? null : StoreFiles.readJson(plan);
        if (p == null) return out.append("- Sounds used: not known (compiled before the studio kept its plan).\n").toString();
        Set<String> ids = new LinkedHashSet<>();
        int voiceTracks = 0;
        for (Map<String, Object> t : Util.maps(Util.map(p.get(Keys.AUDIO)).get(Keys.TRACKS))) { if (Util.truthy(t, Keys.VOICE)) voiceTracks++; else if (!Util.str(t, Keys.ID).isBlank()) ids.add(Util.str(t, Keys.ID)); }
        String lower = credit.toLowerCase(Locale.ROOT);
        List<String> lines = new ArrayList<>();
        int unnamed = 0;
        synchronized (Store.LOCK) {
            for (String id : ids) {
                Map<String, Object> a = Store.AUDIO.get(id);
                if (a == null) { lines.add(id + " (not in the Catalog now)"); continue; }
                String name = Util.str(a, Keys.NAME), creator = Util.str(a, "creator"), licence = Util.str(a, "license_name").isBlank() ? Util.str(a, "license") : Util.str(a, "license_name"), own = Util.str(a, Keys.CREDIT);
                boolean named = !lower.isBlank() && ((!creator.isBlank() && lower.contains(creator.toLowerCase(Locale.ROOT))) || (!name.isBlank() && lower.contains(name.toLowerCase(Locale.ROOT)))
                        || (!own.isBlank() && lower.contains(own.toLowerCase(Locale.ROOT).strip())));
                boolean asks = !licence.isBlank() || !own.isBlank() || !creator.isBlank();
                if (asks && !named) unnamed++;
                lines.add("“" + name + "” (" + id + (licence.isBlank() ? ", no licence noted" : ", " + licence) + (creator.isBlank() ? "" : ", by " + creator)
                        + (own.isBlank() ? "" : ", its credit line “" + Util.cut(own, 120) + "”") + (asks ? (named ? "; named in the video's credit" : "; NOT named in the video's credit") : "") + ")");
            }
        }
        out.append("- Catalog sounds used: ").append(lines.isEmpty() ? "none" : lines.size() + ": " + String.join("; ", lines)).append(".\n");
        if (unnamed > 0) out.append("- Sounds with a licence, creator or credit line that the stated credit doesn't name: ").append(unnamed).append(".\n");
        List<String> voices = new ArrayList<>();
        for (Map<String, Object> v : voiceCards) {
            String model = Util.str(v, Keys.MODEL).isBlank() ? Util.str(v, Keys.VOICE_MODEL) : Util.str(v, Keys.MODEL);
            String one = Util.str(v, Keys.NAME) + (model.isBlank() ? "" : " (" + model + ")");
            if (!one.isBlank() && !voices.contains(one)) voices.add(one);
        }
        out.append("- Voices: ").append(voiceTracks).append(" voice clip(s) in the mix").append(voices.isEmpty() ? "" : "; voice cards " + String.join(", ", voices)).append(".\n");
        return out.toString();
    }

    /** look: true: three pictures of each scene (up to 12 scenes) to the model that reads pictures, a line per scene. */
    static String look(AutopilotContext ctx, String rid, List<Map<String, Object>> scenes, Map<String, String> labels) throws IOException {
        if (scenes.isEmpty()) return "- Pictures: none (no scene times).\n";
        StringBuilder all = new StringBuilder("- What the picture-reading model saw (three moments of each scene):\n");
        List<Map<String, Object>> shown = scenes.subList(0, Math.min(scenes.size(), LOOK_SCENES));
        for (int from = 0; from < shown.size(); from += PER_LOOK) {
            List<Object> images = new ArrayList<>();
            StringBuilder names = new StringBuilder();
            for (Map<String, Object> s : shown.subList(from, Math.min(shown.size(), from + PER_LOOK))) {
                double a = Util.num(s, Keys.START), b = Util.num(s, Keys.END), len = Math.max(0.1, b - a);
                Response f = AutopilotTools.api("GET", null, Map.of(Keys.AT, String.format(Locale.ROOT, "%.2f,%.2f,%.2f", a + len * 0.2, a + len * 0.5, a + len * 0.85), Keys.HEIGHT, "200"), "reels", rid, "final-frames");
                if (f.status() != 200) { all.append("  - ").append(labels.get(Util.str(s, Keys.ID))).append(": pictures couldn't be taken.\n"); continue; }
                images.add(Util.obj(Keys.MIME, Util.str(Util.map(f.body()), Keys.MIME), AutopilotKeys.B64, Util.str(Util.map(f.body()), AutopilotKeys.B64)));
                names.append(names.length() == 0 ? "" : ", ").append(labels.get(Util.str(s, Keys.ID)));
            }
            if (images.isEmpty()) continue;
            AutopilotLlm.Answer ans = ctx.llm("pictures", new AutopilotLlm.Ask("Say plainly what each picture shows. No judgement of quality.",
                    List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, "Each picture is one scene of a video, three moments side by side. In order: " + names
                            + ". For each, one line: “Scene N: ” then what is on screen in a few words, and “blank” if it is empty or one flat colour, “broken” if it looks corrupted.", Keys.IMAGES, images)), List.of(), 1024));
            for (String line : ans.text().strip().split("\n")) if (!line.isBlank()) all.append("  - ").append(Util.cut(line.strip(), 200)).append('\n');
        }
        return all.toString();
    }

    static String one(double s) { return String.format(Locale.ROOT, "%.1f", s); }
}
