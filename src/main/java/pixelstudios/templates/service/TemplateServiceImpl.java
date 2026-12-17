package pixelstudios.templates.service;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.templates.TemplateSettingsChecks;
import pixelstudios.templates.Templates;
import pixelstudios.templates.api.TemplateService;
import pixelstudios.templates.validation.TemplateBodyValidator;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The owner's scene templates and blocks: saving, tagging and removing them. */
public final class TemplateServiceImpl implements TemplateService {
    @Override public void load() { Templates.load(); }

    @Override public Response tag(Map<String, Object> body) throws IOException {
        String id = Util.str(body, Keys.ID);
        if (Templates.rawTemplate(id) == null && Templates.block(id) == null) return Response.err(404, "No template or block '" + id + "'.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        synchronized (Templates.class) {
            if (tags.isEmpty()) Templates.tagsMap().remove(id); else Templates.tagsMap().put(id, tags);
            StoreFiles.writeJson(Templates.tagsPath(), Templates.tagsMap());
        }
        return Response.ok(Util.obj(Keys.ID, id, Keys.TAGS, tags));
    }

    @Override public Response saveBlock(Map<String, Object> body) throws IOException {
        String id = Util.str(body, Keys.ID);
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_BLOCKS.get(id);
        if (!id.isEmpty() && mine == null) return Response.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be changed: duplicate it (send from) and change the copy." : "No such block.");
        Map<String, Object> from = mine == null ? Templates.block(Util.str(body, Keys.FROM)) : null;
        if (mine == null && from == null) return Response.err(400, "Say which block to start from (from: a block id).");
        String kind = mine != null ? Util.str(mine, Keys.KIND) : Util.str(from, Keys.KIND);
        Map<String, Object> base = Templates.builtinBlock(mine != null ? Util.str(mine, TemplateKeys.BASE) : from.containsKey(TemplateKeys.BASE) ? Util.str(from, TemplateKeys.BASE) : Util.str(from, Keys.ID));
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : mine != null ? Util.str(mine, Keys.NAME) : Util.str(from, Keys.NAME) + " (copy)";
        String badName = TemplateBodyValidator.blockNameError(name);
        if (badName != null) return Response.err(400, badName);
        Map<String, Object> values = new LinkedHashMap<>(mine != null ? Util.map(mine.get(Keys.VALUES)) : Util.obj());
        Map<String, Object> fromVals = mine == null ? Util.map(TemplateData.MY_BLOCKS.getOrDefault(Util.str(from, Keys.ID), Map.of()).get(Keys.VALUES)) : Map.of();
        if (mine == null) for (Map<String, Object> s : Util.maps(from.get(Keys.SETTINGS))) if (!s.containsKey(Keys.ADDON) || fromVals.containsKey(Util.str(s, Keys.KEY))) values.put(Util.str(s, Keys.KEY), s.get(Keys.DEFAULT));   // the copy starts as its source (an add-on's setting only where the source set it, 2026-12-12)
        if (body.get(Keys.VALUES) != null) values.putAll(Util.map(body.get(Keys.VALUES)));
        String bad = TemplateSettingsChecks.valuesError(base, values);
        if (bad != null) return Response.err(400, bad);
        if (body.containsKey(Keys.CUSTOM)) {   // its own movement, on top of what its base block does
            String badC = Templates.customError(kind, body.get(Keys.CUSTOM));
            if (badC != null) return Response.err(400, badC);
        }
        Map<String, Object> b = mine != null ? mine : Util.obj(Keys.ID, Util.newId("b"), Keys.KIND, kind, TemplateKeys.BASE, Util.str(base, Keys.ID), Keys.CREATED, Util.stamp());
        if (body.containsKey(Keys.CUSTOM)) { if (body.get(Keys.CUSTOM) == null) b.remove(Keys.CUSTOM); else b.put(Keys.CUSTOM, Util.clean(Util.map(body.get(Keys.CUSTOM)))); }
        else if (mine == null && from.get(Keys.CUSTOM) != null) b.put(Keys.CUSTOM, from.get(Keys.CUSTOM));
        b.put(Keys.NAME, name);
        b.put(Keys.NOTE, body.containsKey(Keys.NOTE) ? Util.str(body, Keys.NOTE).strip() : mine != null ? Util.str(mine, Keys.NOTE) : Util.str(from, Keys.NOTE));
        b.put(Keys.VALUES, values);
        TemplateData.putBlock(Util.str(b, Keys.ID), b);
        StoreFiles.writeJson(Templates.blockPath(kind, Util.str(b, Keys.ID)), b);
        return Response.ok(Templates.block(Util.str(b, Keys.ID)));
    }

    @Override public Response deleteBlock(String id) throws IOException {
        Map<String, Object> mine = TemplateData.MY_BLOCKS.get(id);
        if (mine == null) return Response.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be removed." : "No such block.");
        List<String> uses = TemplateSettingsChecks.usesOfBlock(id);
        if (!uses.isEmpty()) return Response.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        TemplateData.removeBlock(id);
        Path f = Templates.blockPath(Util.str(mine, Keys.KIND), id);
        Bin.put(Keys.BLOCK, Util.str(mine, Keys.NAME), List.of(f), Util.obj(Keys.ID, id));   // into Recently deleted
        StoreChanges.touch(f);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response saveTemplate(Map<String, Object> body) throws IOException {
        return TemplateSaving.save(body);
    }

    @Override public Response deleteTemplate(String id) throws IOException {
        if (Templates.isBuiltinTemplate(id)) return Response.err(400, "Built-in templates can't be removed.");
        if (!TemplateData.MY_TEMPLATES.containsKey(id)) return Response.err(404, "No such template.");
        List<String> uses = TemplateSettingsChecks.usesOfTemplate(id);
        if (!uses.isEmpty()) return Response.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
        Bin.put(Keys.TEMPLATE, Util.str(TemplateData.removeTemplate(id), Keys.NAME), List.of(Templates.templatePath(id)), Util.obj(Keys.ID, id));   // into Recently deleted
        StoreChanges.touch(Templates.templatePath(id));
        return Response.ok(Util.obj(Keys.OK, true));
    }
}
