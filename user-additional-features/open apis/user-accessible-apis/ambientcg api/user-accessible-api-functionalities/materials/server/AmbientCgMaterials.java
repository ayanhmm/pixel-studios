package pixelstudios.addons.openapis.ambientcg.materials;

import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * ambientCG's free materials (2026-12-27), through its own API (version 2; no account, no key; everything there is CC0).
 * GET /api/ambientcg/materials/search?q=&amp;page= : materials with a preview and the size of their 1K JPG download.
 * POST /api/ambientcg/materials/save {id, tags?} : downloads only that material's 1K JPG zip, keeps only the maps the 3D
 * player uses (colour, height, shine, corners, metal), and saves it into Catalog → Images tagged "surface material" and
 * "ambientcg", with its source and licence. The zip is read safely: a size limit on the download and on each picture,
 * a limit on how many entries it may hold, only .jpg maps of that one material, and nothing written under its own names.
 */
final class AmbientCgMaterials {
    private AmbientCgMaterials() {}

    static final String SOURCE = "ambientcg", TAG = "surface material", RES = "1K-JPG", ID = "ambientcg_id";
    /** The largest download taken, the largest one map may unpack to, all maps together, and the most entries a zip may hold. */
    static final long MAX_ZIP = 60L * 1024 * 1024, MAX_MAP = 25L * 1024 * 1024, MAX_ALL = 80L * 1024 * 1024;
    static final int MAX_ENTRIES = 64, PAGE = 20;
    /** ambientCG's map names → the 3D player's (colour is the picture itself). */
    static final Map<String, String> MAPS = Map.of("color", "color", "displacement", "height", "roughness", "rough", "ambientocclusion", "ao", "metalness", "metal");

    static String api() { return Config.get("ambientcgApi").replaceAll("/+$", ""); }
    static String licence() { return Config.get("ambientcgLicence"); }
    static String site() { return Config.get("ambientcgSite").replaceAll("/+$", ""); }

    static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", "PixelStudios/1 (local app)"), null, 30);
        if (r.status() == 429) throw new Net.PubError("ambientCG says too many searches for now. Try again in a while.");
        if (r.status() != 200) throw new Net.PubError("ambientCG answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("ambientCG sent something unexpected.");
        return Util.map(m);
    }

