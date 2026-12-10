package testsupport.helpers.standins;

import testsupport.helpers.Env;
import testsupport.helpers.J;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A stand-in for LottieFiles' GraphQL search: a tiger (kept), a loader (user-interface), a famous mouse (a brand),
 * a 5 MB elephant (too big) and one whose pictures are kept outside it (refused when saved); their files.
 */
public final class FakeLottie extends StandIn {
    public static volatile byte[] PNG = new byte[0];
    /** Every question asked (its JSON). */
    public static final List<J> SEEN = Collections.synchronizedList(new ArrayList<>());

    public record Node(String name, int size) {}
    public static final Map<Integer, Node> NODES = new LinkedHashMap<>();
    static {
        NODES.put(1, new Node("Cute tiger", 9000));
        NODES.put(2, new Node("Loading spinner", 4000));
        NODES.put(3, new Node("Mickey dance", 6000));
        NODES.put(4, new Node("Big elephant", 5_000_000));
        NODES.put(5, new Node("Outside pictures owl", 7000));
    }

    private static J node(int i) {
        Node n = NODES.get(i);
        String base = "http://127.0.0.1:" + Env.LT_PORT + "/files/" + i;
        return J.obj("id", i, "name", n.name(), "url", "https://lottiefiles.com/animations/x-" + i, "gifUrl", base + ".gif", "jsonUrl", base + ".json", "imageUrl", base + ".png",
                "lottieFileSize", n.size(), "frameRate", 30, "downloads", Mock.flag("bad_numbers") ? "<img src=x onerror=\"alert(1)\">" : (Object) (10 * i),
                "likesCount", 6 - i, "createdBy", J.obj("username", "/ana", "firstName", "Ana", "lastName", "Painter"));
    }

    @Override public void handle(Req r) {
        if (r.method().equals("POST")) post(r);
        else get(r);
    }

    private void post(Req r) {
        J b = r.json();
        SEEN.add(b);
        String q = b.has("query") ? b.str("query") : "";
        J v = b.has("variables") ? b.get("variables") : J.obj();
        if (q.contains("searchPublicAnimations")) {
            if (!q.contains("String!")) throw new AssertionError("LottieFiles wants the words as a required string");
            List<J> edges = new ArrayList<>();
            for (int i : NODES.keySet()) edges.add(J.obj("node", node(i)));
            r.send(J.obj("data", J.obj("searchPublicAnimations", J.obj("pageInfo", J.obj("hasNextPage", true, "endCursor", "YXJyYXk6NA=="), "edges", edges))));
        } else if (q.contains("publicAnimation(")) {
            int i = !v.has("id") ? 0 : v.get("id").isString() ? Integer.parseInt(v.str("id")) : v.get("id").intValue();
            r.send(J.obj("data", J.obj("publicAnimation", NODES.containsKey(i) ? node(i) : null)));
        } else {
            r.send(J.obj("errors", J.arr(J.obj("message", "bad query"))), 400);
        }
    }

    private void get(Req r) {
        String f = r.full().substring(r.full().lastIndexOf('/') + 1);
        if (f.endsWith(".png")) {
            r.bytes(PNG, null);
        } else if (f.endsWith(".json")) {
            J anim = J.obj("v", "5.7.0", "fr", 30, "ip", 0, "op", 60, "w", 512, "h", 512, "layers", J.arr(J.obj("ty", 4, "nm", "body", "shapes", J.arr())), "assets", J.arr());
            if (f.startsWith("5")) anim.put("assets", J.arr(J.obj("id", "img_0", "w", 10, "h", 10, "u", "images/", "p", "img_0.png")));
            r.bytes(anim.toString().getBytes(StandardCharsets.UTF_8), null);
        } else {
            r.send(J.obj("error", "not found"), 404);
        }
    }
}
