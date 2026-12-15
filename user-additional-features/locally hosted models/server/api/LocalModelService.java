package pixelstudios.addons.localmodels.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** Locally hosted tools and models (Connections → Locally hosted). */
public interface LocalModelService {
    /** A model folder's pixel-host.json, as the fields of an entry: {folder}. Under the lock. */
    Resp readFolder(Map<String, Object> body);

    /** The last lines its host printed. Under the lock. */
    Resp log(String id);

    /** Adds or changes an entry: {id?, name, role, type, folder?, port, start?, health?, page_path?, idle_minutes?,
     *  start_timeout?, languages?, voices?, note?}. Under the lock. */
    Resp save(Map<String, Object> body);

    /** Removes an entry (its model folder is left as it is). Under the lock. */
    Resp remove(String id);

    /** The Mac's own "choose a folder" window: {folder?}. Outside the lock (it waits while the window is open). */
    Resp pickFolder(Map<String, Object> body);

    /** action: start | stop | check | test {text?, language?, voice?}; null for any other. Outside the lock. */
    Resp action(String id, String action, Map<String, Object> body);
}
