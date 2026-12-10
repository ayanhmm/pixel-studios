package pixelstudios.addons.covermaker.validation;

import java.util.List;
import java.util.Map;

/** Whether what is sent about a cover template can be kept. Each check says why not, or null. */
public final class TemplateValidator {
    private TemplateValidator() {}

    public static String fieldsError(Map<String, Object> body) {
        for (String k : body.keySet()) if (!List.of("id", "from", "name", "description", "layout", "size").contains(k)) return "A cover template has name, description, size and layout.";
        return null;
    }

    public static String nameError(String name) {
        return name.isEmpty() || name.length() > 40 ? "Give the cover template a name of at most 40 characters." : null;
    }

    public static String descriptionError(String desc) {
        return desc.length() > 200 ? "The description is at most 200 characters." : null;
    }
}
