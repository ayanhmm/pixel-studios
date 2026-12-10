package pixelstudios.store;

import java.util.Map;
import java.util.LinkedHashMap;

/** The owner's own blocks and templates, as loaded. */
public final class TemplateData {
    private TemplateData() {}

    public static final Map<String, Map<String, Object>> MY_BLOCKS = new LinkedHashMap<>();
    public static final Map<String, Map<String, Object>> MY_TEMPLATES = new LinkedHashMap<>();
}
