package areas.addons;

import helpers.Group;

import java.util.Map;

/** The addons groups. */
public final class AddonsGroups {
    private AddonsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("addons", AddonsTests::addons);
        groups.put("addons_3d", Addons3dTests::addons3d);
        groups.put("movement_maker", MovementMakerTests::movementMaker);
        groups.put("prop_maker", PropMakerTests::propMaker);
        groups.put("sculta_prop_maker", PropMakerTests::scultaPropMaker);
        groups.put("film_editor", FilmEditorTests::filmEditor);
        groups.put("music_beds", MusicBedsTests::musicBeds);
        groups.put("sound_recipes", SoundRecipesTests::soundRecipes);
        groups.put("abc_tunes", AbcTunesTests::abcTunes);
        groups.put("sfxr_text", SfxrTextTests::sfxrText);
        groups.put("voice_studio_dec8", VoiceStudioDec8Tests::voiceStudioDec8);
        groups.put("film_editor_review", FilmEditorReviewTests::filmEditorReview);
        groups.put("film_editor_tracks", FilmEditorTracksTests::filmEditorTracks);
        groups.put("voice_studio", VoiceStudioTests::voiceStudio);
        groups.put("cover_maker", CoverMakerTests::coverMaker);
        groups.put("autopilot_missing_group", AutopilotMissingGroupTests::autopilotMissingGroup);
        groups.put("autopilot", AutopilotTests::autopilot);
    }
}
