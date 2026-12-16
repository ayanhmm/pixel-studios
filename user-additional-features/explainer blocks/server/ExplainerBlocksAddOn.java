package pixelstudios.addons.explainerblocks;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.explainerblocks.service.ExplainerDocument;
import pixelstudios.addons.explainerblocks.validation.ExplainerCheck;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The explainer blocks add-on (2026-12-13, the owner; user-additional-features/explainer blocks): quizzes, timelines,
 * charts, comic panels, maps and Manim clips drawn into a scene. A video keeps its scenes' blocks in a field of its own,
 * {@code explainers}: scene id → [{block, when?, offset?, length?, place?, look?, data}] (up to 3 a scene). The studio
 * keeps that field wherever the video goes, asks here whether a value is right, and writes it into a video document with
 * scene numbers and picture names (and reads them back). The blocks are drawn by the page part (no server work).
 */
public final class ExplainerBlocksAddOn implements AddOns.Server {
    public static final String FIELD = "explainers";

    public ExplainerBlocksAddOn() {}

    @Override public Set<String> videoFields() { return Set.of(FIELD); }
    @Override public String videoFieldError(String field, Object v) { return FIELD.equals(field) ? ExplainerCheck.fieldError(v) : null; }
    @Override public Object videoFieldOut(String field, Object v, Map<String, Object> reel) { return FIELD.equals(field) ? ExplainerDocument.out(v, reel) : v; }
    @Override public Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        return FIELD.equals(field) ? ExplainerDocument.in(v, reel, sceneIds, checking, problems) : v;
    }
}
