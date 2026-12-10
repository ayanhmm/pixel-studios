package pixelstudios.templates.service;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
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
        String id = U.str(body, Keys.ID);
        if (!id.isEmpty() && Templates.isBuiltinTemplate(id)) return Resp.err(400, "Built-in templates can't be changed: duplicate it (send from) and change the copy.");
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_TEMPLATES.get(id);
        if (!id.isEmpty() && mine == null) return Resp.err(404, "No such template.");
        Map<String, Object> from = mine == null && U.truthy(body, Keys.FROM) ? Templates.rawTemplate(U.str(body, Keys.FROM)) : null;
        if (mine == null && U.truthy(body, Keys.FROM) && from == null) return Resp.err(400, "No template to start from: " + U.str(body, Keys.FROM));
        Map<String, Object> start = mine != null ? mine : from != null ? from : U.obj();
        String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : mine != null ? U.str(mine, Keys.NAME) : from != null ? U.str(from, Keys.NAME) + " (copy)" : "";
        String badName = TemplateBodyValidator.nameError(name, id);
        if (badName != null) return Resp.err(400, badName);
        String badSlot = TemplateBodyValidator.slotsError(body);
        if (badSlot != null) return Resp.err(400, badSlot);
        Map<String, Object> slots = new LinkedHashMap<>(U.map(start.get(Keys.SLOTS)));
        if (body.get(Keys.SLOTS) != null) for (Map.Entry<String, Object> e : U.map(body.get(Keys.SLOTS)).entrySet())
            slots.put(e.getKey(), TemplateNeeds.resolveBlock(e.getKey(), e.getValue()));
        Map<String, Object> settings = settings(body, start, slots);
        String bad = TemplateSettingsChecks.templateError(slots, settings);
        if (bad != null) return Resp.err(400, bad);
        // (code review 2026-12-02 #4) built on a copy: a check below that fails leaves the live template as it was
        Map<String, Object> t = mine != null ? new LinkedHashMap<>(mine) : U.obj(Keys.ID, U.newId("t"), Keys.CREATED, U.stamp());
        t.put(Keys.NAME, name);
        t.put(Keys.NOTE, body.containsKey(Keys.NOTE) ? U.str(body, Keys.NOTE).strip() : U.str(start, Keys.NOTE));
        String badPart = TemplateBodyValidator.partsError(body, U.str(t, Keys.NOTE));
        if (badPart != null) return Resp.err(400, badPart);
        t.put(Keys.SLOTS, slots);
        t.put(Keys.SETTINGS, settings);
        // (code review 2026-12-08 #27) a copy (from) keeps every part of its template the body leaves out, as ⧉ Duplicate does
        if (from != null) for (String k : List.of("instructions_own", "cast", "sfx", "elements", "bg_motion", "needs_own"))
            if (!body.containsKey(k) && from.get(k) != null) t.put(k, Json.parse(Json.write(from.get(k))));
        applyParts(t, body);
        if (t.get(Keys.CAST) instanceof Map || t.get(Keys.SFX) instanceof List || U.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA) instanceof Map)   // (2026-12-08) nothing pointing at a character or thing it doesn't have
            TemplateMembers.unpointAll(t.get(Keys.CAST) instanceof Map ? U.map(t.get(Keys.CAST)) : null, t.get(Keys.CAST) instanceof Map ? U.map(t.get(Keys.CAST)) : null, t.get(Keys.SFX), U.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA) instanceof Map ? U.map(U.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA)) : null);
        TemplateData.MY_TEMPLATES.put(U.str(t, Keys.ID), t);
        StoreFiles.writeJson(Templates.templatePath(U.str(t, Keys.ID)), t);
        return Resp.ok(Templates.template(U.str(t, Keys.ID)));
    }

    /** The settings sent, or else those of the template started from. */
    private static Map<String, Object> settings(Map<String, Object> body, Map<String, Object> start, Map<String, Object> slots) {
        Map<String, Object> settings = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : U.map(start.get(Keys.SETTINGS)).entrySet()) settings.put(e.getKey(), new LinkedHashMap<>(U.map(e.getValue())));
        if (body.get(Keys.SETTINGS) != null) {
            settings.clear();
            for (Map.Entry<String, Object> e : U.map(body.get(Keys.SETTINGS)).entrySet()) if (!U.map(e.getValue()).isEmpty()) settings.put(e.getKey(), U.map(e.getValue()));
        }
        if (body.get(Keys.SETTINGS) == null)   // settings of a block no longer in its slot go with it
            for (String k : new ArrayList<>(settings.keySet())) if (!U.str(slots, k).equals(U.str(U.map(start.get(Keys.SLOTS)), k))) settings.remove(k);
        return settings;
    }

    /** The template's own parts, as far as they're sent (checked before). */
    private static void applyParts(Map<String, Object> t, Map<String, Object> body) {
        if (body.containsKey(TemplateKeys.INSTRUCTIONS_OWN)) {   // the owner's own words for renderers and agents (✨ writes them from the template)
            String io = body.get(TemplateKeys.INSTRUCTIONS_OWN) == null ? "" : U.str(body, TemplateKeys.INSTRUCTIONS_OWN).strip();
            if (io.isEmpty()) t.remove(TemplateKeys.INSTRUCTIONS_OWN); else t.put(TemplateKeys.INSTRUCTIONS_OWN, io);
        }
        if (body.containsKey(Keys.CAST)) {   // its characters and things, each with its own place, size, look and move
            Map<String, Object> cast = U.clean(U.map(body.get(Keys.CAST)));
            if (body.get(Keys.CAST) == null || cast.isEmpty()) t.remove(Keys.CAST); else t.put(Keys.CAST, cast);
        }
        if (body.containsKey(Keys.SFX)) {   // its sound effects, pinned to moments (the template editor's 🔊 SFX)
            if (body.get(Keys.SFX) == null || U.list(body.get(Keys.SFX)).isEmpty()) t.remove(Keys.SFX); else t.put(Keys.SFX, new ArrayList<>(U.list(body.get(Keys.SFX))));
        }
        if (body.containsKey(Keys.ELEMENTS)) {   // things moving in its background (Background → Elements)
            if (body.get(Keys.ELEMENTS) == null || U.list(body.get(Keys.ELEMENTS)).isEmpty()) t.remove(Keys.ELEMENTS); else t.put(Keys.ELEMENTS, TemplateElements.elementsClean(body.get(Keys.ELEMENTS)));
        }
        if (body.containsKey(TemplateKeys.BG_MOTION)) {   // (2026-12-02) motion drawn over its background picture (Backgrounds → Motion on top)
            List<String> mo = Videos.motions(body.get(TemplateKeys.BG_MOTION));
            if (mo.isEmpty()) t.remove(TemplateKeys.BG_MOTION); else t.put(TemplateKeys.BG_MOTION, new ArrayList<Object>(mo));
        }
        if (body.containsKey(TemplateKeys.NEEDS_OWN)) {   // What it needs, as the owner set it (else worked out from its blocks)
            Map<String, Object> no = new LinkedHashMap<>();
            for (var e : U.map(body.get(TemplateKeys.NEEDS_OWN)).entrySet()) if (e.getValue() != null) no.put(e.getKey(), e.getValue() instanceof Number n ? (Object) n.longValue() : e.getValue());
            if (no.isEmpty()) t.remove(TemplateKeys.NEEDS_OWN); else t.put(TemplateKeys.NEEDS_OWN, no);
        }
    }
}
