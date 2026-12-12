package pixelstudios.ai;

import pixelstudios.catalog.api.CardGeneration;
import java.util.Map;

/** What the Catalog asks of Generate. */
public final class CardGenerationImpl implements CardGeneration {
    @Override public String specError(Object settings, String medium, String kind) { return Generate.specError(settings, medium, kind); }

    @Override public Map<String, Object> cleanSpec(Object settings, Map<String, Object> was) { return Generate.cleanSpec(settings, was); }

    @Override public boolean cardDue(Map<String, Object> card, String medium) { return Generate.cardDue(card, medium); }
}
