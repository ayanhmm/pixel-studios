package addontests.voicestudio;

import testsupport.helpers.Group;

import java.util.Map;

/** The voicestudio groups. */
public final class VoiceStudioGroups {
    private VoiceStudioGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("music_beds", MusicBedsTests::musicBeds);
        groups.put("sound_recipes", SoundRecipesTests::soundRecipes);
        groups.put("abc_tunes", AbcTunesTests::abcTunes);
        groups.put("sfxr_text", SfxrTextTests::sfxrText);
        groups.put("voice_studio_own_voices", OwnStudioVoicesTests::voiceStudioOwnVoices);
        groups.put("voice_studio", VoiceStudioTests::voiceStudio);
        groups.put("equaliser", EqualiserTests::equaliser);
        groups.put("backing_music", BackingMusicTests::backingMusic);
    }
}
