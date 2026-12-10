package pixelstudios.addons.voicestudio.api;

import java.util.List;

/** The fixed words and limits of a sound-effect recipe. */
public final class RecipeFormat {
    private RecipeFormat() {}

    public static final int MAX_LAYERS = 8;
    public static final List<String> SOURCES = List.of("sine", "triangle", "square", "saw", "noise-white", "noise-pink", "noise-brown");
    public static final List<String> FILTERS = List.of("low", "high", "band");
}
