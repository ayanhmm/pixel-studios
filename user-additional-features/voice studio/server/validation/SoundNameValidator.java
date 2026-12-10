package pixelstudios.addons.voicestudio.validation;

/** The name a made sound is saved under (a music bed, a sound effect). */
public final class SoundNameValidator {
    private SoundNameValidator() {}

    /** Why this name can't be used, or null. */
    public static String error(String name) {
        return name.isEmpty() || name.length() > 80 ? "Give it a name of at most 80 characters." : null;
    }
}
