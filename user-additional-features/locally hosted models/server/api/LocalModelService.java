package pixelstudios.addons.localmodels.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Locally hosted tools and models (Connections → Locally hosted). */
public interface LocalModelService {
    /** A model folder's pixel-host.json, as the fields of an entry: {folder}. Under the lock. */
    Response readFolder(Map<String, Object> body);

    /** The last lines its host printed. Under the lock. */
    Response log(String id);

    /** The free memory it wants and what is free now, in GB: {needs_gb, free_gb}. Outside the lock. */
    Response memory(String id);

    /** Adds or changes an entry: {id?, name, role, type, folder?, port, start?, health?, page_path?, idle_minutes?,
     *  start_timeout?, languages?, voices?, note?, settings?: {key: choice}}. Under the lock. */
    Response save(Map<String, Object> body);

    /** Removes an entry (its model folder is left as it is). Under the lock. */
    Response remove(String id);

    /** The Mac's own "choose a folder" window: {folder?}. Outside the lock (it waits while the window is open). */
    Response pickFolder(Map<String, Object> body);

    /** (2026-12-30) The models that come with the app, what setting each one up needs and whether it is, and the one being set up:
     *  {models, job}. Outside the lock (it asks a small program). */
    Response setups();

    /** Sets one up: {name, agreed: true} (agreed: the owner said yes to its download). Outside the lock. */
    Response setUp(Map<String, Object> body);

    /** Stops the setup that is running; what it downloaded stays. Outside the lock. */
    Response stopSetup();

    /** action: start | stop | check | test {text?, language?, voice?}; null for any other. Outside the lock. */
    Response action(String id, String action, Map<String, Object> body);
}
