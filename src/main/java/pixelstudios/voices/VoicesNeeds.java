package pixelstudios.voices;

import pixelstudios.voices.api.ClipViews;

/** What the voice routes need from other packages; app.Main fills it in before anything runs. */
public final class VoicesNeeds {
    private VoicesNeeds() {}

    private static ClipViews clips;

    public static void use(ClipViews views) { clips = views; }

    static ClipViews clips() { return clips; }
}