    /** Every map inside v (however deep) whose "attribute" is RES: a material's 1K JPG download, as ambientCG lists it. */
    static Map<String, Object> download(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> x = Util.map(m);
            if (RES.equalsIgnoreCase(Util.str(x, "attribute")) && !Util.str(x, "downloadLink").isEmpty()) return x;
            for (Object o : x.values()) { Map<String, Object> f = download(o); if (f != null) return f; }
        } else if (v instanceof List<?> l) for (Object o : l) { Map<String, Object> f = download(o); if (f != null) return f; }
        return null;
    }

    /** Its preview picture: the 256 one where there is one, else the first. */
    static String preview(Map<String, Object> x) {
        Object p = x.get("previewImage");
        if (p instanceof String s) return Util.webUrl(s);
        Map<String, Object> m = Util.map(p);
        for (String k : m.keySet()) if (k.startsWith("256")) return Util.webUrl(m.get(k));
        for (Object o : m.values()) if (!Util.webUrl(o).isEmpty()) return Util.webUrl(o);
        return "";
    }

    static String sizeText(long bytes) { return bytes <= 0 ? "" : bytes >= 1_000_000 ? String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0) : Math.max(1, bytes / 1000) + " KB"; }

    /** One material as the page sees it. */
    static Map<String, Object> out(Map<String, Object> x) {
        String id = Util.str(x, "assetId");
        Map<String, Object> d = download(x);
        long size = d == null ? 0 : (long) Util.num(d, "size");
        List<Object> tags = new ArrayList<>();
        for (Object t : Util.list(x.get("tags"))) if (tags.size() < 12 && !String.valueOf(t).isBlank()) tags.add(String.valueOf(t));
        return Util.obj(Keys.ID, id, Keys.TITLE, Util.str(x, "displayName").isBlank() ? id : Util.str(x, "displayName"), Keys.THUMB, preview(x), Keys.SIZE, size, "size_text", sizeText(size),
                "has_download", d != null, OpenLink.LICENSE_URL, licence(), Keys.TAGS, tags, Keys.CATEGORY, Util.str(x, "displayCategory"), OpenLink.LANDING, site().isEmpty() ? "" : site() + "/view?id=" + Net.enc(id));
    }

    static Response search(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 100) return Response.err(400, "Type what to search for, like wood or brick.");
        if (api().isEmpty()) return Response.err(400, "ambientcgApi isn't set in its add-on's addresses.json.");
        int page;
        try { page = Math.max(1, Math.min(20, Integer.parseInt(q.getOrDefault("page", "1")))); } catch (NumberFormatException e) { page = 1; }
        String url = api() + "/full_json?type=Material&q=" + Net.enc(words) + "&limit=" + PAGE + "&offset=" + (page - 1) * PAGE + "&include=displayData,tagData,imageData,downloadData";
        try {
            Map<String, Object> d = getJson(url);
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(d.get("foundAssets"))) if (Util.str(x, "assetId").matches("[A-Za-z0-9_]{2,64}")) res.add(out(x));
            long count = (long) Util.num(d, "numberOfResults");
            return Response.ok(Util.obj(Keys.RESULTS, res, Keys.COUNT, count, "page", (long) page, "pages", Math.max(1, (count + PAGE - 1) / PAGE)));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search ambientCG: " + e.getMessage());
        }
    }

    /** The maps of one material's zip, kept in dir as color.jpg, height.jpg, …: only .jpg maps named for that material, each and all capped. */
    static Map<String, Path> unpack(Path zip, String id, Path dir) throws IOException {
        Pattern name = Pattern.compile(Pattern.quote(id) + "_" + RES + "_(Color|Displacement|Roughness|AmbientOcclusion|Metalness)\\.jpe?g", Pattern.CASE_INSENSITIVE);
        Map<String, Path> got = new LinkedHashMap<>();
        long all = 0;
        int entries = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (++entries > MAX_ENTRIES) throw new IllegalArgumentException("Its download holds too many files.");
                String path = e.getName().replace('\\', '/');
                if (path.startsWith("/") || path.contains("../") || path.equals("..") || path.contains(":")) throw new IllegalArgumentException("Its download has a file that points outside its folder.");
                Matcher m = name.matcher(path);
                if (e.isDirectory() || !m.matches()) continue;   // previews, other formats and sizes: left out
                String key = MAPS.get(m.group(1).toLowerCase(Locale.ROOT));
                if (got.containsKey(key)) continue;
                Path to = dir.resolve(key + ".jpg");
                long n = 0;
                byte[] buf = new byte[65536];
                try (var out = Files.newOutputStream(to)) {
                    for (int k; (k = in.read(buf)) > 0; ) {
                        n += k; all += k;
                        if (n > MAX_MAP || all > MAX_ALL) throw new IllegalArgumentException("Its maps are bigger than a 1K material's should be.");
                        out.write(buf, 0, k);
                    }
                }
                got.put(key, to);
            }
        }
        if (!got.containsKey("color")) throw new IllegalArgumentException("Its download has no colour map.");
        return got;
    }

    /** Saves one material into Catalog → Images (its colour map is the picture), with its other maps, source and licence. */
    static Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        if (!id.matches("[A-Za-z0-9_]{2,64}")) return Response.err(400, "Pick a material to save.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        if (api().isEmpty()) return Response.err(400, "ambientcgApi isn't set in its add-on's addresses.json.");
        synchronized (Store.LOCK) {
            for (Map<String, Object> x : Store.IMAGES.values())
                if (Util.str(x, ID).equals(id)) return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(x), "existing", true));
        }
        Path zip = null, dir = null;
        try {
            List<Map<String, Object>> found = Util.maps(getJson(api() + "/full_json?type=Material&id=" + Net.enc(id) + "&include=displayData,downloadData").get("foundAssets"));
            Map<String, Object> x = found.stream().filter((y) -> Util.str(y, "assetId").equals(id)).findFirst().orElse(null);
            if (x == null) return Response.err(404, "ambientCG has no material " + id + ".");
            Map<String, Object> d = download(x);
            if (d == null) return Response.err(400, "ambientCG has no 1K JPG download for " + id + ".");
            if (Util.num(d, "size") > MAX_ZIP) return Response.err(400, "Its download is " + sizeText((long) Util.num(d, "size")) + ", over the " + sizeText(MAX_ZIP) + " this takes.");
            zip = Files.createTempFile("pixel-ambientcg-", ".zip");
            dir = Files.createTempDirectory("pixel-ambientcg-");
            HttpResponse<InputStream> r = Net.fetchFile(Util.str(d, "downloadLink"), api(), Map.of("User-Agent", "PixelStudios/1 (local app)"), Duration.ofSeconds(120));
            if (r.statusCode() != 200) return Response.err(502, "Its download didn't come (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), zip, MAX_ZIP, "over " + sizeText(MAX_ZIP));
            Map<String, Path> maps = unpack(zip, id, dir);
            String name = Util.str(x, "displayName").isBlank() ? id : Util.str(x, "displayName");
            if (name.length() > 80) name = name.substring(0, 80);
            synchronized (Store.LOCK) {
                Map<String, Object> kept = new LinkedHashMap<>();
                String colour = Images.save(maps.get("color"), "x.jpg", "library", name, 1024);
                for (Map.Entry<String, Path> m : maps.entrySet())
                    if (!m.getKey().equals("color")) kept.put(m.getKey(), Images.save(m.getValue(), "x.jpg", "library", name + " " + m.getKey(), 1024));
                List<Object> all = new ArrayList<>(List.of(TAG, SOURCE));
                for (Object t : tags) if (!all.contains(t)) all.add(t);
                Map<String, Object> img = MediaStore.addImage(name, colour, SOURCE, all);
                img.put(Keys.MATERIAL, Util.obj(Keys.MAPS, kept, "metal", maps.containsKey("metal") ? 1 : 0, "rough", maps.containsKey("rough") ? 1 : 0.7, Keys.SIZE, 1));
                img.put(OpenLink.LICENSE, "cc0");
                img.put(OpenLink.LICENSE_NAME, "CC0 1.0");
                img.put(OpenLink.LICENSE_URL, licence());
                img.put(OpenLink.LANDING, site().isEmpty() ? "" : site() + "/view?id=" + Net.enc(id));
                img.put(Keys.CREDIT, "“" + name + "” from ambientCG.com (CC0)");
                img.put(ID, id);
                MediaStore.saveImageAndIndex(img);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(img), "existing", false, "maps", new ArrayList<>(maps.keySet())));
            }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "ambientCG");
        } finally {
            Util.deleteQuietly(zip);
            if (dir != null) try (var s = Files.list(dir)) { s.forEach((f) -> Util.deleteQuietly(f)); Util.deleteQuietly(dir); } catch (IOException ignored) {}
        }
    }

    /** The open APIs' field names this one uses (kept here: this add-on stands on its own). */
    static final class OpenLink {
        private OpenLink() {}
        static final String LICENSE = "license", LICENSE_NAME = "license_name", LICENSE_URL = "license_url", LANDING = "landing";
    }
}
