package pixelstudios.addons.devtests.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The test cases and the folders they are sorted into. */
public interface TestCaseService {
    /** Every case with its last result, and every folder: {cases, folders, deleted}. */
    Response all();
    /** How many cases there are and how they stand: {cases, pass, fail, blocked, stale}. */
    Response summary();
    /** One case with all its results. */
    Response one(String id);
    /** A new case of the user's. */
    Response add(Map<String, Object> body);
    /** Changes a case; one that comes with the studio is kept as the user's own copy. */
    Response change(String id, Map<String, Object> body);
    /** A copy to change freely. */
    Response duplicate(String id);
    /** The user's own case goes to Recently deleted; a changed copy goes away and the studio's own is back. */
    Response delete(String id);
    Response restore(String id);
    /** Out of Recently deleted, with its results: can't be undone. */
    Response deleteForGood(String id);
    Response addFolder(String path);
    /** Renames or moves a folder of the user's own cases. */
    Response renameFolder(String from, String to);
    /** Takes away a folder with no cases in it. */
    Response deleteFolder(String path);
}
