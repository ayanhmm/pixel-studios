package pixelstudios.addons.studiopacks.web;

import pixelstudios.addons.studiopacks.dao.StudioPackDao;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * /api/studio-packs. GET packs → {packs: [summary], problems}; GET packs/&lt;id&gt; → the whole pack; POST packs {name, description?,
 * licence?, by?, items: [{kind, ref?, title, group?, data}], replace?} makes a pack from the user's own cards (409 when the name
 * is taken and replace isn't set); DELETE packs/&lt;id&gt;. Outside the studio's lock: it only touches this add-on's folder.
 */
public final class StudioPacksRoutes {
    /** What a pack can hold so far; the page imports each through that library's own routes. */
    private static final Set<String> KINDS = Set.of("guides", "styles", "instructions", "captions", "shapes", "sounds", "images", "movements", "templates", "workflows", "blocky", "blockyworld");
    private static final int MOST_ITEMS = 500;
    private final StudioPackDao packs;

    public StudioPacksRoutes(StudioPackDao packs) { this.packs = packs; }

    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals("studio-packs") || !p.get(1).equals("packs")) return null;
        try {
            if (p.size() == 2 && q.method().equals("GET")) return list();
            if (p.size() == 2 && q.method().equals("POST")) return make(q.body());
            if (p.size() == 4 && p.get(3).equals("tags") && q.method().equals("POST")) return retag(p.get(2), q.body());
            if (p.size() == 5 && p.get(3).equals("files") && q.method().equals("GET")) return file(p.get(2), p.get(4));   // a file kept in the pack's files/ folder, as base64
            if (p.size() == 3 && q.method().equals("GET")) { Map<String, Object> m = packs.get(p.get(2)); return m == null ? Response.err(404, "No such pack.") : Response.ok(m); }
            if (p.size() == 3 && q.method().equals("DELETE") && packs.starterOnly(p.get(2))) return Response.err(400, "That is one of the studio's own packs: it stays. You can delete packs you made.");
            if (p.size() == 3 && q.method().equals("DELETE")) return packs.delete(p.get(2)) ? Response.ok(Util.obj(Keys.OK, true)) : Response.err(404, "No such pack.");
        } catch (IOException e) { return Response.err(500, "That didn't work: " + e.getMessage()); }
        return null;
    }

    /** One file of a pack (a sound): files/<name>, plain names only, at most 15 MB; answered as {name, base64}. */
    private Response file(String id, String name) throws IOException {
        java.nio.file.Path dir = packs.folder(id);
        if (dir != null && !java.nio.file.Files.isDirectory(dir.resolve("files")) && packs.starterFolder(id) != null) dir = packs.starterFolder(id);   // a starter pack whose tags were changed keeps its files in the starter folder
        if (dir == null || !name.matches("[A-Za-z0-9][A-Za-z0-9 ._()-]{0,100}") || name.contains("..")) return Response.err(400, "That isn't a file name in a pack.");
        java.nio.file.Path f = dir.resolve("files").resolve(name).normalize();
        if (!f.startsWith(dir.resolve("files").normalize()) || !java.nio.file.Files.isRegularFile(f)) return Response.err(404, "No such file in the pack.");
        if (java.nio.file.Files.size(f) > 15_000_000) return Response.err(400, "That file is too big.");
        return Response.ok(Util.obj("name", name, "base64", java.util.Base64.getEncoder().encodeToString(java.nio.file.Files.readAllBytes(f))));
    }

    private Response list() {
        List<Object> problems = new ArrayList<>();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : packs.all(problems)) out.add(summary(m));
        return Response.ok(Util.obj("packs", out, "problems", problems));
    }

    /** A pack without each item's data: what the pack list needs. */
    private static Map<String, Object> summary(Map<String, Object> m) {
        Map<String, Object> s = new LinkedHashMap<>(m);
        List<Object> items = new ArrayList<>();
        for (Object o : Util.list(m.get("items"))) {
            if (!(o instanceof Map<?, ?> raw)) continue;
            @SuppressWarnings("unchecked") Map<String, Object> it = (Map<String, Object>) raw;
            items.add(Util.obj("kind", Util.str(it, "kind"), "ref", Util.str(it, "ref"), "title", Util.str(it, "title"), "group", Util.str(it, "group"), "tags", Util.list(it.get("tags"))));
        }
        s.put("items", items);
        return s;
    }

    private static final java.util.regex.Pattern THEIRS = java.util.regex.Pattern.compile("openverse|commons|lottie|kenney|wikimedia|sample|studio pack|^pack:", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final List<String> OWN_PICTURES = List.of("code", "claude generated", "auto-pilot", "upload", "generated by", "3d characters", "3d model", "mcp");

    /** Why a card is not the user's own work, or null when it may go in a pack: pictures must say they were made by the user
     *  or their tools (origin) and carry no credit or licence; text cards must not come from samples or another pack. */
    private static String notOwn(String kind, String origin, Map<?, ?> data) {
        String o = origin == null ? "" : origin.trim();
        if (THEIRS.matcher(o).find()) return "it comes from “" + o + "”";
        if (kind.equals("images")) {
            for (String k : List.of("credit", "creator", "license", "license_url", "openverse_id", "landing", "commons_title")) if (data.containsKey(k)) return "it carries someone else's credit or licence";
            if (o.isEmpty() || OWN_PICTURES.stream().noneMatch(p -> o.toLowerCase().startsWith(p))) return "a picture must say it was made by you or your tools";
        }
        if (kind.equals("workflows") && Boolean.TRUE.equals(data.get("built_in"))) return "it comes with the studio";
        if (List.of("guides", "styles", "instructions", "workflows").contains(kind) && o.isEmpty()) return "it doesn't say who made it";
        return null;
    }

    /** Tags as short lower-case words: at most 12, no repeats (the same limit cards have). */
    /** (2026-12-24, owner) A pack's theme, as "Theme › Subtheme" (at most two levels, short), so the Showcase can group packs by what they are about. */
    private static String theme(Object o) {
        String t = o == null ? "" : String.valueOf(o).replaceAll("\\s+", " ").trim();
        String[] bits = t.split("\\s*[›>]\\s*");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(2, bits.length); i++) if (!bits[i].isBlank()) out.append(out.length() > 0 ? " › " : "").append(bits[i].length() > 40 ? bits[i].substring(0, 40) : bits[i]);
        return out.toString();
    }

    private static List<Object> tags(Object o) {
        List<Object> out = new ArrayList<>();
        for (Object t : Util.list(o)) {
            String x = String.valueOf(t).trim().toLowerCase();
            if (!x.isEmpty() && x.length() <= 40 && !out.contains(x) && out.size() < 12) out.add(x);
        }
        return out;
    }

    /** POST packs/<id>/tags {tags}: the pack's own tags, changed after it was made (a starter pack's too). */
    private Response retag(String id, Map<String, Object> b) throws IOException {
        Map<String, Object> pack = packs.get(id);
        if (pack == null) return Response.err(404, "No such pack.");
        pack.remove("id");
        pack.put("tags", tags(b.get("tags")));
        packs.write(id, pack);
        pack.put("id", id);
        return Response.ok(summary(pack));
    }

    private Response make(Map<String, Object> b) throws IOException {
        String name = Util.str(b, "name").trim();
        if (name.isEmpty()) return Response.err(400, "Give the pack a name.");
        String id = Util.slug(name, "pack").toLowerCase().replaceAll("[^a-z0-9-]", "-");
        if (id.length() > 60) id = id.substring(0, 60);
        if (packs.folder(id) == null) return Response.err(400, "That name can't be used for a pack folder: use letters and numbers.");
        if (packs.exists(id) && !Boolean.TRUE.equals(b.get("replace"))) return Response.err(409, "There is already a pack called “" + name + "”. Choose another name, or replace it.");
        List<Object> items = new ArrayList<>();
        for (Object o : Util.list(b.get("items"))) {
            if (!(o instanceof Map<?, ?> raw)) continue;
            @SuppressWarnings("unchecked") Map<String, Object> it = (Map<String, Object>) raw;
            String kind = Util.str(it, "kind");
            if (!KINDS.contains(kind)) return Response.err(400, "A pack can't hold “" + kind + "” yet.");
            if (!(it.get("data") instanceof Map<?, ?>)) continue;
            String why = notOwn(kind, Util.str(it, "origin"), (Map<?, ?>) it.get("data"));   // (2026-12-24, owner) only things the user made, or made with their own Auto-pilot or MCP tools
            if (why != null) return Response.err(400, "“" + Util.str(it, "title") + "” can't go in a pack: " + why + ". Only things you made yourself, or made with your own Auto-pilot or MCP tools, can go in a pack.");
            Map<String, Object> item = Util.obj("kind", kind, "ref", Util.str(it, "ref"), "title", Util.str(it, "title"), "group", Util.str(it, "group"), "origin", Util.str(it, "origin"), "data", it.get("data"));
            List<Object> tags = tags(it.get("tags"));
            if (!tags.isEmpty()) item.put("tags", tags);
            items.add(item);
        }
        if (items.isEmpty()) return Response.err(400, "Tick at least one card to put in the pack.");
        if (items.size() > MOST_ITEMS) return Response.err(400, "A pack holds at most " + MOST_ITEMS + " cards.");
        Map<String, Object> pack = Util.obj("name", name, "description", Util.str(b, "description").trim(), "version", 1,
            "licence", Util.str(b, "licence").isBlank() ? "Made by its author; free to use in your own videos" : Util.str(b, "licence").trim(),
            "by", Util.str(b, "by").trim(), "theme", theme(b.get("theme")), "credits", Util.str(b, "credits").trim(), "tags", tags(b.get("tags")), "made", Util.stamp(), "items", items);
        packs.write(id, pack);
        pack.put("id", id);
        return Response.ok(summary(pack));
    }
}
