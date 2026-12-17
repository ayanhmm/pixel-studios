package pixelstudios.addons.autopilot.building;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.http.Resp;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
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
final class ApBuiltVideoCheck {
    private ApBuiltVideoCheck() {}

    static final String LOOK = "look", MEASURED = "measured", FINDINGS = "findings", LUFS = "lufs", PEAK_DB = "peak_db";   // the studio's final-checks answer
    /** A frame whose brightness spans fewer levels than this (of 256) looks like one flat colour. */
    static final int FLAT = 18;
    static final int MAX_SCENES = 40, LOOK_SCENES = 12, PER_LOOK = 6;
    private static final Pattern YMIN = Pattern.compile("lavfi\\.signalstats\\.YMIN=([\\d.]+)"), YMAX = Pattern.compile("lavfi\\.signalstats\\.YMAX=([\\d.]+)");

    static final ApTools.Tool TOOL = new ApTools.Tool("check_built_video", "reading",   // it only reads: allowed like the reading tools
           
            "Facts about a compiled video, measured with no model: its length against the project's target length, loudness (LUFS) and peak (dBFS), each scene's length, scenes that look blank, "
                    + "the studio's findings (black or still picture, dead air), and the sounds and voices it used next to the credit the video states. "
                    + "Run it after build_status says compiled and before telling the owner it's done, and quote its numbers in your report. look: true also shows three pictures of each scene to the model that reads pictures (costs tokens).",
            ApTools.schema("video_id", "string", "The video's id (r-…)", true, LOOK, "boolean", "true: also show 3 pictures of each scene to the picture-reading model (costs tokens)", false));

    static ApTools.Out run(ApCtx ctx, String rid, boolean look) throws IOException {
        Resp g = ApTools.api("GET", null, "reels", rid);
        if (g.status() != 200) return ApTools.Out.err(ApTools.bad(g));
        Map<String, Object> reel = U.map(g.body());
        if (!U.truthy(reel, Keys.FINAL)) return ApTools.Out.err("It isn't compiled yet: build_video first, then check it when build_status says compiled.");
        Resp ch = ApTools.api("POST", null, Map.of(Keys.WAIT, "1"), "reels", rid, "final-checks");
        if (ch.status() != 200) return ApTools.Out.err(ApTools.bad(ch));
        Map<String, Object> checks = U.map(ch.body()), measured = U.map(checks.get(MEASURED));
        List<Map<String, Object>> scenes = U.maps(checks.get(Keys.SCENES));

        double target = 0;
        String credit = "", projectName = "";
        Path fin = null, plan = null;
        List<Map<String, Object>> voiceCards = new ArrayList<>();
        synchronized (Store.LOCK) {
            Map<String, Object> live = Store.REELS.get(rid);
            Map<String, Object> project = live == null ? null : Records.project(live);
            if (project != null) {
                target = U.num(project, Keys.CLIP_LENGTH);
                projectName = U.str(project, Keys.NAME);
                for (Map<String, Object> v : U.maps(project.get(Keys.VOICES))) voiceCards.add(new LinkedHashMap<>(v));
            }
            if (live != null) {
                credit = U.str(live, Keys.CREDIT).isBlank() && project != null ? U.str(project, Keys.CREDIT) : U.str(live, Keys.CREDIT);
                for (Map<String, Object> v : U.maps(live.get(Keys.VOICES))) voiceCards.add(new LinkedHashMap<>(v));
                fin = pixelstudios.videos.FinishedChecks.finalFile(live);
                if (fin != null) plan = fin.resolveSibling("final-plan.json");
            }
        }

        StringBuilder out = new StringBuilder("Facts about the compiled video “" + U.str(reel, Keys.TITLE) + "” (" + rid + "), measured, no model:\n");
        if (U.truthy(reel, Keys.FINAL_STALE)) out.append("- Note: it changed after it was compiled; these facts are about the compiled file, which is out of date.\n");
        double dur = U.num(measured, Keys.DURATION);
        out.append("- Length: ").append(one(dur)).append(" s");
        if (target > 0) {
            double off = dur - target;
            out.append("; target ").append(one(target)).append(" s (project ").append(projectName.isBlank() ? "" : "“" + projectName + "” ").append("clip length): ")
                    .append(Math.abs(off) < 0.05 ? "on target" : one(Math.abs(off)) + " s " + (off > 0 ? "over" : "under") + String.format(Locale.ROOT, " (%.0f%%)", Math.abs(off) / target * 100));
        } else out.append("; the project sets no target length");
        out.append(".\n");
        out.append("- Loudness: ").append(measured.get(LUFS) == null ? "not measured" : one(U.num(measured, LUFS)) + " LUFS (whole video)")
                .append("; peak ").append(measured.get(PEAK_DB) == null ? "not measured" : one(U.num(measured, PEAK_DB)) + " dBFS").append(".\n");

        // scenes: their lengths and the ones whose middle looks like one flat colour
        Map<String, String> labels = new LinkedHashMap<>();
        if (scenes.isEmpty()) out.append("- Scenes: not known (compiled before the studio kept each scene's time; compile again for per-scene facts).\n");
        else {
            List<String> lens = new ArrayList<>();
            double min = Double.MAX_VALUE, max = 0;
            for (int i = 0; i < scenes.size(); i++) {
                Map<String, Object> s = scenes.get(i);
                double len = U.num(s, Keys.END) - U.num(s, Keys.START);
                labels.put(U.str(s, Keys.ID), "Scene " + (i + 1));
                lens.add((i + 1) + " " + one(len) + " s");
                min = Math.min(min, len); max = Math.max(max, len);
            }
            out.append("- Scenes: ").append(scenes.size()).append(" (shortest ").append(one(min)).append(" s, longest ").append(one(max)).append(" s): ").append(String.join(", ", lens)).append(".\n");
            if (fin != null && Files.isRegularFile(fin)) {
                List<String> blank = new ArrayList<>();
                for (int i = 0; i < Math.min(scenes.size(), MAX_SCENES); i++) {
                    Map<String, Object> s = scenes.get(i);
                    int span = span(fin, (U.num(s, Keys.START) + U.num(s, Keys.END)) / 2);
                    if (span >= 0 && span < FLAT) blank.add("scene " + (i + 1) + " (" + U.str(s, Keys.ID) + ", its middle spans " + span + " brightness levels of 256)");
                }
                out.append("- Blank-looking scenes (middle picture almost one flat colour): ").append(blank.isEmpty() ? "none" : String.join("; ", blank)).append(".\n");
            }
        }

        // the studio's own findings
        List<Map<String, Object>> findings = U.maps(checks.get(FINDINGS));
        if (findings.isEmpty()) out.append("- The studio's checks (loudness, voice over music, dead air, black or still picture): nothing found.\n");
        else {
            out.append("- The studio's checks found ").append(findings.size()).append(":\n");
            for (Map<String, Object> f : findings.subList(0, Math.min(findings.size(), 20)))
                out.append("  - ").append(labels.getOrDefault(U.str(f, Keys.CLIP), "Whole video")).append(", ").append(U.str(f, Keys.KIND)).append(": ").append(U.cut(U.str(f, Keys.TEXT), 200)).append('\n');
        }

        // credits: the sounds and voices used, next to the credit the video states
        out.append(credits(plan, credit, voiceCards));
        if (look) out.append(look(ctx, rid, scenes, labels));
        out.append("\nQuote these numbers when you tell the owner about this video (length against the target, loudness and peak, scenes, anything blank, credits); don't call it good without them.");
        return ApTools.Out.ok(out.toString());
    }

