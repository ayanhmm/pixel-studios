package addontests.semanticsearch;

import testsupport.helpers.Group;

import java.util.Map;

/** The semantic search groups. */
public final class SemanticSearchGroups {
    private SemanticSearchGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("semantic_search", SemanticSearchTests::semanticSearch);
        groups.put("semantic_index", SemanticIndexTests::semanticIndex);   // (2026-12-29) the split index and its to-do list
    }
}
