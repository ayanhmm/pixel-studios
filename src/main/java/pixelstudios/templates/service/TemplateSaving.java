package pixelstudios.templates.service;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Videos;
import pixelstudios.http.Response;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.TemplateData;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateMembers;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.TemplateSettingsChecks;
import pixelstudios.templates.Templates;
import pixelstudios.templates.validation.TemplateBodyValidator;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saving a template: a new one, a copy of another, or changes to one of the owner's. */
final class TemplateSaving {
    private TemplateSaving() {}

    static Response save(Map<String, Object> body) throws IOException {
        String id = Util.str(body, Keys.ID);
        if (!id.isEmpty() && Templates.isBuiltinTemplate(id)) return Response.err(400, "Built-in templates can't be changed: duplicate it (send from) and change the copy.");
        Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_TEMPLATES.get(id);
        if (!id.isEmpty() && mine == null) return Response.err(404, "No such template.");
        Map<String, Object> from = mine == null && Util.truthy(body, Keys.FROM) ? Templates.rawTemplate(Util.str(body, Keys.FROM)) : null;
        if (mine == null && Util.truthy(body, Keys.FROM) && from == null) return Response.err(400, "No template to start from: " + Util.str(body, Keys.FROM));
        Map<String, Object> start = mine != null ? mine : from != null ? from : Util.obj();
        String name = body.containsKey(Keys.NAME) ? Util.str(body, Keys.NAME).strip() : mine != null ? Util.str(mine, Keys.NAME) : from != null ? Util.str(from, Keys.NAME) + " (copy)" : "";
        String badName = TemplateBodyValidator.nameError(name, id);
        if (badName != null) return Response.err(400, badName);
        String badSlot = TemplateBodyValidator.slotsError(body);
        if (badSlot != null) return Response.err(400, badSlot);
        Map<String, Object> slots = new LinkedHashMap<>(Util.map(start.get(Keys.SLOTS)));
        if (body.get(Keys.SLOTS) != null) for (Map.Entry<String, Object> e : Util.map(body.get(Keys.SLOTS)).entrySet())
            slots.put(e.getKey(), TemplateNeeds.resolveBlock(e.getKey(), e.getValue()));
        Map<String, Object> settings = settings(body, start, slots);
        String bad = TemplateSettingsChecks.templateError(slots, settings);
        if (bad != null) return Response.err(400, bad);
        // (code review 2026-12-02 #4) built on a copy: a check below that fails leaves the live template as it was
        Map<String, Object> t = mine != null ? new LinkedHashMap<>(mine) : Util.obj(Keys.ID, Util.newId("t"), Keys.CREATED, Util.stamp());
        t.put(Keys.NAME, name);
        t.put(Keys.NOTE, body.containsKey(Keys.NOTE) ? Util.str(body, Keys.NOTE).strip() : Util.str(start, Keys.NOTE));
        String badPart = TemplateBodyValidator.partsError(body, Util.str(t, Keys.NOTE));
        if (badPart != null) return Response.err(400, badPart);
        t.put(Keys.SLOTS, slots);
        t.put(Keys.SETTINGS, settings);
        // (code review 2026-12-08 #27) a copy (from) keeps every part of its template the body leaves out, as ⧉ Duplicate does
        if (from != null) for (String k : List.of("instructions_own", "cast", "sfx", "elements", "bg_motion", "needs_own", "preview", "video_style", "video_style_settings"))
            if (!body.containsKey(k) && from.get(k) != null) t.put(k, Json.parse(Json.write(from.get(k))));
        applyParts(t, body);
        if (t.get(Keys.CAST) instanceof Map || t.get(Keys.SFX) instanceof List || Util.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA) instanceof Map)   // (2026-12-08) nothing pointing at a character or thing it doesn't have
            TemplateMembers.unpointAll(t.get(Keys.CAST) instanceof Map ? Util.map(t.get(Keys.CAST)) : null, t.get(Keys.CAST) instanceof Map ? Util.map(t.get(Keys.CAST)) : null, t.get(Keys.SFX), Util.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA) instanceof Map ? Util.map(Util.map(t.get(Keys.SETTINGS)).get(Keys.CAMERA)) : null);
        TemplateData.putTemplate(Util.str(t, Keys.ID), t);
        StoreFiles.writeJson(Templates.templatePath(Util.str(t, Keys.ID)), t);
        return Response.ok(Templates.template(Util.str(t, Keys.ID)));
    }

    /** The settings sent, or else those of the template started from. */
    private static Map<String, Object> settings(Map<String, Object> body, Map<String, Object> start, Map<String, Object> slots) {
        Map<String, Object> settings = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Util.map(start.get(Keys.SETTINGS)).entrySet()) settings.put(e.getKey(), new LinkedHashMap<>(Util.map(e.getValue())));
        if (body.get(Keys.SETTINGS) != null) {
            settings.clear();
            for (Map.Entry<String, Object> e : Util.map(body.get(Keys.SETTINGS)).entrySet()) if (!Util.map(e.getValue()).isEmpty()) settings.put(e.getKey(), Util.map(e.getValue()));
        }
        if (body.get(Keys.SETTINGS) == null)   // settings of a block no longer in its slot go with it
            for (String k : new ArrayList<>(settings.keySet())) if (!Util.str(slots, k).equals(Util.str(Util.map(start.get(Keys.SLOTS)), k))) settings.remove(k);
        return settings;
    }

    /** The template's own parts, as far as they're sent (checked before). */
    private static void applyParts(Map<String, Object> t, Map<String, Object> body) {
        if (body.containsKey(TemplateKeys.INSTRUCTIONS_OWN)) {   // the owner's own words for renderers and agents (✨ writes them from the template)
            String io = body.get(TemplateKeys.INSTRUCTIONS_OWN) == null ? "" : Util.str(body, TemplateKeys.INSTRUCTIONS_OWN).strip();
            if (io.isEmpty()) t.remove(TemplateKeys.INSTRUCTIONS_OWN); else t.put(TemplateKeys.INSTRUCTIONS_OWN, io);
        }
        if (body.containsKey(Keys.CAST)) {   // its characters and things, each with its own place, size, look and move
            Map<String, Object> cast = Util.clean(Util.map(body.get(Keys.CAST)));
            if (body.get(Keys.CAST) == null || cast.isEmpty()) t.remove(Keys.CAST); else t.put(Keys.CAST, cast);
        }
        if (body.containsKey(Keys.SFX)) {   // its sound effects, pinned to moments (the template editor's 🔊 SFX)
            if (body.get(Keys.SFX) == null || Util.list(body.get(Keys.SFX)).isEmpty()) t.remove(Keys.SFX); else t.put(Keys.SFX, new ArrayList<>(Util.list(body.get(Keys.SFX))));
        }
        if (body.containsKey(Keys.ELEMENTS)) {   // things moving in its background (Background → Elements)
            if (body.get(Keys.ELEMENTS) == null || Util.list(body.get(Keys.ELEMENTS)).isEmpty()) t.remove(Keys.ELEMENTS); else t.put(Keys.ELEMENTS, TemplateElements.elementsClean(body.get(Keys.ELEMENTS)));
        }
        if (body.containsKey(TemplateKeys.BG_MOTION)) {   // (2026-12-02) motion drawn over its background picture (Backgrounds → Motion on top)
            List<String> mo = Videos.motions(body.get(TemplateKeys.BG_MOTION));
            if (mo.isEmpty()) t.remove(TemplateKeys.BG_MOTION); else t.put(TemplateKeys.BG_MOTION, new ArrayList<Object>(mo));
        }
        // (2026-12-27) its video style and that style's settings: empty (or null) leaves the scenes to their video's
        if (body.containsKey(Keys.VIDEO_STYLE)) { if (body.get(Keys.VIDEO_STYLE) instanceof String v && !v.isEmpty()) t.put(Keys.VIDEO_STYLE, v); else t.remove(Keys.VIDEO_STYLE); }
        if (body.containsKey(Keys.VIDEO_STYLE_SETTINGS)) { if (body.get(Keys.VIDEO_STYLE_SETTINGS) instanceof Map<?, ?> m && !m.isEmpty()) t.put(Keys.VIDEO_STYLE_SETTINGS, new LinkedHashMap<>(Util.map(m))); else t.remove(Keys.VIDEO_STYLE_SETTINGS); }
        if (body.containsKey(TemplateKeys.NEEDS_OWN)) {   // What it needs, as the owner set it (else worked out from its blocks)
            Map<String, Object> no = new LinkedHashMap<>();
            for (var e : Util.map(body.get(TemplateKeys.NEEDS_OWN)).entrySet()) if (e.getValue() != null) no.put(e.getKey(), e.getValue() instanceof Number n ? (Object) n.longValue() : e.getValue());
            if (no.isEmpty()) t.remove(TemplateKeys.NEEDS_OWN); else t.put(TemplateKeys.NEEDS_OWN, no);
        }
        if (body.containsKey(Keys.PREVIEW)) {   // (2026-12-26) what its own preview shows instead of the sample picture and words; scenes never use it
            Map<String, Object> shown = new LinkedHashMap<>();
            for (String k : TemplateNeeds.PREVIEW_PARTS) { String v = Util.str(Util.map(body.get(Keys.PREVIEW)), k).strip(); if (!v.isEmpty()) shown.put(k, v); }
            if (shown.isEmpty()) t.remove(Keys.PREVIEW); else t.put(Keys.PREVIEW, shown);
        }
    }
}
