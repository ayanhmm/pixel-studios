package pixelstudios.templates.service;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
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
        String id = U.str(body, Keys.ID);
        if (Templates.rawTemplate(id) == null && Templates.block(id) == null) return Resp.err(404, "No template or block '" + id + "'.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Templates.class) {
            if (tags.isEmpty()) Templates.tagsMap().remove(id); else Templates.tagsMap().put(id, tags);
            StoreFiles.writeJson(Templates.tagsPath(), Templates.tagsMap());
        }
        return Resp.ok(U.obj(Keys.ID, id, Keys.TAGS, tags));
    }

    @Override public Resp saveBlock(Map<String, Object> body) throws IOException {
        String id = U.str(body, Keys.ID);
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_BLOCKS.get(id);
        if (!id.isEmpty() && mine == null) return Resp.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be changed: duplicate it (send from) and change the copy." : "No such block.");
        Map<String, Object> from = mine == null ? Templates.block(U.str(body, Keys.FROM)) : null;
        if (mine == null && from == null) return Resp.err(400, "Say which block to start from (from: a block id).");
        String kind = mine != null ? U.str(mine, Keys.KIND) : U.str(from, Keys.KIND);
        Map<String, Object> base = Templates.builtinBlock(mine != null ? U.str(mine, TemplateKeys.BASE) : from.containsKey(TemplateKeys.BASE) ? U.str(from, TemplateKeys.BASE) : U.str(from, Keys.ID));
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : mine != null ? U.str(mine, Keys.NAME) : U.str(from, Keys.NAME) + " (copy)";
        String badName = TemplateBodyValidator.blockNameError(name);
        if (badName != null) return Resp.err(400, badName);
        Map<String, Object> values = new LinkedHashMap<>(mine != null ? U.map(mine.get(Keys.VALUES)) : U.obj());
        Map<String, Object> fromVals = mine == null ? U.map(TemplateData.MY_BLOCKS.getOrDefault(U.str(from, Keys.ID), Map.of()).get(Keys.VALUES)) : Map.of();
        if (mine == null) for (Map<String, Object> s : U.maps(from.get(Keys.SETTINGS))) if (!s.containsKey(Keys.ADDON) || fromVals.containsKey(U.str(s, Keys.KEY))) values.put(U.str(s, Keys.KEY), s.get(Keys.DEFAULT));   // the copy starts as its source (an add-on's setting only where the source set it, 2026-12-12)
        if (body.get(Keys.VALUES) != null) values.putAll(U.map(body.get(Keys.VALUES)));
        String bad = TemplateSettingsChecks.valuesError(base, values);
        if (bad != null) return Resp.err(400, bad);
        if (body.containsKey(Keys.CUSTOM)) {   // its own movement, on top of what its base block does
            String badC = Templates.customError(kind, body.get(Keys.CUSTOM));
            if (badC != null) return Resp.err(400, badC);
        }
        Map<String, Object> b = mine != null ? mine : U.obj(Keys.ID, U.newId("b"), Keys.KIND, kind, TemplateKeys.BASE, U.str(base, Keys.ID), Keys.CREATED, U.stamp());
        if (body.containsKey(Keys.CUSTOM)) { if (body.get(Keys.CUSTOM) == null) b.remove(Keys.CUSTOM); else b.put(Keys.CUSTOM, U.clean(U.map(body.get(Keys.CUSTOM)))); }
        else if (mine == null && from.get(Keys.CUSTOM) != null) b.put(Keys.CUSTOM, from.get(Keys.CUSTOM));
        b.put(Keys.NAME, name);
        b.put(Keys.NOTE, body.containsKey(Keys.NOTE) ? U.str(body, Keys.NOTE).strip() : mine != null ? U.str(mine, Keys.NOTE) : U.str(from, Keys.NOTE));
        b.put(Keys.VALUES, values);
        TemplateData.putBlock(U.str(b, Keys.ID), b);
        StoreFiles.writeJson(Templates.blockPath(kind, U.str(b, Keys.ID)), b);
        return Resp.ok(Templates.block(U.str(b, Keys.ID)));
    }

    @Override public Resp deleteBlock(String id) throws IOException {
        Map<String, Object> mine = TemplateData.MY_BLOCKS.get(id);
        if (mine == null) return Resp.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be removed." : "No such block.");
        List<String> uses = TemplateSettingsChecks.usesOfBlock(id);
        if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        TemplateData.removeBlock(id);
        Path f = Templates.blockPath(U.str(mine, Keys.KIND), id);
        Bin.put(Keys.BLOCK, U.str(mine, Keys.NAME), List.of(f), U.obj(Keys.ID, id));   // into Recently deleted
        StoreChanges.touch(f);
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp saveTemplate(Map<String, Object> body) throws IOException {
        return TemplateSaving.save(body);
    }

    @Override public Resp deleteTemplate(String id) throws IOException {
        if (Templates.isBuiltinTemplate(id)) return Resp.err(400, "Built-in templates can't be removed.");
        if (!TemplateData.MY_TEMPLATES.containsKey(id)) return Resp.err(404, "No such template.");
        List<String> uses = TemplateSettingsChecks.usesOfTemplate(id);
        if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        Bin.put(Keys.TEMPLATE, U.str(TemplateData.removeTemplate(id), Keys.NAME), List.of(Templates.templatePath(id)), U.obj(Keys.ID, id));   // into Recently deleted
        StoreChanges.touch(Templates.templatePath(id));
        return Resp.ok(U.obj(Keys.OK, true));
    }
}
