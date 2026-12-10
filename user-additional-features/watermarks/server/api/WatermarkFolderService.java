package pixelstudios.addons.watermarks.api;

import pixelstudios.http.Resp;
import java.util.List;
import java.util.Map;

/** The folders watermarks are sorted into. All under the lock. */
public interface WatermarkFolderService {
    /** The folders in order, empty ones too. */
    List<String> folders();

    /** {name, from?}: adds a folder, or renames `from`. */
    Resp save(Map<String, Object> body);

    /** Removes a folder; its watermarks stay, outside any folder. */
    Resp delete(String name);
}
