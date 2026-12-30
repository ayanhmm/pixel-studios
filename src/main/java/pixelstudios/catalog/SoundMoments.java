package pixelstudios.catalog;


/** The moments in a scene a sound or a change can be pinned to. */
public final class SoundMoments {
    private SoundMoments() {}

    /** SFX: sound effects pinned to moments of a scene, [{audio: a Catalog → Audios id, when, offset?: -5–30 s, volume?: 0–300 %}]
     *  (at most 12). when: start | end | text (the big text appears) | word:first | word:last | word:&lt;n&gt; (the n-th spoken word,
     *  from 0) | enter | in | exit | path | pathend : characters.&lt;n&gt; | things.&lt;n&gt; (it starts coming in, is in, starts going
     *  out, starts or ends its path). A template's are for every scene made with it; a scene's own replace them. */
    public static final java.util.regex.Pattern SFX_WHEN = java.util.regex.Pattern.compile("start|end|text|word:(first|last|\\d{1,3})|(enter|in|exit|path|pathend):(characters|things)\\.\\d{1,2}|action(end)?:(characters|things)\\.\\d{1,2}\\.\\d|variant:(place|all|(characters|things)\\.\\d{1,2})\\.\\d|mark:[a-z][a-z0-9-]{0,23}:(first|last|\\d{1,3})");   // variant: a scene's variant change (2026-12-03); mark: a time of the scene's named marks (scenes/TimeMarks, 2026-12-30)
}
