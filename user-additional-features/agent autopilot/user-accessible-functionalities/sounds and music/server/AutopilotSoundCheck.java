package pixelstudios.addons.autopilot.sounds;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.SceneMusic;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * sound_check (2026-12-21, owner: "Same thing I feel for equalizer and everything audio related. Autopilot does not seem to
 * use it properly"): a video's whole sound in one read (its music, how loud the voice is, the equaliser, auto-ducking,
 * levelling, and each scene's voice and sound effects), with what is missing and the tool that adds it, so Auto-pilot
 * does a sound pass instead of stopping at the pictures. Changes nothing.
 */
final class AutopilotSoundCheck {
    private AutopilotSoundCheck() {}

    static final AutopilotTools.Tool TOOL = new AutopilotTools.Tool("sound_check", "sounds",
            "A video's whole sound in one read, changing nothing: its background music (name, volume), voice volume, equaliser, auto-ducking and levelling (the video's own or its project's), and each scene's voice and sound effects, then what's missing with the tool that adds it. Run it after making or changing a video, before build_video, and do what it lists unless the owner said otherwise.",
            AutopilotTools.schema("video_id", "string", "The video's id", true));

    static AutopilotTools.Out run(Map<String, Object> a) {
        String id = Util.str(a, Keys.VIDEO_ID).strip();
        Map<String, Object> eff, bg;
        String musicName = "";
        int scenes = 0, voiced = 0, tracks;
        boolean fromProject, cards;
        List<Integer> noSfx = new ArrayList<>(), noVoice = new ArrayList<>();
        int sfxAll = 0;
        boolean longVoice, silent;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(id);
            if (reel == null) return AutopilotTools.Out.err("No video " + id + ". open_project lists a project's videos.");
            eff = new LinkedHashMap<>(Records.effective(Records.project(reel), reel));
            bg = new LinkedHashMap<>(Util.map(reel.get(Keys.BACKGROUND_MUSIC)));
            Map<String, Object> audio = Store.AUDIO.get(Util.str(bg, Keys.ID));
            if (audio != null) musicName = Util.str(audio, Keys.NAME);
            // The video's own sound tracks, or the music its project gives it in turn (AudioMix.audioFor).
            fromProject = false;
            cards = !SceneMusic.said(reel).isEmpty();   // (2026-12-28) its scenes' Audio cards name tracks, and nothing else plays
            Map<String, Object> mix = AudioMix.audioFor(Records.project(reel), reel);
            List<Map<String, Object>> sounds = mix == null ? List.of() : Util.maps(mix.get(Keys.TRACKS));
            longVoice = sounds.stream().anyMatch(t -> Util.truthy(t, Keys.VOICE));   // (2026-12-31) one voice over the whole video
            silent = AudioMix.scenesSilent(reel);
            tracks = (int) sounds.stream().filter(t -> !Util.truthy(t, Keys.VOICE)).count();
            if (mix != null && Util.truthy(mix, "from_project")) fromProject = true;
            for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
                scenes++;
                Map<String, Object> v = Util.map(c.get(Keys.VOICE));
                boolean words = !Util.str(v, Keys.FILE).isBlank() || !Util.list(v.get(Keys.WORDS)).isEmpty() || !Util.list(c.get(Keys.LINES)).isEmpty()
                        || !Util.str(c, Keys.NARRATION).isBlank();
                if (words) voiced++; else noVoice.add(scenes);
                int sfx = Math.max(Util.list(c.get(Keys.SFX)).size(), Util.list(c.get(Keys.SFX_TIMES)).size());
                sfxAll += sfx;
                if (sfx == 0 && words) noSfx.add(scenes);
            }
        }
        boolean studio = AddOns.has("voice-studio");
        String eq = Util.str(eff, "equaliser"), duck = Util.str(eff, Keys.AUTO_DUCKING), loud = Util.str(eff, Keys.LOUDNESS);
        boolean bed = !Util.str(bg, Keys.ID).isBlank() && !musicName.isBlank();
        // Music from the project or already in the video's own sound tracks counts too, so no second bed goes under it.
        boolean music = bed || tracks > 0 || cards;
        StringBuilder out = new StringBuilder("Sound of video ").append(id).append(":\n");
        out.append("- Background music: ").append(bed ? "\u201c" + musicName + "\u201d (" + Util.str(bg, Keys.ID) + ", volume " + (bg.get(Keys.VOLUME) == null ? "12" : Util.str(bg, Keys.VOLUME)) + ")"
                : Util.str(bg, Keys.ID).isBlank() ? "none" : "its audio " + Util.str(bg, Keys.ID) + " is gone")
                .append(tracks > 0 ? (fromProject ? "; the project gives it music (" + tracks + " track)" : "; " + tracks + " sound track(s) under the video") : "")
                .append(cards ? "; its scenes' Audio cards play their tracks (they lower the music under the voice themselves)" : "").append('\n');
        out.append("- Voice volume: ").append(Util.str(eff, Keys.VOICE_VOLUME)).append("%; levelling (loudness): ").append(loud.isBlank() ? "off" : loud).append('\n');
        out.append("- Equaliser: ").append(eq.isBlank() || eq.equals("off") ? "off" : eq).append("; auto-ducking: ").append(duck.equals("on") ? "on" : "off")
                .append(studio ? "" : " (the voice studio add-on isn't there, so neither works: tell the owner to contact the app administrator if they want them)").append('\n');
        out.append("- Scenes: ").append(scenes).append(", ").append(voiced).append(" with a voice; ").append(sfxAll).append(" sound effect(s) in all\n");
        if (longVoice) out.append("- One long voice plays over the whole video (audio.tracks, voice: true)\n");
        if (silent) out.append("- Its scenes' own voices are kept silent (scenes_silent)\n");
        List<String> todo = new ArrayList<>();
        if (longVoice && !silent && voiced > 0) todo.add("Its scenes are spoken too, over the long voice: set_video_settings {scenes_silent: true} keeps them silent (their words stay for the script and subtitles).");
        if (silent && !longVoice) todo.add("Its scenes keep silent and it has no long voice, so nobody speaks: add one to audio.tracks with voice: true, or set_video_settings {scenes_silent: false}.");
        if (!music) todo.add("No background music: pick_best_match {source: \"audio\", descriptions: [the mood, the kind of music, the tempo, what the story is about]}, listen to the best by its details, then set_video_settings {video_id, fields: {background_music: {id: the audio's id, volume: 8 to 15}}}; "
                + "or make one with music_moods, then render_music_bed and save_music_bed (local, no cost).");
        if (music && !cards && voiced > 0 && studio && !duck.equals("on")) todo.add("Music plays under a voice with auto-ducking off: set_video_settings {auto_ducking: \"on\"} so the music drops while someone speaks.");
        if (voiced > 0 && studio && (eq.isBlank() || eq.equals("off"))) todo.add("No equaliser on a spoken video: suggest_equaliser {video} compares them on its own voices, "
                + "then set_video_settings {equaliser: the one it suggests}; music alone under a voice can be saved through under_voice with equalise_audio.");
        if (voiced > 0 && !loud.equals("normal")) todo.add("Levelling is off: set_video_settings {loudness: \"normal\"} so the finished video is as loud as other videos.");
        if (!noSfx.isEmpty()) todo.add("Scene(s) " + join(noSfx) + " have words but no sound effect: suggest_sound_effects with each scene's words, then add the ones that fit with change_scene (keep effects low under the voice); "
                + "none in the Catalog: pick_best_match {source: \"audio\"}, or make one (sfx_starters / render_sound_effect / save_sound_effect, or make_sfxr_sound / render_sfxr_sound / save_sfxr_sound).");
        if (!silent && !noVoice.isEmpty() && voiced > 0) todo.add("Scene(s) " + join(noVoice) + " have no voice yet: Compile makes the voices, or the voices tools make one now.");
        out.append(todo.isEmpty() ? "Nothing missing in the sound." : "To do:\n" + String.join("\n", todo.stream().map(t -> "- " + t).toList()));
        out.append("\nAfter the build, check_built_video measures voice over music, dead air and loudness: quote it.");
        return AutopilotTools.Out.ok(out.toString());
    }

    private static String join(List<Integer> n) {
        List<String> s = new ArrayList<>();
        for (int i = 0; i < n.size() && i < 12; i++) s.add(String.valueOf(n.get(i)));
        return String.join(", ", s) + (n.size() > 12 ? " and " + (n.size() - 12) + " more" : "");
    }
}
