package pixelstudios.addons.drawingdesk.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** The ready-made shapes: listed, looked up and put together. */
public interface ShapeLibraryService {
    /** Every pack whole: {packs, problems}. */
    Response packs();

    /** Without a pack ("") every pack's categories with their shape names; with one, that pack's whole index. */
    Response index(String pack) throws IOException;

    /** ?pack=…&category=…&names=a|b → {shapes, missing}. */
    Response shapes(Map<String, String> query) throws IOException;

    /** (2026-12-16) Every shape without its SVG, for search: [{pack, pack_name, for, category, name, description?}], from the
     *  packs' indexes. */
    java.util.List<Map<String, Object>> shapeList() throws IOException;

    /** The pieces named put together into a character, a scene or an object, and saved unless save is false. */
    Response compose(Map<String, Object> body) throws IOException;
}
