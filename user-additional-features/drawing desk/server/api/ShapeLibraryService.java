package pixelstudios.addons.drawingdesk.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** The ready-made shapes: listed, looked up and put together. */
public interface ShapeLibraryService {
    /** Every pack whole: {packs, problems}. */
    Resp packs();

    /** Without a pack ("") every pack's categories with their shape names; with one, that pack's whole index. */
    Resp index(String pack) throws IOException;

    /** ?pack=…&category=…&names=a|b → {shapes, missing}. */
    Resp shapes(Map<String, String> query);

    /** The pieces named put together into a character, a scene or an object, and saved unless save is false. */
    Resp compose(Map<String, Object> body) throws IOException;
}
