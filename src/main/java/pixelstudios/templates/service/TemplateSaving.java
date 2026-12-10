package pixelstudios.templates.service;

import pixelstudios.catalog.Videos;
import pixelstudios.http.Resp;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateMembers;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.TemplateSettingsChecks;
import pixelstudios.templates.Templates;
import pixelstudios.templates.validation.TemplateBodyValidator;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saving a template: a new one, a copy of another, or changes to one of the owner's. */
final class TemplateSaving {
    private TemplateSaving() {}

    static Resp save(Map<String, Object> body) throws IOException {
        String id = U.str(body, "id");
        if (!id.isEmpty() && Templates.isBuiltinTemplate(id)) return Resp.err(400, "Built-in templates can't be changed: duplicate it (send from) and change the copy.");
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_TEMPLATES.get(id);
        if (!id.isEmpty() && mine == null) return Resp.err(404, "No such template.");
        Map<String, Object> from = mine == null && U.truthy(body, "from") ? Templates.rawTemplate(U.str(body, "from")) : null;
        if (mine == null && U.truthy(body, "from") && from == null) return Resp.err(400, "No template to start from: " + U.str(body, "from"));
        Map<String, Object> start = mine != null ? mine : from != null ? from : U.obj();
        String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : from != null ? U.str(from, "name") + " (copy)" : "";
        String badName = TemplateBodyValidator.nameError(name, id);
        if (badName != null) return Resp.err(400, badName);
        String badSlot = TemplateBodyValidator.slotsError(body);
        if (badSlot != null) return Resp.err(400, badSlot);
        Map<String, Object> slots = new LinkedHashMap<>(U.map(start.get("slots")));
        if (body.get("slots") != null) for (Map.Entry<String, Object> e : U.map(body.get("slots")).entrySet())
            slots.put(e.getKey(), TemplateNeeds.resolveBlock(e.getKey(), e.getValue()));
        Map<String, Object> settings = settings(body, start, slots);
        String bad = TemplateSettingsChecks.templateError(slots, settings);
        if (bad != null) return Resp.err(400, bad);
        // (code review 2026-12-02 #4) built on a copy: a check below that fails leaves the live template as it was
        Map<String, Object> t = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("t"), "created", U.stamp());
        t.put("name", name);
        t.put("note", body.containsKey("note") ? U.str(body, "note").strip() : U.str(start, "note"));
        String badPart = TemplateBodyValidator.partsError(body, U.str(t, "note"));
        if (badPart != null) return Resp.err(400, badPart);
        t.put("slots", slots);
        t.put("settings", settings);
        // (code review 2026-12-08 #27) a copy (from) keeps every part of its template the body leaves out, as ⧉ Duplicate does
        if (from != null) for (String k : List.of("instructions_own", "cast", "sfx", "elements", "bg_motion", "needs_own"))
            if (!body.containsKey(k) && from.get(k) != null) t.put(k, Json.parse(Json.write(from.get(k))));
        applyParts(t, body);
        if (t.get("cast") instanceof Map || t.get("sfx") instanceof List || U.map(t.get("settings")).get("camera") instanceof Map)   // (2026-12-08) nothing pointing at a character or thing it doesn't have
            TemplateMembers.unpointAll(t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("sfx"), U.map(t.get("settings")).get("camera") instanceof Map ? U.map(U.map(t.get("settings")).get("camera")) : null);
        TemplateData.MY_TEMPLATES.put(U.str(t, "id"), t);
        StoreFiles.writeJson(Templates.templatePath(U.str(t, "id")), t);
        return Resp.ok(Templates.template(U.str(t, "id")));
    }

    /** The settings sent, or else those of the template started from. */
    private static Map<String, Object> settings(Map<String, Object> body, Map<String, Object> start, Map<String, Object> slots) {
        Map<String, Object> settings = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : U.map(start.get("settings")).entrySet()) settings.put(e.getKey(), new LinkedHashMap<>(U.map(e.getValue())));
        if (body.get("settings") != null) {
            settings.clear();
            for (Map.Entry<String, Object> e : U.map(body.get("settings")).entrySet()) if (!U.map(e.getValue()).isEmpty()) settings.put(e.getKey(), U.map(e.getValue()));
        }
        if (body.get("settings") == null)   // settings of a block no longer in its slot go with it
            for (String k : new ArrayList<>(settings.keySet())) if (!U.str(slots, k).equals(U.str(U.map(start.get("slots")), k))) settings.remove(k);
        return settings;
    }

    /** The template's own parts, as far as they're sent (checked before). */
    private static void applyParts(Map<String, Object> t, Map<String, Object> body) {
        if (body.containsKey("instructions_own")) {   // the owner's own words for renderers and agents (✨ writes them from the template)
            String io = body.get("instructions_own") == null ? "" : U.str(body, "instructions_own").strip();
            if (io.isEmpty()) t.remove("instructions_own"); else t.put("instructions_own", io);
        }
        if (body.containsKey("cast")) {   // its characters and things, each with its own place, size, look and move
            Map<String, Object> cast = U.clean(U.map(body.get("cast")));
            if (body.get("cast") == null || cast.isEmpty()) t.remove("cast"); else t.put("cast", cast);
        }
        if (body.containsKey("sfx")) {   // its sound effects, pinned to moments (the template editor's 🔊 SFX)
            if (body.get("sfx") == null || U.list(body.get("sfx")).isEmpty()) t.remove("sfx"); else t.put("sfx", new ArrayList<>(U.list(body.get("sfx"))));
        }
        if (body.containsKey("elements")) {   // things moving in its background (Background → Elements)
            if (body.get("elements") == null || U.list(body.get("elements")).isEmpty()) t.remove("elements"); else t.put("elements", TemplateElements.elementsClean(body.get("elements")));
        }
        if (body.containsKey("bg_motion")) {   // (2026-12-02) motion drawn over its background picture (Backgrounds → Motion on top)
            List<String> mo = Videos.motions(body.get("bg_motion"));
            if (mo.isEmpty()) t.remove("bg_motion"); else t.put("bg_motion", new ArrayList<Object>(mo));
        }
        if (body.containsKey("needs_own")) {   // What it needs, as the owner set it (else worked out from its blocks)
            Map<String, Object> no = new LinkedHashMap<>();
            for (var e : U.map(body.get("needs_own")).entrySet()) if (e.getValue() != null) no.put(e.getKey(), e.getValue() instanceof Number n ? (Object) n.longValue() : e.getValue());
            if (no.isEmpty()) t.remove("needs_own"); else t.put("needs_own", no);
        }
    }
}