    /** The brightness span (YMAX − YMIN) of the frame at t, or -1 when ffmpeg can't say. */
    static int span(Path fin, double t) {
        U.Run r = U.run(List.of("ffmpeg", "-hide_banner", "-nostats", "-ss", String.format(Locale.ROOT, "%.3f", Math.max(0, t)), "-i", fin.toString(),
                "-frames:v", "1", "-vf", "signalstats,metadata=print", "-f", "null", "-"), null);
        String log = r.err() + "\n" + r.outText();
        Matcher a = YMIN.matcher(log), b = YMAX.matcher(log);
        if (!a.find() || !b.find()) return -1;
        return (int) Math.round(Double.parseDouble(b.group(1)) - Double.parseDouble(a.group(1)));
    }

    /** The Catalog sounds the compiled video used (its build plan), each with its licence and whether the stated credit names it; then the voices. */
    static String credits(Path plan, String credit, List<Map<String, Object>> voiceCards) {
        StringBuilder out = new StringBuilder("- Credit the video states: ").append(credit.isBlank() ? "none" : "“" + U.cut(credit.strip(), 300) + "”").append(".\n");
        Map<String, Object> p = plan == null ? null : StoreFiles.readJson(plan);
        if (p == null) return out.append("- Sounds used: not known (compiled before the studio kept its plan).\n").toString();
        Set<String> ids = new LinkedHashSet<>();
        int voiceTracks = 0;
        for (Map<String, Object> t : U.maps(U.map(p.get(Keys.AUDIO)).get(Keys.TRACKS))) { if (U.truthy(t, Keys.VOICE)) voiceTracks++; else if (!U.str(t, Keys.ID).isBlank()) ids.add(U.str(t, Keys.ID)); }
        String lower = credit.toLowerCase(Locale.ROOT);
        List<String> lines = new ArrayList<>();
        int unnamed = 0;
        synchronized (Store.LOCK) {
            for (String id : ids) {
                Map<String, Object> a = Store.AUDIO.get(id);
                if (a == null) { lines.add(id + " (not in the Catalog now)"); continue; }
                String name = U.str(a, Keys.NAME), creator = U.str(a, "creator"), licence = U.str(a, "license_name").isBlank() ? U.str(a, "license") : U.str(a, "license_name"), own = U.str(a, Keys.CREDIT);
                boolean named = !lower.isBlank() && ((!creator.isBlank() && lower.contains(creator.toLowerCase(Locale.ROOT))) || (!name.isBlank() && lower.contains(name.toLowerCase(Locale.ROOT)))
                        || (!own.isBlank() && lower.contains(own.toLowerCase(Locale.ROOT).strip())));
                boolean asks = !licence.isBlank() || !own.isBlank() || !creator.isBlank();
                if (asks && !named) unnamed++;
                lines.add("“" + name + "” (" + id + (licence.isBlank() ? ", no licence noted" : ", " + licence) + (creator.isBlank() ? "" : ", by " + creator)
                        + (own.isBlank() ? "" : ", its credit line “" + U.cut(own, 120) + "”") + (asks ? (named ? "; named in the video's credit" : "; NOT named in the video's credit") : "") + ")");
            }
        }
        out.append("- Catalog sounds used: ").append(lines.isEmpty() ? "none" : lines.size() + ": " + String.join("; ", lines)).append(".\n");
        if (unnamed > 0) out.append("- Sounds with a licence, creator or credit line that the stated credit doesn't name: ").append(unnamed).append(".\n");
        List<String> voices = new ArrayList<>();
        for (Map<String, Object> v : voiceCards) {
            String model = U.str(v, Keys.MODEL).isBlank() ? U.str(v, Keys.VOICE_MODEL) : U.str(v, Keys.MODEL);
            String one = U.str(v, Keys.NAME) + (model.isBlank() ? "" : " (" + model + ")");
            if (!one.isBlank() && !voices.contains(one)) voices.add(one);
        }
        out.append("- Voices: ").append(voiceTracks).append(" voice clip(s) in the mix").append(voices.isEmpty() ? "" : "; voice cards " + String.join(", ", voices)).append(".\n");
        return out.toString();
    }

