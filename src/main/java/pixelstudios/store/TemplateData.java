package pixelstudios.store;

import java.util.Collections;
import java.util.Map;
import java.util.LinkedHashMap;

/** The owner's own blocks and templates, as loaded. Others read the two maps and change them with the methods here. */
public final class TemplateData {
    private TemplateData() {}

    private static final Map<String, Map<String, Object>> blocks = new LinkedHashMap<>();
    private static final Map<String, Map<String, Object>> templates = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> MY_BLOCKS = Collections.unmodifiableMap(blocks);
    public static final Map<String, Map<String, Object>> MY_TEMPLATES = Collections.unmodifiableMap(templates);

    public static void putBlock(String id, Map<String, Object> block) { blocks.put(id, block); }

    public static void removeBlock(String id) { blocks.remove(id); }

    public static void putTemplate(String id, Map<String, Object> template) { templates.put(id, template); }

    /** What was there, or null. */
    public static Map<String, Object> removeTemplate(String id) { return templates.remove(id); }

    public static void clear() {
        blocks.clear();
        templates.clear();
    }
}
