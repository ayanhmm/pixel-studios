package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.standins.FakeAmbientCg;

import java.nio.file.Files;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: ambientcg (2026-12-27). */
final class AmbientCgTests {
    private AmbientCgTests() {}

    /**
     * ambientCG: a search shows each material's preview and its 1K JPG download size; saving downloads only that zip and
     * keeps only the maps the 3D player uses, tagged "surface material", with its licence, once; a zip that points
     * outside its folder, one that is too big, and one that unpacks too big are refused, leaving nothing behind;
     * deleting the material takes its maps with it.
     */
    static void ambientcg(TestContext ctx) {
        check(Calls.getStatus("/api/ambientcg/materials/search?q=") == 400);
        JsonValue d = get("/api/ambientcg/materials/search?q=wood");
        String asked = FakeAmbientCg.SEEN.get(FakeAmbientCg.SEEN.size() - 1);
        check(asked.startsWith("/api/v2/full_json?type=Material&q=wood") && asked.contains("include=") && asked.contains("downloadData"), asked);
        JsonValue wood = d.get("results").find(x -> x.str("id").equals(FakeAmbientCg.GOOD));
        check(wood.str("title").equals("Wood 049") && wood.str("thumb").endsWith("_256.png") && wood.get("size").is(4_200_000) && wood.str("size_text").equals("4.2 MB") && wood.truthy("has_download"), wood);
        eq(d.get("results").size(), 4);
        int before = FakeAmbientCg.SEEN.size();
        JsonValue im = ok("/api/ambientcg/materials/save", JsonValue.obj("id", FakeAmbientCg.GOOD, "tags", "floor"));
        List<String> calls = List.copyOf(FakeAmbientCg.SEEN.subList(before, FakeAmbientCg.SEEN.size()));
        check(calls.stream().filter(u -> u.startsWith("/get")).toList().equals(List.of("/get?file=" + FakeAmbientCg.GOOD + "_1K-JPG.zip")), calls);   // only the 1K JPG, only once
        JsonValue i = im.get("image"), maps = i.get("material").get("maps");
        check(!im.truthy("existing") && i.get("tags").contains("surface material") && i.get("tags").contains("ambientcg") && i.get("tags").contains("floor")
                && i.str("license").equals("cc0") && i.str("license_name").equals("CC0 1.0") && i.str("license_url").contains("publicdomain/zero") && i.str("ambientcg_id").equals(FakeAmbientCg.GOOD) && i.str("credit").contains("ambientCG"), im);
        check(new java.util.TreeSet<>(maps.keys()).equals(new java.util.TreeSet<>(List.of("height", "rough"))) && !i.get("material").get("maps").has("normal"), maps);   // no normal map, preview, 2K map or other files
        for (String k : List.of("height", "rough")) check(Files.isRegularFile(ctx.data.resolve(maps.str(k))), k, maps);
        check(ok("/api/ambientcg/materials/save", JsonValue.obj("id", FakeAmbientCg.GOOD)).truthy("existing"));
        int images = get("/api/state").get("images").size();
        for (String bad : List.of(FakeAmbientCg.ESCAPE, FakeAmbientCg.HUGE, FakeAmbientCg.BOMB, "../etc", "no such"))
            check(Calls.post("/api/ambientcg/materials/save", JsonValue.obj("id", bad)) / 100 == 4, bad);
        eq(get("/api/state").get("images").size(), images);   // nothing kept from a refused one
        Api.delete("/api/images/" + i.str("id"));
        for (String k : List.of("height", "rough")) check(!Files.exists(ctx.data.resolve(maps.str(k))), "its " + k + " map stays after it was deleted");
        check(TestEnvironment.AC_PORT > 0);
    }
}
