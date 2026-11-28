package pixelstudios;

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
            String bad = Scenes.sceneError(body);
            if (bad != null) return Api.Resp.err(400, bad);
            Map<String, Object> clip = Scenes.clipFrom(body);
            U.list(reel.get("clips")).add(clip);
            if (clip.containsKey("_names")) { Scenes.linkStory(reel, null); Store.saveReel(reel); }
            Store.saveClip(reel, clip);
            Store.saveReel(reel);
            return Api.Resp.ok(Model.clipOut(reel, clip));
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
            Store.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (sub.equals(List.of("build")) && m.equals("POST")) {
            Map<String, Object> project = Model.project(reel);
            String fmt = Model.projectFormat(project);
            List<String> busy = new ArrayList<>();   // a scene still being made (rendered, or its video still being read) would be left out: say so instead
            for (int i = 0; i < clips.size(); i++) {
                Map<String, Object> c = clips.get(i);
                if (U.truthy(U.map(c.get("edit")), "skip")) continue;
                if (U.truthy(c, "rendering")) busy.add("scene " + (i + 1) + " (being rendered)");
                else if (U.str(c, "status").equals("processing")) busy.add("scene " + (i + 1) + " (its video is being read)");
            }
            if (!busy.isEmpty()) return Api.Resp.err(409, "Not built: " + String.join(", ", busy) + " isn't ready yet, so it would be left out. Build again in a moment.");
            List<Map<String, Object>> ready = new ArrayList<>();
            for (Map<String, Object> c : clips)   // clips left out in the editor (edit.skip) aren't joined
                if (U.str(c, "status").equals("ready") && U.truthy(c, "original") && !U.truthy(U.map(c.get("edit")), "skip")) ready.add(c);
            if (ready.isEmpty()) return Api.Resp.err(400, "No ready clips to build (or every clip is left out).");
            Path out = Store.reelDir(reel).resolve("final.mp4");
            List<Media.Part> parts = new ArrayList<>();
            for (Map<String, Object> c : ready)   // the clip's own crop and watermark win over the video's, which win over the project's
                parts.add(new Media.Part(Config.UD.resolve(U.str(c, "original")), Brand.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c),
                        U.map(c.get("edit"))));
            Map<String, Object> sound = Library.withBackground(Library.withVoices(Library.audioFor(project, reel), ready, parts), reel);   // music etc., each scene's voice at its scene, and the background music
            try {
                Media.build(parts, Model.SIZES.get(fmt), out, sound);
            } catch (RuntimeException e) {
                return Api.Resp.err(500, String.valueOf(e.getMessage()));
            }
            reel.put("final", Store.udRel(out));
            reel.put("final_duration", Media.duration(out));
            reel.put("final_built", U.stamp());
            reel.put("final_stale", false);
            reel.put("final_format", fmt);
            // the same video in each of the project's other formats, cropped from the originals with that format's crop
            Map<String, Object> fv = new java.util.LinkedHashMap<>();
            for (Map<String, Object> v : Model.versions(project)) {
                String vid = U.str(v, "id");
                List<Media.Part> vp = new ArrayList<>();
                for (Media.Part pt : parts) vp.add(new Media.Part(pt.src(), v, pt.duration(), pt.brand(), pt.edit()));
                Path vo = Store.reelDir(reel).resolve("final--" + vid + ".mp4");
                try {
                    Media.build(vp, Model.sizeOf(v), vo, sound);
                } catch (RuntimeException e) {
                    return Api.Resp.err(500, U.str(v, "name") + ": " + e.getMessage());
                }
                fv.put(vid, U.obj("file", Store.udRel(vo), "built", U.stamp(), "duration", Media.duration(vo)));
            }
            for (String old : U.map(reel.get("final_versions")).keySet())   // formats removed from the project: their files go
                if (!fv.containsKey(old)) Files.deleteIfExists(Store.reelDir(reel).resolve("final--" + old + ".mp4"));
            reel.put("final_versions", fv);
            Map<String, Object> cap = U.map(reel.get("captioned"));   // a captioned version made from the old build is out of date
            if (U.truthy(cap, "file")) { cap.put("stale", true); reel.put("captioned", cap); }
            Store.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        // ---- a copy to keep or share without posting: the finished video, one of its formats, or one clip cropped,
        // saved in user-data/work/exports/ under a readable name and shown in Finder
        if (sub.equals(List.of("export")) && m.equals("POST")) {
            String what = U.truthy(body, "what") ? U.str(body, "what") : "final";
            Path dir = Layout.dir("exports");
            Files.createDirectories(dir);
            String title = Media.readableName(reel, U.obj(), "x.mp4").replaceFirst(" - clip \\d+\\.mp4$", "");
            Path src = null, dst;
            Map<String, Object> project = Model.project(reel);
            if (what.startsWith("clip:")) {
                Map<String, Object> c = Model.findClip(reel, what.substring(5));
                if (c == null || !U.truthy(c, "original")) return Api.Resp.err(400, "That clip has no video yet.");
                int n = clips.indexOf(c) + 1;
                dst = freeName(dir, title + " - clip " + n);
                try {
                    Media.build(List.of(new Media.Part(Config.UD.resolve(U.str(c, "original")), Brand.crop(project, reel, c), U.num(c, "duration"),
                            Brand.effective(project, reel, c), U.map(c.get("edit")))), Model.SIZES.get(Model.projectFormat(project)), dst);
                } catch (RuntimeException e) {
                    return Api.Resp.err(500, String.valueOf(e.getMessage()));
                }
            } else {
                if (!U.truthy(reel, "final")) return Api.Resp.err(400, "Build the video first.");
                if (U.truthy(reel, "final_stale")) return Api.Resp.err(400, "The clips changed since the last build. Rebuild first, so the copy is current.");
                String name;
                if (what.equals("final")) { src = Config.UD.resolve(U.str(reel, "final")); name = title; }
                else {
                    Map<String, Object> b = U.map(U.map(reel.get("final_versions")).get(what));
                    Map<String, Object> v = Model.versions(project).stream().filter(x -> U.str(x, "id").equals(what)).findFirst().orElse(null);
                    if (!U.truthy(b, "file") || v == null) return Api.Resp.err(400, "That format isn't built yet. Rebuild first.");
                    src = Config.UD.resolve(U.str(b, "file"));
                    name = title + " - " + U.str(v, "name").replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
                }
                dst = freeName(dir, name);
                Files.copy(src, dst);
            }
            if (!U.truthy(body, "quiet")) U.run("open", "-R", dst.toString());
            return Api.Resp.ok(U.obj("file", Store.udRel(dst), "name", dst.getFileName().toString()));
        }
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
        if (sub.size() >= 3 && sub.get(0).equals("publish") && Store.PLATFORMS.contains(sub.get(1))) return publish(q, reel, sub);
        if (sub.size() >= 2 && sub.get(0).equals("clips")) return clip(q, reel, sub);
        return null;
    }

    // ------------------------------------------------------------ /reels/<id>/publish/<platform>/<account>[/upload|/forget]
    private static Api.Resp publish(Api.Req q, Map<String, Object> reel, List<String> sub) {
        Map<String, Object> body = q.body();
        String platform = sub.get(1), account = sub.get(2), action = sub.size() > 3 ? sub.get(3) : "";
        if (!q.method().equals("POST")) return null;
        if (Accounts.get(platform, account) == null) return Api.Resp.err(404, "No such " + Connections.name(platform) + " account.");
        if (action.equals("stats")) return null;   // goes over the network: handled outside the lock
        if (action.equals("upload")) return Publish.start(reel, platform, account);   // (makes the record only if it goes ahead)
        if (action.equals("schedule")) return Extras.schedule(reel, platform, account, body);
        if (!action.isEmpty() && !action.equals("forget")) return null;
        Map<String, Object> rec = Publish.rec(reel, platform, account);
        List<String> fields = Model.PUBLISH_FIELDS.get(platform);
        switch (action) {
            case "" -> {
                if (platform.equals("youtube") && body.get("privacy") != null && !Api.PRIVACY.contains(U.str(body, "privacy")))
                    return Api.Resp.err(400, "privacy must be public, unlisted or private");
                for (String k : fields) if (body.containsKey(k)) rec.put(k, body.get(k));
                if (U.truthy(body, "reset")) fields.forEach(rec::remove);   // back to the project's templates
                Store.savePublish(reel, platform, account);
                return Api.Resp.ok(Model.reelOut(reel));
            }
            case "forget" -> {   // the post was deleted on the platform: allow posting again
                rec.keySet().removeIf(k -> !fields.contains(k));
                Store.savePublish(reel, platform, account);
                return Api.Resp.ok(Model.reelOut(reel));
            }
            default -> { return null; }
        }
    }

    // ------------------------------------------------------------ /reels/<id>/clips/<cid>[/action]
    private static Api.Resp clip(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        Map<String, Object> body = q.body();
        String m = q.method();
        Map<String, Object> clip = Model.findClip(reel, sub.get(1));
        if (clip == null) return Api.Resp.err(404, "Clip not found");
        String action = sub.size() > 2 ? sub.get(2) : "";
        if (action.equals("template-spec") && m.equals("GET")) return Api.Resp.ok(Templates.sceneSpec(reel, clip));   // what to make, exactly
        switch (action) {
            case "" -> {
                if (m.equals("POST")) {
                    if (body.containsKey("crop") && body.get("crop") != null) {
                        String bad = Api.cropError(U.map(body.get("crop")));
                        if (bad != null) return Api.Resp.err(400, "Crop: " + bad);
                    }
                    String badMark = Brand.error(body.get("brand"));
                    if (badMark != null) return Api.Resp.err(400, "Watermark: " + badMark);
                    String badEdit = Media.editError(body.get("edit"));
                    if (badEdit != null) return Api.Resp.err(400, "Edit: " + badEdit);
                    if (body.containsKey("name")) {   // its own name (double-click it on the video's page); empty = "Clip <n>" again
                        String nm = U.str(body, "name").strip();
                        if (nm.length() > 60) return Api.Resp.err(400, "Clip names are at most 60 characters.");
                        body.put("name", nm);
                    }
                    if (body.containsKey("image_refs")) {   // the story's characters and places in this clip
                        if (!(body.get("image_refs") instanceof List)) return Api.Resp.err(400, "image_refs must be a list of ids (its characters, places and things).");
                        for (Object o : U.list(body.get("image_refs"))) if (Story.item(reel, String.valueOf(o)) == null) return Api.Resp.err(400, "No character or place '" + o + "' in this video.");
                    }
                    if (body.containsKey("images")) {   // this scene's own pictures, from your images: {place, characters, things}
                        String bad = Templates.picturesError(body.get("images"));
                        if (bad != null) return Api.Resp.err(400, "Images: " + bad);
                    }
                    String badScene = Scenes.sceneError(body);
                    if (badScene == null) badScene = Templates.tweaksError(reel, clip, body);   // its own settings for its template's parts
                    if (badScene != null) return Api.Resp.err(400, "Scene: " + badScene);
                    Scenes.applyScene(clip, body);   // narration, on-screen text, camera, length, maker
                    for (String k : List.of("prompt", "crop", "description", "brand", "edit", "name", "image_refs")) if (body.containsKey(k)) clip.put(k, body.get(k));
                    if (body.containsKey("images")) {   // empty or null = the story's pictures again
                        Map<String, Object> pics = Templates.cleanPictures(body.get("images"));
                        if (pics.isEmpty()) clip.remove("images"); else clip.put("images", pics);
                    }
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
                        Store.saveReel(reel);
                    }
                    Store.saveClip(reel, clip);
                    return Api.Resp.ok(Model.clipOut(reel, clip));
                }
                if (m.equals("DELETE")) {
                    int at = U.list(reel.get("clips")).indexOf(clip);
                    U.list(reel.get("clips")).remove(clip);
                    String label = U.str(clip, "on_screen_text").isBlank() ? "Scene " + (at + 1) : U.str(clip, "on_screen_text");   // into Recently deleted
                    Bin.put("clip", label + " (in “" + U.str(reel, "title") + "”)", java.util.Arrays.asList(Store.clipPath(reel, U.str(clip, "id")), Bin.ud(U.str(clip, "original"))),
                            U.obj("id", U.str(clip, "id"), "reel", U.str(reel, "id"), "index", at));
                    reel.put("final_stale", U.truthy(reel, "final"));
                    Store.saveReel(reel);
                    return Api.Resp.ok(U.obj("ok", true));
                }
            }
            case "await" -> {
                clip.put("status", "waiting");
                clip.put("waiting_since", U.now());
                clip.put("error", "");
                Store.saveClip(reel, clip);
                return Api.Resp.ok(Model.clipOut(reel, clip));
            }
            case "cancel" -> {
                clip.remove("waiting_since");
                clip.put("status", U.truthy(clip, "original") ? "ready" : "new");
                Store.saveClip(reel, clip);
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
    static Path freeName(Path dir, String name) {
        if (name.isBlank()) name = "Video";
        Path f = dir.resolve(name + ".mp4");
        for (int n = 2; Files.exists(f); n++) f = dir.resolve(name + " (" + n + ").mp4");
        return f;
    }
}
