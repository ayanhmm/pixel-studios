package pixelstudios.addons.watermarks.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only watermarks uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class WatermarkKeys {
    private WatermarkKeys() {}

    public static final String FONT = "font", SEE_THROUGH = "see_through", WATERMARK = "watermark";
}
