package pixelstudios.addons.filmeditor.api;

import java.util.List;
import java.util.Set;

/** How big an edit may be, and the choices a track and a file brought in have. */
public final class FilmLimits {
    private FilmLimits() {}

    public static final int MAX_TRACKS = 24, MAX_ITEMS = 400, MAX_MEDIA = 200;
    /** (2026-12-08, the owner's track functions) a track's colour label and height */
    public static final List<String> COLORS = List.of("red", "orange", "yellow", "green", "teal", "blue", "purple", "pink"), SIZES = List.of("small", "big");
    public static final double MAX_SECONDS = 1800;
    public static final Set<String> IMAGE_EXT = Set.of(".png", ".jpg", ".jpeg", ".webp");
}
