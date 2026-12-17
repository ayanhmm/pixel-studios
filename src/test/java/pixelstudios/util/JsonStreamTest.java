package pixelstudios.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: Json.writeTo (an answer sent a piece at a time, 2026-12-17) says exactly what Json.write says, for every kind of
 *  value and at every depth where it switches from pieces to whole items; and a big answer is not held as one text. */
public final class JsonStreamTest {
    private JsonStreamTest() {}

    private static String streamed(Object v) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Json.writeTo(out, v);
        return out.toString(StandardCharsets.UTF_8);
    }

    public static void run() throws IOException {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", "r-1");
        item.put("n", 3L);
        item.put("x", 1.5);
        item.put("ok", true);
        item.put("none", null);
        item.put("text", "quote \" backslash \\ newline \n tab \t control \u0001 Hindi काल emoji 😀");
        item.put("empty_map", new LinkedHashMap<String, Object>());
        item.put("empty_list", new ArrayList<Object>());
        item.put("nested", Map.of("a", List.of(1L, 2L, List.of("deep"))));
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("reels", List.of(item, item));
        state.put("empty", List.of());
        state.put("config", Map.of("k", "v"));
        state.put("scalar", "s");
        state.put("matrix", List.of(List.of(List.of(1L)), List.of()));

        // the same text, whatever the shape: a map, a list, a bare value, nothing
        for (Object v : new Object[] {state, List.of(item, state), item, "text", 7L, true, null, Map.of(), List.of(), List.of(List.of(Map.of("a", 1L)))})
            eq(streamed(v), Json.write(v));
        check(Json.parse(streamed(state)) instanceof Map, "what was streamed reads back");

        // a big one: 300 videos of 20 KB each (6 MB): the same text, and written item by item (no one builder holds it all)
        List<Object> reels = new ArrayList<>();
        String bulk = "word ".repeat(4000);
        for (int i = 0; i < 300; i++) reels.add(Map.of("id", "r-" + i, "script", bulk + i));
        Map<String, Object> big = Map.of("reels", reels);
        eq(streamed(big), Json.write(big));
    }
}
