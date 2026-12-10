package pixelstudios.templates.service;

import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.templates.TemplateSettingsChecks;
import pixelstudios.templates.Templates;
import pixelstudios.templates.api.TemplateService;
import pixelstudios.templates.validation.TemplateBodyValidator;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The owner's scene templates and blocks: saving, tagging and removing them. */
public final class TemplateServiceImpl implements TemplateService {
    @Override public void load() { Templates.load(); }

    @Override public Resp tag(Map<String, Object> body) throws IOException {
        String id = U.str(body, "id");
        if (Templates.rawTemplate(id) == null && Templates.block(id) == null) return Resp.err(404, "No template or block '" + id + "'.");
        List<Object> tags = MediaDetails.tags(body.get("tags"));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Templates.class) {
            if (tags.isEmpty()) Templates.tagsMap().remove(id); else Templates.tagsMap().put(id, tags);
            StoreFiles.writeJson(Templates.tagsPath(), Templates.tagsMap());
        }
        return Resp.ok(U.obj("id", id, "tags", tags));
    }

    @Override public Resp saveBlock(Map<String, Object> body) throws IOException {
        String id = U.str(body, "id");
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_BLOCKS.get(id);
        if (!id.isEmpty() && mine == null) return Resp.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be changed: duplicate it (send from) and change the copy." : "No such block.");
        Map<String, Object> from = mine == null ? Templates.block(U.str(body, "from")) : null;
        if (mine == null && from == null) return Resp.err(400, "Say which block to start from (from: a block id).");
        String kind = mine != null ? U.str(mine, "kind") : U.str(from, "kind");
        Map<String, Object> base = Templates.builtinBlock(mine != null ? U.str(mine, "base") : from.containsKey("base") ? U.str(from, "base") : U.str(from, "id"));
        String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : U.str(from, "name") + " (copy)";
        String badName = TemplateBodyValidator.blockNameError(name);
        if (badName != null) return Resp.err(400, badName);
        Map<String, Object> values = new LinkedHashMap<>(mine != null ? U.map(mine.get("values")) : U.obj());
        if (mine == null) for (Map<String, Object> s : U.maps(from.get("settings"))) values.put(U.str(s, "key"), s.get("default"));   // the copy starts as its source
        if (body.get("values") != null) values.putAll(U.map(body.get("values")));
        String bad = TemplateSettingsChecks.valuesError(base, values);
        if (bad != null) return Resp.err(400, bad);
        if (body.containsKey("custom")) {   // its own movement, on top of what its base block does
            String badC = Templates.customError(kind, body.get("custom"));
            if (badC != null) return Resp.err(400, badC);
        }
        Map<String, Object> b = mine != null ? mine : U.obj("id", U.newId("b"), "kind", kind, "base", U.str(base, "id"), "created", U.stamp());
        if (body.containsKey("custom")) { if (body.get("custom") == null) b.remove("custom"); else b.put("custom", U.clean(U.map(body.get("custom")))); }
        else if (mine == null && from.get("custom") != null) b.put("custom", from.get("custom"));
        b.put("name", name);
        b.put("note", body.containsKey("note") ? U.str(body, "note").strip() : mine != null ? U.str(mine, "note") : U.str(from, "note"));
        b.put("values", values);
        TemplateData.MY_BLOCKS.put(U.str(b, "id"), b);
        StoreFiles.writeJson(Templates.blockPath(kind, U.str(b, "id")), b);
        return Resp.ok(Templates.block(U.str(b, "id")));
    }

    @Override public Resp deleteBlock(String id) throws IOException {
        Map<String, Object> mine = TemplateData.MY_BLOCKS.get(id);
        if (mine == null) return Resp.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be removed." : "No such block.");
        List<String> uses = TemplateSettingsChecks.usesOfBlock(id);
        if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        TemplateData.MY_BLOCKS.remove(id);
        Path f = Templates.blockPath(U.str(mine, "kind"), id);
        Bin.put("block", U.str(mine, "name"), List.of(f), U.obj("id", id));   // into Recently deleted
        StoreChanges.touch(f);
        return Resp.ok(U.obj("ok", true));
    }

    @Override public Resp saveTemplate(Map<String, Object> body) throws IOException {
        return TemplateSaving.save(body);
    }

    @Override public Resp deleteTemplate(String id) throws IOException {
        if (Templates.isBuiltinTemplate(id)) return Resp.err(400, "Built-in templates can't be removed.");
        if (!TemplateData.MY_TEMPLATES.containsKey(id)) return Resp.err(404, "No such template.");
        List<String> uses = TemplateSettingsChecks.usesOfTemplate(id);
        if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        Bin.put("template", U.str(TemplateData.MY_TEMPLATES.remove(id), "name"), List.of(Templates.templatePath(id)), U.obj("id", id));   // into Recently deleted
        StoreChanges.touch(Templates.templatePath(id));
        return Resp.ok(U.obj("ok", true));
    }
}