    /** look: true: three pictures of each scene (up to 12 scenes) to the model that reads pictures, a line per scene. */
    static String look(ApCtx ctx, String rid, List<Map<String, Object>> scenes, Map<String, String> labels) throws IOException {
        if (scenes.isEmpty()) return "- Pictures: none (no scene times).\n";
        StringBuilder all = new StringBuilder("- What the picture-reading model saw (three moments of each scene):\n");
        List<Map<String, Object>> shown = scenes.subList(0, Math.min(scenes.size(), LOOK_SCENES));
        for (int from = 0; from < shown.size(); from += PER_LOOK) {
            List<Object> images = new ArrayList<>();
            StringBuilder names = new StringBuilder();
            for (Map<String, Object> s : shown.subList(from, Math.min(shown.size(), from + PER_LOOK))) {
                double a = U.num(s, Keys.START), b = U.num(s, Keys.END), len = Math.max(0.1, b - a);
                Resp f = ApTools.api("GET", null, Map.of(Keys.AT, String.format(Locale.ROOT, "%.2f,%.2f,%.2f", a + len * 0.2, a + len * 0.5, a + len * 0.85), Keys.HEIGHT, "200"), "reels", rid, "final-frames");
                if (f.status() != 200) { all.append("  - ").append(labels.get(U.str(s, Keys.ID))).append(": pictures couldn't be taken.\n"); continue; }
                images.add(U.obj(Keys.MIME, U.str(U.map(f.body()), Keys.MIME), AutopilotKeys.B64, U.str(U.map(f.body()), AutopilotKeys.B64)));
                names.append(names.length() == 0 ? "" : ", ").append(labels.get(U.str(s, Keys.ID)));
            }
            if (images.isEmpty()) continue;
            ApLlm.Answer ans = ctx.llm("pictures", new ApLlm.Ask("Say plainly what each picture shows. No judgement of quality.",
                    List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, "Each picture is one scene of a video, three moments side by side. In order: " + names
                            + ". For each, one line: “Scene N: ” then what is on screen in a few words, and “blank” if it is empty or one flat colour, “broken” if it looks corrupted.", Keys.IMAGES, images)), List.of(), 1024));
            for (String line : ans.text().strip().split("\n")) if (!line.isBlank()) all.append("  - ").append(U.cut(line.strip(), 200)).append('\n');
        }
        return all.toString();
    }

    static String one(double s) { return String.format(Locale.ROOT, "%.1f", s); }
}
