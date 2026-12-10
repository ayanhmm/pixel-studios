package pixelstudios.catalog.validation;

/** Whether a picture pasted as SVG code can be added. */
public final class PastedPictureValidator {
    private PastedPictureValidator() {}

    /** Why it can't have this name, or null. */
    public static String nameError(String title) {
        if (title.isEmpty() || title.length() > 80) return "Give it a name of at most 80 characters.";
        return null;
    }
}
