package pixelstudios.catalog.api;

import java.util.Map;

/** A card's "get its file from a prompt" settings, as the Catalog needs them: it keeps them on the card. Owned by the
 *  Catalog and answered by ai (ai.CardGenerationImpl), so the Catalog never depends on ai. */
public interface CardGeneration {
    /** Why the settings can't be used, or null. medium: image | video; kind: the card's kind. */
    String specError(Object settings, String medium, String kind);

    /** The settings as they are saved; was: the card's settings before this change. */
    Map<String, Object> cleanSpec(Object settings, Map<String, Object> was);

    /** Whether the card has settings and its file is missing, or was made from other settings. */
    boolean cardDue(Map<String, Object> card, String medium);
}
