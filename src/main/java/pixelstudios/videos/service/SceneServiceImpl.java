package pixelstudios.videos.service;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Videos;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Story;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateMembers;
import pixelstudios.templates.TemplateSpec;
import pixelstudios.voices.VoiceMore;
import pixelstudios.voices.VoiceRetime;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import pixelstudios.videos.ClipCopies;
import pixelstudios.videos.Model;
import pixelstudios.videos.api.SceneService;
import pixelstudios.videos.validation.ClipEditValidator;

/** One scene of a video: changing, copying and removing it. */
public final class SceneServiceImpl implements SceneService {
    @Override public Map<String, Object> find(Map<String, Object> reel, String id) {
        return Records.findClip(reel, id);
    }

    @Override public Resp templateSpec(Map<String, Object> reel, Map<String, Object> clip) {
        return Resp.ok(TemplateSpec.sceneSpec(reel, clip));
    }

    @Override public Resp edit(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        String refused = ClipEditValidator.fieldsError(body);
        if (refused != null) return Resp.err(400, refused);
        if (body.containsKey("name")) body.put("name", U.str(body, "name").strip());
        refused = ClipEditValidator.error(reel, clip, body);
        if (refused != null) return Resp.err(400, refused);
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
        return Resp.ok(Model.clipOut(reel, clip));
    }

    @Override public Resp delete(Map<String, Object> reel, Map<String, Object> clip) {
        int at = U.list(reel.get("clips")).indexOf(clip);
        U.list(reel.get("clips")).remove(clip);
        String label = U.str(clip, "on_screen_text").isBlank() ? "Scene " + (at + 1) : U.str(clip, "on_screen_text");   // into Recently deleted
        Bin.put("clip", label + " (in “" + U.str(reel, "title") + "”)", java.util.Arrays.asList(VideoDao.clipFile(reel, U.str(clip, "id")), Bin.ud(U.str(clip, "original"))),
                U.obj("id", U.str(clip, "id"), "reel", U.str(reel, "id"), "index", at));
        reel.put("final_stale", U.truthy(reel, "final"));
        StoreSaves.saveReel(reel);
        return Resp.ok(U.obj("ok", true));
    }

    /** (2026-12-08, Ayan: "the entire scene is not getting duplicated") everything that says what it shows, right after it. */
    @Override public Resp duplicate(Map<String, Object> reel, Map<String, Object> clip) {
        if (U.list(reel.get("clips")).size() >= Scenes.MAX_SCENES) return Resp.err(400, "A video has at most " + Scenes.MAX_SCENES + " scenes.");
        Map<String, Object> copy = ClipCopies.duplicate(clip);
        U.list(reel.get("clips")).add(U.list(reel.get("clips")).indexOf(clip) + 1, copy);
        StoreSaves.saveClip(reel, copy);
        StoreSaves.saveReel(reel);
        return Resp.ok(Model.clipOut(reel, copy));
    }
}
