package pixelstudios.projects.validation;

import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.List;

/** Checks of the left menu's layout: {folders: [names in order], items: [{id, folder}] in order}. */
public final class ProjectLayoutValidator {
    private ProjectLayoutValidator() {}

    /** Checks the folder names and adds them (and their parents) to names, once each; the 400 message, or null. */
    public static String cleanFolders(List<Object> in, List<Object> names) {
        for (Object o : in) {
            String f = String.valueOf(o).trim();   // a path: "Space/Rockets" is a folder inside "Space"
            if (f.isEmpty() || f.length() > 300 || java.util.Arrays.stream(f.split("/", -1)).anyMatch(b -> b.isBlank() || b.strip().length() > 60))
                return "Folder names must be 1 to 60 characters (a folder inside another is written Parent/Child).";
            String[] bits = f.split("/");
            for (int k = 1; k <= bits.length; k++) { String path = String.join("/", java.util.Arrays.copyOf(bits, k)); if (!names.contains(path)) names.add(path); }   // its parents too
        }
        return null;
    }

    /** Whether every item names a project there is: the 400 message, or null. */
    public static String itemsError(List<Object> items) {
        for (Object o : items)   // (code review 2026-12-08 #12) every id first: an unknown one changes nothing
            if (!Store.PROJECTS.containsKey(Util.str(Util.map(o), Keys.ID))) return "Unknown project: " + Util.str(Util.map(o), Keys.ID);
        return null;
    }
}
