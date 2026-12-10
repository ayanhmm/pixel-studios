package pixelstudios.addons.autopilot.validation;

/** The checks of a request about a chat. */
public final class ChatValidator {
    private ChatValidator() {}

    /** A chat's new name, stripped; refused when empty or over 80 characters. */
    public static String title(String given) {
        String t = given.strip();
        if (t.isEmpty() || t.length() > 80) throw new IllegalArgumentException("A name of 1 to 80 characters.");
        return t;
    }
}
