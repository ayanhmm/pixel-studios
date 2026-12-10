package pixelstudios.projects.validation;

import pixelstudios.projects.ToProject;
import java.util.List;

/** Whether a request to move a video's card to its project makes sense. */
public final class ToProjectValidator {
    private ToProjectValidator() {}

    /** The 400 message, or null. */
    public static String error(String kind, String clash) {
        if (!ToProject.KINDS.contains(kind)) return "kind must be one of " + ToProject.KINDS + ".";
        if (!clash.isEmpty() && !List.of("use", "both").contains(clash)) return "clash is \"use\" (the project's card) or \"both\" (keep both).";
        return null;
    }
}
