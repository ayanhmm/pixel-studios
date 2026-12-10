package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes under /api/reels/&lt;id&gt;/…: clips, order, build, reveal. Runs under Store.LOCK. */
final class Clips {
    private Clips() {}

    static Api.Resp route(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        Map<String, Object> body = q.body();
        String m = q.method();
        List<Map<String, Object>> clips = U.maps(reel.get("clips"));
        if (sub.equals(List.of("clips")) && m.equals("POST")) {
            if (U.list(reel.get("clips")).size() >= Import.MAX_SCENES) return Api.Resp.err(400, "A video has at most " + Import.MAX_SCENES + " scenes.");   // (2026-12-02 #20h)
            String bad = Scenes.sceneError(body);
            if (bad != null) return Api.Resp.err(400, bad);
            Map<String, Object> clip = Scenes.clipFrom(body);
            U.list(reel.get("clips")).add(clip);
            if (clip.containsKey("_names")) { Scenes.linkStory(reel, null); StoreSaves.saveReel(reel); }
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Api.Resp.ok(Model.clipOut(reel, clip));
        }
        if (sub.equals(List.of("sfx-times")) && m.equals("POST")) {   // {clips: {clip id: [{audio, at: s into the scene, volume?}]}}: when each scene's SFX play
            Map<String, Object> by = U.map(body.get("clips"));
            for (var e : by.entrySet()) {
                Map<String, Object> c = Model.findClip(reel, e.getKey());
                if (c == null) return Api.Resp.err(400, "no scene " + e.getKey());
                if (!(e.getValue() instanceof List) || U.list(e.getValue()).size() > 48) return Api.Resp.err(400, "each scene has a list of at most 48 sounds");   // its template's (12) and its pictures' movements' (36)
                for (Object o : U.list(e.getValue())) {
                    Map<String, Object> x = U.map(o);
                    if (!Store.AUDIO.containsKey(U.str(x, "audio")) || !(x.get("at") instanceof Number) || U.num(x, "at") < 0 || U.num(x, "at") > 120 || U.num(x, "volume") < 0 || U.num(x, "volume") > 300)
                        return Api.Resp.err(400, "each sound is {audio: a Catalog → Audios id, at: 0–120 s, volume?: 0–300}");
                }
            }
            String badV = VoiceMore.timesError(reel, body.get("voices"));   // (2026-12-08) {clip id: [{audio, at}]}: when each voice piece after the first starts
            if (badV != null) return Api.Resp.err(400, badV);
            Map<String, Object> notes = U.map(body.get("camera_notes"));   // {clip id: "" | why its camera used its seconds} (2026-12-01)
            for (var e : notes.entrySet()) {
                if (Model.findClip(reel, e.getKey()) == null) return Api.Resp.err(400, "no scene " + e.getKey());
                if (!(e.getValue() instanceof String) || U.str(notes, e.getKey()).length() > 300) return Api.Resp.err(400, "a camera note is text (at most 300)");
            }
            for (var e : by.entrySet()) {
                Map<String, Object> c = Model.findClip(reel, e.getKey());
                List<Object> ts = new ArrayList<>(U.list(e.getValue()));
                if (ts.isEmpty()) c.remove("sfx_times"); else c.put("sfx_times", ts);
                StoreSaves.saveClip(reel, c);
            }
            for (var e : notes.entrySet()) {
                Map<String, Object> c = Model.findClip(reel, e.getKey());
                if (U.str(notes, e.getKey()).isBlank()) c.remove("camera_note"); else c.put("camera_note", U.str(notes, e.getKey()));
                StoreSaves.saveClip(reel, c);
            }
            for (var e : U.map(body.get("voices")).entrySet()) {
                Map<String, Object> c = Model.findClip(reel, e.getKey());
                List<Object> ts = new ArrayList<>(U.list(e.getValue()));
                if (ts.isEmpty()) c.remove("voice_times"); else c.put("voice_times", ts);
                StoreSaves.saveClip(reel, c);
            }
            return Api.Resp.ok(U.obj("ok", true, "clips", by.size()));
        }
        if (sub.equals(List.of("order")) && m.equals("POST")) {
            List<String> order = new ArrayList<>();
            for (Object o : U.list(body.get("clip_ids"))) order.add(String.valueOf(o));
            List<String> have = new ArrayList<>();
            for (Map<String, Object> c : clips) have.add(U.str(c, "id"));
            List<String> a = new ArrayList<>(order), b = new ArrayList<>(have);
            a.sort(null);
            b.sort(null);
            if (!a.equals(b)) return Api.Resp.err(400, "clip_ids must list every clip exactly once");
            U.list(reel.get("clips")).sort((x, y) -> order.indexOf(U.str(U.map(x), "id")) - order.indexOf(U.str(U.map(y), "id")));
            reel.put("final_stale", U.truthy(reel, "final"));
            StoreSaves.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (sub.equals(List.of("build")) && m.equals("POST")) return Builds.request(reel, U.str(body, "run"));   // put in the build queue (Builds); ?wait=1 waits for it (Api)
        // ---- a copy to keep or share without posting: the finished video, one of its formats, or one clip cropped,
        // saved in user-data/work/exports/ under a readable name and shown in Finder
        if (sub.equals(List.of("reveal")) && m.equals("POST")) {
            String which = body.containsKey("what") ? U.str(body, "what") : "final";
            Path target = switch (which) {
                case "final" -> U.truthy(reel, "final") ? Config.UD.resolve(U.str(reel, "final")) : Store.reelDir(reel);
                case "downloads" -> Store.downloadsDir(reel);
                default -> Store.reelDir(reel);
            };
            if (which.equals("downloads")) Files.createDirectories(target);
            if (Files.exists(target)) {
                if (Files.isRegularFile(target)) U.run("open", "-R", target.toString());
                else U.run("open", target.toString());
            }
            return Api.Resp.ok(U.obj("ok", true));
        }
        if (sub.size() == 4 && sub.get(0).equals("publish") && Store.PLATFORMS.contains(sub.get(1)) && sub.get(3).equals("mark") && q.method().equals("POST"))
            return mark(q, reel, sub.get(1), sub.get(2));
        if (sub.size() >= 2 && sub.get(0).equals("clips")) return clip(q, reel, sub);
        return null;
    }

    // ------------------------------------------------------------ /reels/<id>/publish/<platform>/<account>/mark
    /** Marked by hand: {posted: true, url?} (it was posted another way) or {posted: false} (it isn't up). Needs no add-on;
     *  uploading, scheduling and the rest of publishing are the publishing add-on's routes. */
    private static Api.Resp mark(Api.Req q, Map<String, Object> reel, String platform, String account) {
        Map<String, Object> body = q.body();
        if (Accounts.get(platform, account) == null) return Api.Resp.err(404, "No such " + Accounts.name(platform) + " account.");
        if (!(body.get("posted") instanceof Boolean on)) return Api.Resp.err(400, "posted is true or false");
        String url = U.str(body, "url").strip();
        if (!url.isEmpty() && !url.matches("https?://\\S{3,500}")) return Api.Resp.err(400, "url is the post's address (https://…)");
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        Posts.keepSettings(rec, platform);
        if (on) {
            rec.put("status", "posted"); rec.put("posted_at", U.stamp()); rec.put("manual", true);
            if (!url.isEmpty()) rec.put("permalink", url);
        }
        StoreSaves.savePublish(reel, platform, account);
        return Api.Resp.ok(Model.reelOut(reel));
    }

    /** What a scene's copy leaves out: its own video and what came with it (made, downloaded, cropped, trimmed), its made
     *  voice (a copy makes its own), and what the studio works out again (SFX times, camera notes). Every other field is
     *  copied, so a field added later is copied too: its template's own settings, cast (each one's place and size),
     *  layers, morphs, variants, SFX, elements, background, voice pick, words, watermark choice. */
    static final List<String> NOT_COPIED = List.of("id", "status", "original", "error", "source_name", "source_site", "rendered", "rendering",
            "duration", "width", "height", "edit", "crop", "voice", "voice_remake", "voice_missing", "sfx_times", "voice_times", "camera_note", "waiting_since", "_v", "_at");
    static Map<String, Object> duplicate(Map<String, Object> clip) {
        @SuppressWarnings("unchecked") Map<String, Object> copy = (Map<String, Object>) Json.parse(Json.write(clip));
        NOT_COPIED.forEach(copy::remove);
        Map<String, Object> out = ReelRoutes.newClip(U.str(copy, "prompt"));
        copy.forEach((k, v) -> { if (!out.containsKey(k) || k.equals("prompt")) out.put(k, v); });
        String n = U.str(clip, "name");
        out.put("name", n.isBlank() ? "" : U.head(n + " (copy)", Scenes.MAX_NAME));
        return out;
    }

    // ------------------------------------------------------------ /reels/<id>/clips/<cid>[/action]
    private static Api.Resp clip(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        Map<String, Object> body = q.body();
        String m = q.method();
        Map<String, Object> clip = Model.findClip(reel, sub.get(1));
        if (clip == null) return Api.Resp.err(404, "Clip not found");
        String action = sub.size() > 2 ? sub.get(2) : "";
        if (action.equals("template-spec") && m.equals("GET")) return Api.Resp.ok(TemplateSpec.sceneSpec(reel, clip));   // what to make, exactly
        switch (action) {
            case "" -> {
                if (m.equals("POST")) {
                    if (body.containsKey("crop") && body.get("crop") != null) {
                        String bad = ProjectChecks.cropError(U.map(body.get("crop")));
                        if (bad != null) return Api.Resp.err(400, "Crop: " + bad);
                    }
                    String badMark = Brand.error(body.get("brand"));
                    if (badMark != null) return Api.Resp.err(400, "Watermark: " + badMark);
                    String badEdit = Media.editError(body.get("edit"));
                    if (badEdit != null) return Api.Resp.err(400, "Edit: " + badEdit);
                    if (body.containsKey("name")) {   // its own name (double-click it on the video's page); empty = a "Clip <n>" name again (ClipNames), never changed by moving it
                        String nm = U.str(body, "name").strip();
                        if (nm.length() > Scenes.MAX_NAME) return Api.Resp.err(400, "Clip names are at most " + Scenes.MAX_NAME + " characters.");
                        body.put("name", nm);
                    }
                    if (body.containsKey("image_refs")) {   // the story's characters and places in this clip
                        if (!(body.get("image_refs") instanceof List)) return Api.Resp.err(400, "image_refs must be a list of ids (its characters, places and things).");
                        for (Object o : U.list(body.get("image_refs"))) if (Story.item(reel, String.valueOf(o)) == null) return Api.Resp.err(400, "No character or place '" + o + "' in this video.");
                    }
                    if (body.containsKey("images")) {   // this scene's own pictures, from your images: {place, characters, things}
                        String bad = TemplateLayerChecks.picturesError(body.get("images"), reel);
                        if (bad != null) return Api.Resp.err(400, "Images: " + bad);
                    }
                    if (body.containsKey("bg")) {   // its background besides the place picture: a video, and motion over a picture
                        String bad = Videos.bgError(body.get("bg"), reel);
                        if (bad != null) return Api.Resp.err(400, "BG: " + bad);
                    }
                    if (body.containsKey("voice_remake") && body.get("voice_remake") != null && !(body.get("voice_remake") instanceof Boolean)) return Api.Resp.err(400, "voice_remake is true or false");
                    if (body.containsKey("voice_pick")) {   // which of the project's voices speaks it: "" (the default), "same" (the scene before's), or a voice's id
                        String vp = U.str(body, "voice_pick");
                        if (!vp.isEmpty() && !vp.equals("same") && ProjectVoices.voicesFor(reel).stream().noneMatch(x -> U.str(x, "id").equals(vp)))
                            return Api.Resp.err(400, "voice_pick is \"\", \"same\" or one of the video's or project's voices");
                    }
                    String badScene = Scenes.sceneError(body);
                    if (badScene == null && body.get("voice_more") != null) badScene = VoiceMore.error(body.get("voice_more"), true);   // (2026-12-08) as exported, words and all (the Voice tab uses voice-more)
                    if (badScene == null) badScene = TemplateLayerChecks.tweaksError(reel, clip, body);   // its own settings for its template's parts
                    if (badScene == null && body.get("elements") instanceof List) {   // (2026-12-01) its own background elements: only the video's or project's ready ones
                        int i = 0;
                        Map<String, Object> video = Scenes.effective(Model.project(reel), reel);   // its template's own elements count too (a scene may change their settings)
                        String tid = body.containsKey("template") ? String.valueOf(TemplateNeeds.resolve(body.get("template"))) : U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
                        List<Map<String, Object>> tplEls = U.maps(U.map(Templates.rawTemplate(tid)).get("elements"));
                        for (Map<String, Object> e : U.maps(body.get("elements"))) { i++; if (!Cards.ownElement(reel, e) && !ImportRun.Run.sameEl(tplEls, U.obj("element", TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get("element")), "image", U.str(e, "image")))) { badScene = "elements: element " + i + " (" + U.str(e, "element") + ", " + (U.truthy(e, "image") ? U.str(e, "image") : "no picture") + ") isn't one of this video's or its project's ready elements (Components → Elements) or its template's: add it there first"; break; } }
                    }
                    if (badScene != null) return Api.Resp.err(400, "Scene: " + badScene);
                    String saidBefore = VoiceRetime.said(clip);
                    Map<String, String> followersBefore = ProjectVoices.followers(reel, clip);   // (code review 2026-12-08 #21) the scenes after it speaking with "the same voice"
                    Scenes.applyScene(clip, body);   // narration, on-screen text, camera, length, maker
                    for (String k : List.of("prompt", "crop", "description", "brand", "edit", "name", "image_refs")) if (body.containsKey(k)) clip.put(k, body.get(k));
                    if (body.containsKey("voice_pick")) { if (U.str(body, "voice_pick").isEmpty()) clip.remove("voice_pick"); else clip.put("voice_pick", U.str(body, "voice_pick")); }
                    if (body.containsKey("voice_more")) { List<Object> vm = body.get("voice_more") == null ? List.of() : U.list(body.get("voice_more")); if (vm.isEmpty()) { clip.remove("voice_more"); clip.remove("voice_times"); } else { clip.put("voice_more", new ArrayList<>(vm)); VoiceMore.pruneTimes(clip); } }
                    // (2026-12-01) its voice is made again (at Compile, or making every scene) only when this is on; it goes off once it's made
                    if (body.containsKey("voice_remake")) { if (Boolean.TRUE.equals(body.get("voice_remake"))) clip.put("voice_remake", true); else clip.remove("voice_remake"); }
                    // (2026-12-01) what it says changed (its words, lines, emotion, speed, pause or voice) and it has a voice: Needs
                    // remake turns on by itself, unless this edit sets it
                    // (2026-12-02) a recorded or uploaded voice is never remade by a model because the words changed: its
                    // Voice tab says to time its words again (or to record it again)
                    else if (clip.get("voice") instanceof Map<?, ?> vm && !List.of("upload", "recording").contains(String.valueOf(vm.get("source"))) && !saidBefore.equals(VoiceRetime.said(clip))) clip.put("voice_remake", true);
                    ProjectVoices.remakeFollowers(reel, clip, followersBefore);
                    if (body.containsKey("images")) {   // empty or null = the story's pictures again
                        Map<String, Object> pics = TemplateLayerChecks.cleanPictures(body.get("images"));
                        if (pics.isEmpty()) clip.remove("images"); else clip.put("images", pics);
                    }
                    if (body.containsKey("bg")) { Map<String, Object> bg = Videos.cleanBg(body.get("bg")); if (bg.isEmpty()) clip.remove("bg"); else clip.put("bg", bg); }
                    Story.refsToImages(reel, clip);   // "In this scene" ticks (image_refs) become its own pictures
                    if (List.of("cast", "sfx", "template_settings", "images", "voice_more", "template").stream().anyMatch(body::containsKey)) TemplateMembers.unpointScene(reel, clip);   // (2026-12-08) nothing pointing at a character or thing it doesn't have
                    if (body.containsKey("edit") && U.num(clip, "duration") > 0) {   // the end is never past the clip's length; no edit = the whole clip
                        double d = U.num(clip, "duration");
                        Map<String, Object> e = body.get("edit") == null ? U.obj("start", 0.0, "end", U.round3(d)) : U.map(clip.get("edit"));
                        if (U.num(e, "end") <= 0 || U.num(e, "end") > d) e.put("end", U.round3(d));
                        clip.put("edit", e);
                        body.put("edit", e);
                    }
                    if (body.containsKey("crop") || body.containsKey("brand") || body.containsKey("edit")) {   // null = use the video's (or project's) again
                        if (body.containsKey("crop") && body.get("crop") == null) clip.remove("crop");
                        if (body.containsKey("brand") && body.get("brand") == null) clip.remove("brand");
                        if (body.containsKey("edit") && body.get("edit") == null) clip.remove("edit");
                        if (U.truthy(reel, "final")) reel.put("final_stale", true);
                        StoreSaves.saveReel(reel);
                    }
                    StoreSaves.saveClip(reel, clip);
                    return Api.Resp.ok(Model.clipOut(reel, clip));
                }
                if (m.equals("DELETE")) {
                    int at = U.list(reel.get("clips")).indexOf(clip);
                    U.list(reel.get("clips")).remove(clip);
                    String label = U.str(clip, "on_screen_text").isBlank() ? "Scene " + (at + 1) : U.str(clip, "on_screen_text");   // into Recently deleted
                    Bin.put("clip", label + " (in “" + U.str(reel, "title") + "”)", java.util.Arrays.asList(Store.clipPath(reel, U.str(clip, "id")), Bin.ud(U.str(clip, "original"))),
                            U.obj("id", U.str(clip, "id"), "reel", U.str(reel, "id"), "index", at));
                    reel.put("final_stale", U.truthy(reel, "final"));
                    StoreSaves.saveReel(reel);
                    return Api.Resp.ok(U.obj("ok", true));
                }
            }
            case "duplicate" -> {   // (2026-12-08, Ayan: "the entire scene is not getting duplicated") everything that says what it shows, right after it
                if (!m.equals("POST")) return null;
                if (U.list(reel.get("clips")).size() >= Import.MAX_SCENES) return Api.Resp.err(400, "A video has at most " + Import.MAX_SCENES + " scenes.");
                Map<String, Object> copy = duplicate(clip);
                U.list(reel.get("clips")).add(U.list(reel.get("clips")).indexOf(clip) + 1, copy);
                StoreSaves.saveClip(reel, copy);
                StoreSaves.saveReel(reel);
                return Api.Resp.ok(Model.clipOut(reel, copy));
            }
            case "await" -> {
                clip.put("status", "waiting");
                clip.put("waiting_since", U.now());
                clip.put("error", "");
                StoreSaves.saveClip(reel, clip);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            case "cancel" -> {
                clip.remove("waiting_since");
                clip.put("status", U.truthy(clip, "original") ? "ready" : "new");
                StoreSaves.saveClip(reel, clip);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            case "reprocess" -> {
                if (!U.truthy(clip, "original")) return Api.Resp.err(400, "No video in this clip yet.");
                Media.reprocess(reel, clip);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            case "upload" -> {
                String name = Path.of(q.filename()).getFileName().toString();
                if (!Main.VIDEO_EXT.contains(Main.ext(Path.of(name))) || q.upload() == null) return Api.Resp.err(400, "Not a video file.");
                markManual(clip, name);
                Media.attachFile(reel, clip, q.upload(), true);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            case "import" -> {
                String p = U.str(body, "path");
                if (p.startsWith("~")) p = System.getProperty("user.home") + p.substring(1);
                Path src = Path.of(p.isEmpty() ? "." : p);
                if (!Files.isRegularFile(src) || !Main.VIDEO_EXT.contains(Main.ext(src)))
                    return Api.Resp.err(400, "path must be an existing video file");
                markManual(clip, src.getFileName().toString());
                Media.attachFile(reel, clip, src, U.truthy(body, "move"));
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            default -> { }
        }
        return null;
    }

    private static void markManual(Map<String, Object> clip, String name) {
        clip.put("source_name", name);
        clip.put("source_site", "");
        clip.put("source_url", "");
        clip.put("source_page", "");
        clip.put("source_manual", true);
    }

    /** "<name>.mp4" in dir, or "<name> (2).mp4" … if that's taken: an export never replaces an earlier one. */
    /** A copy to keep or share without posting: the finished video, one of its formats, or one clip cropped, saved in
     *  user-data/work/exports/ under a readable name and shown in Finder. (code review 2026-12-02 #7) What it needs is
     *  read under the lock (and its file name taken), then ffmpeg runs outside it, so the studio isn't frozen meanwhile. */
    static Api.Resp export(String rid, Map<String, Object> body) throws IOException {
        Path src = null, dst, made = null;
        List<Media.Part> parts = null;
        String warning = null;   // a copy without the watermarks it should have
        int[] size = null;
        double speed;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "Reel not found");
            List<Map<String, Object>> clips = U.maps(reel.get("clips"));
            String what = U.truthy(body, "what") ? U.str(body, "what") : "final";
            // how fast the copy plays (2026-12-01): 1 = as built; the name says the speed ("… (1.5x).mp4")
            speed = body.get("speed") == null ? 1 : body.get("speed") instanceof Number n ? n.doubleValue() : -1;
            if (!Media.exportSpeedOk(speed)) return Api.Resp.err(400, "speed must be 0.25 to 3 (1 = as built).");
            speed = Math.round(speed * 100) / 100.0;
            String fast = speed == 1 ? "" : " (" + (speed == Math.rint(speed) ? String.valueOf((int) speed) : String.valueOf(speed)) + "x)";
            Path dir = Layout.dir("exports");
            Files.createDirectories(dir);
            String title = Media.readableName(reel, U.obj(), "x.mp4").replaceFirst(" - clip \\d+\\.mp4$", "");
            Map<String, Object> project = Model.project(reel);
            if (what.startsWith("clip:")) {
                Map<String, Object> c = Model.findClip(reel, what.substring(5));
                if (c == null || !U.truthy(c, "original")) return Api.Resp.err(400, "That clip has no video yet.");
                int n = clips.indexOf(c) + 1;
                dst = freeName(dir, title + " - clip " + n + fast);
                made = dir.resolve("." + U.hex(6) + ".mp4");
                parts = List.of(new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"),
                        Brand.effective(project, reel, c), new java.util.LinkedHashMap<>(U.map(c.get("edit")))));
                size = Model.SIZES.get(Model.projectFormat(project));
                if (AddOns.watermarks() == null && !parts.get(0).brand().isEmpty()) warning = "This copy has no watermark: the clip is set to carry one. " + AddOns.NO_WATERMARKS;
            } else {
                if (!U.truthy(reel, "final")) return Api.Resp.err(400, "Build the video first.");
                if (U.truthy(reel, "final_stale")) return Api.Resp.err(400, "The clips changed since the last build. Rebuild first, so the copy is current.");
                if (Brand.stale(reel)) return Api.Resp.err(400, "The last build has no watermark. Rebuild first, so the copy has it.");
                if (Brand.unmarked(reel)) warning = Brand.warning();
                String name;
                if (what.equals("final")) { src = Config.UD.resolve(U.str(reel, "final")); name = title; }
                else {
                    Map<String, Object> b = U.map(U.map(reel.get("final_versions")).get(what));
                    Map<String, Object> v = Model.versions(project).stream().filter(x -> U.str(x, "id").equals(what)).findFirst().orElse(null);
                    if (!U.truthy(b, "file") || v == null) return Api.Resp.err(400, "That format isn't built yet. Rebuild first.");
                    src = Config.UD.resolve(U.str(b, "file"));
                    name = title + " - " + U.str(v, "name").replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
                    Map<String, Object> post = U.map(reel.get("post"));   // (2026-12-08) the formats are built at Compile: the edit isn't in them
                    if (U.truthy(post, "use") && U.str(reel, "final").equals(U.str(post, "file")))
                        warning = "This format is the compiled video: the post-production edits are only in the main Final video.";
                }
                dst = freeName(dir, name + fast);
            }
            Files.createFile(dst);   // its name is taken now: a second export at the same time gets "(2)"
        }
        try {
            if (parts != null) {
                Media.build(parts, size, made);
                if (speed != 1) Media.speedUp(made, dst, speed);
                else Files.move(made, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else if (speed == 1) Files.copy(src, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            else Media.speedUp(src, dst, speed);
        } catch (RuntimeException | IOException e) {
            U.deleteQuietly(dst);
            return Api.Resp.err(500, String.valueOf(e.getMessage()));
        } finally {
            if (made != null) U.deleteQuietly(made);
        }
        if (!U.truthy(body, "quiet")) U.run("open", "-R", dst.toString());
        Map<String, Object> out = U.obj("file", Store.udRel(dst), "name", dst.getFileName().toString());
        if (warning != null) out.put("warning", warning);
        return Api.Resp.ok(out);
    }

    static Path freeName(Path dir, String name) {
        if (name.isBlank()) name = "Video";
        Path f = dir.resolve(name + ".mp4");
        for (int n = 2; Files.exists(f); n++) f = dir.resolve(name + " (" + n + ").mp4");
        return f;
    }
}
