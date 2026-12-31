package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Videos;
import pixelstudios.store.Records;
import pixelstudios.http.Response;
import pixelstudios.catalog.Story;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.CaptionWords;
import pixelstudios.scenes.SpokenWords;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateMembers;
import pixelstudios.templates.TemplateSpec;
import pixelstudios.voices.VoiceMore;
import pixelstudios.voices.VoiceRetime;
import pixelstudios.util.Util;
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

    @Override public Response templateSpec(Map<String, Object> reel, Map<String, Object> clip) {
        return Response.ok(TemplateSpec.sceneSpec(reel, clip));
    }

    @Override public Response edit(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        String refused = ClipEditValidator.fieldsError(body);
        if (refused != null) return Response.err(400, refused);
        if (body.containsKey(Keys.NAME)) body.put(Keys.NAME, Util.str(body, Keys.NAME).strip());
        refused = ClipEditValidator.error(reel, clip, body);
        if (refused != null) return Response.err(400, refused);
        SceneScript.Before was = SceneScript.before(reel);
        String saidBefore = VoiceRetime.said(clip);
        Map<String, String> followersBefore = ProjectVoices.followers(reel, clip);   // (code review 2026-12-08 #21) the scenes after it speaking with "the same voice"
        boolean ownCaptions = CaptionWords.own(clip);
        Map<String, Object> saidWas = CaptionWords.said(clip);
        Scenes.applyScene(clip, body);   // narration, on-screen text, camera, length, maker
        CaptionWords.setAside(clip, body, ownCaptions, saidWas);   // (2026-12-27) captions of its own: its narration and voice wait
        SpokenWords.settle(clip, body);   // (2026-12-31) its narration and its voice lines say the same
        for (String k : List.of("prompt", "crop", "description", "brand", "edit", "name", "image_refs")) if (body.containsKey(k)) clip.put(k, body.get(k));
        if (body.containsKey(Keys.VOICE_PICK)) { if (Util.str(body, Keys.VOICE_PICK).isEmpty()) clip.remove(Keys.VOICE_PICK); else clip.put(Keys.VOICE_PICK, Util.str(body, Keys.VOICE_PICK)); }
        if (body.containsKey(Keys.VOICE_MORE)) { List<Object> vm = body.get(Keys.VOICE_MORE) == null ? List.of() : Util.list(body.get(Keys.VOICE_MORE)); if (vm.isEmpty()) { clip.remove(Keys.VOICE_MORE); clip.remove(Keys.VOICE_TIMES); } else { clip.put(Keys.VOICE_MORE, VoiceMore.withoutMouths(vm)); VoiceMore.pruneTimes(clip); } }
        // (2026-12-01) its voice is made again (at Compile, or making every scene) only when this is on; it goes off once it's made
        if (body.containsKey(Keys.VOICE_REMAKE)) { if (Boolean.TRUE.equals(body.get(Keys.VOICE_REMAKE))) clip.put(Keys.VOICE_REMAKE, true); else clip.remove(Keys.VOICE_REMAKE); }
        // (2026-12-01) what it says changed (its words, lines, emotion, speed, pause or voice) and it has a voice: Needs
        // remake turns on by itself, unless this edit sets it
        // (2026-12-02) a recorded or uploaded voice is never remade by a model because the words changed: its
        // Voice tab says to time its words again (or to record it again)
        else if (clip.get(Keys.VOICE) instanceof Map<?, ?> vm && !List.of("upload", "recording").contains(String.valueOf(vm.get(Keys.SOURCE))) && !saidBefore.equals(VoiceRetime.said(clip))) clip.put(Keys.VOICE_REMAKE, true);
        CaptionWords.bringBack(clip);
        ProjectVoices.remakeFollowers(reel, clip, followersBefore);
        if (body.containsKey(Keys.IMAGES)) {   // empty or null = the story's pictures again
            Map<String, Object> pics = TemplateLayerChecks.cleanPictures(body.get(Keys.IMAGES));
            if (pics.isEmpty()) clip.remove(Keys.IMAGES); else clip.put(Keys.IMAGES, pics);
        }
        if (body.containsKey(Keys.BG)) { Map<String, Object> bg = Videos.cleanBg(body.get(Keys.BG)); if (bg.isEmpty()) clip.remove(Keys.BG); else clip.put(Keys.BG, bg); }
        Story.refsToImages(reel, clip);   // "In this scene" ticks (image_refs) become its own pictures
        if (List.of("cast", "sfx", "template_settings", "images", "voice_more", "template").stream().anyMatch(body::containsKey)) TemplateMembers.unpointScene(reel, clip);   // (2026-12-08) nothing pointing at a character or thing it doesn't have
        if (body.containsKey(Keys.EDIT) && Util.num(clip, Keys.DURATION) > 0) {   // the end is never past the clip's length; no edit = the whole clip
            double d = Util.num(clip, Keys.DURATION);
            Map<String, Object> e = body.get(Keys.EDIT) == null ? Util.obj(Keys.START, 0.0, Keys.END, Util.round3(d)) : Util.map(clip.get(Keys.EDIT));
            if (Util.num(e, Keys.END) <= 0 || Util.num(e, Keys.END) > d) e.put(Keys.END, Util.round3(d));
            clip.put(Keys.EDIT, e);
            body.put(Keys.EDIT, e);
        }
        if (body.containsKey(Keys.CROP) || body.containsKey(Keys.BRAND) || body.containsKey(Keys.EDIT)) {   // null = use the video's (or project's) again
            if (body.containsKey(Keys.CROP) && body.get(Keys.CROP) == null) clip.remove(Keys.CROP);
            if (body.containsKey(Keys.BRAND) && body.get(Keys.BRAND) == null) clip.remove(Keys.BRAND);
            if (body.containsKey(Keys.EDIT) && body.get(Keys.EDIT) == null) clip.remove(Keys.EDIT);
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveReel(reel);
        }
        StoreSaves.saveClip(reel, clip);
        SceneScript.follow(reel, was);   // (2026-12-27) the Script tab says what the scenes say
        return Response.ok(Model.clipOut(reel, clip));
    }

    @Override public Response delete(Map<String, Object> reel, Map<String, Object> clip) {
        SceneScript.Before was = SceneScript.before(reel);
        int at = Util.list(reel.get(Keys.CLIPS)).indexOf(clip);
        Util.list(reel.get(Keys.CLIPS)).remove(clip);
        String label = Util.str(clip, Keys.ON_SCREEN_TEXT).isBlank() ? "Scene " + (at + 1) : Util.str(clip, Keys.ON_SCREEN_TEXT);   // into Recently deleted
        Bin.put(Keys.CLIP, label + " (in “" + Util.str(reel, Keys.TITLE) + "”)", java.util.Arrays.asList(VideoDao.clipFile(reel, Util.str(clip, Keys.ID)), Bin.ud(Util.str(clip, Keys.ORIGINAL))),
                Util.obj(Keys.ID, Util.str(clip, Keys.ID), Keys.REEL, Util.str(reel, Keys.ID), Keys.INDEX, at));
        reel.put(Keys.FINAL_STALE, Util.truthy(reel, Keys.FINAL));
        StoreSaves.saveReel(reel);
        SceneScript.follow(reel, was);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    /** (2026-12-08, owner: "the entire scene is not getting duplicated") everything that says what it shows, right after it. */
    @Override public Response duplicate(Map<String, Object> reel, Map<String, Object> clip) {
        if (Util.list(reel.get(Keys.CLIPS)).size() >= Scenes.MAX_SCENES) return Response.err(400, "A video has at most " + Scenes.MAX_SCENES + " scenes.");
        SceneScript.Before was = SceneScript.before(reel);
        Map<String, Object> copy = ClipCopies.duplicate(clip);
        Util.list(reel.get(Keys.CLIPS)).add(Util.list(reel.get(Keys.CLIPS)).indexOf(clip) + 1, copy);
        StoreSaves.saveClip(reel, copy);
        StoreSaves.saveReel(reel);
        SceneScript.follow(reel, was);
        return Response.ok(Model.clipOut(reel, copy));
    }
}
