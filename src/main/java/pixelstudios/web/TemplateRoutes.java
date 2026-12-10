package pixelstudios.web;

import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateMembers;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.TemplateSettingsChecks;
import pixelstudios.templates.Templates;
import pixelstudios.store.TemplateData;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.catalog.Videos;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The template routes. */
public final class TemplateRoutes {
    // ------------------------------------------------------------ routes
    /** POST /templates/blocks {id?, from, name, note?, values?}; DELETE /templates/blocks/&lt;id&gt;;
     *  POST /templates {id?, from?, name, note?, slots, settings?}; DELETE /templates/&lt;id&gt;. */
    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("templates")) return null;
        Templates.load();
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("tags") && q.method().equals("POST")) {   // {id: a template or block, tags: [..]}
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
        boolean blocks = p.size() >= 2 && p.get(1).equals("blocks");
        if (blocks && p.size() == 2 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_BLOCKS.get(id);
            if (!id.isEmpty() && mine == null) return Resp.err(400, Templates.builtinBlock(id) != null ? "Built-in blocks can't be changed: duplicate it (send from) and change the copy." : "No such block.");
            Map<String, Object> from = mine == null ? Templates.block(U.str(body, "from")) : null;
            if (mine == null && from == null) return Resp.err(400, "Say which block to start from (from: a block id).");
            String kind = mine != null ? U.str(mine, "kind") : U.str(from, "kind");
            Map<String, Object> base = Templates.builtinBlock(mine != null ? U.str(mine, "base") : from.containsKey("base") ? U.str(from, "base") : U.str(from, "id"));
            String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : U.str(from, "name") + " (copy)";
            if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give the block a name of at most 60 characters.");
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
        if (blocks && p.size() == 3 && q.method().equals("DELETE")) {
            Map<String, Object> mine = TemplateData.MY_BLOCKS.get(p.get(2));
            if (mine == null) return Resp.err(400, Templates.builtinBlock(p.get(2)) != null ? "Built-in blocks can't be removed." : "No such block.");
            List<String> uses = TemplateSettingsChecks.usesOfBlock(p.get(2));
            if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
            TemplateData.MY_BLOCKS.remove(p.get(2));
            Path f = Templates.blockPath(U.str(mine, "kind"), p.get(2));
            Bin.put("block", U.str(mine, "name"), List.of(f), U.obj("id", p.get(2)));   // into Recently deleted
            StoreChanges.touch(f);
            return Resp.ok(U.obj("ok", true));
        }
        if (!blocks && p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            if (!id.isEmpty() && Templates.isBuiltinTemplate(id)) return Resp.err(400, "Built-in templates can't be changed: duplicate it (send from) and change the copy.");
            Map<String, Object> mine = id.isEmpty() ? null : TemplateData.MY_TEMPLATES.get(id);
            if (!id.isEmpty() && mine == null) return Resp.err(404, "No such template.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? Templates.rawTemplate(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Resp.err(400, "No template to start from: " + U.str(body, "from"));
            Map<String, Object> start = mine != null ? mine : from != null ? from : U.obj();
            String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : from != null ? U.str(from, "name") + " (copy)" : "";
            if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give the template a name of at most 60 characters.");
            for (Object o : Templates.allTemplates()) {
                Map<String, Object> other = U.map(o);
                if (U.str(other, "name").equalsIgnoreCase(name) && !U.str(other, "id").equals(id)) return Resp.err(400, "There's already a template called “" + name + "”.");
            }
            Map<String, Object> slots = new LinkedHashMap<>(U.map(start.get("slots")));
            if (body.get("slots") != null) for (Map.Entry<String, Object> e : U.map(body.get("slots")).entrySet()) {
                String bid = Templates.SLOTS.contains(e.getKey()) ? TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) : null;
                if (bid == null) return Resp.err(400, "slot " + e.getKey() + ": no such " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”");
                slots.put(e.getKey(), bid);
            }
            Map<String, Object> settings = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(start.get("settings")).entrySet()) settings.put(e.getKey(), new LinkedHashMap<>(U.map(e.getValue())));
            if (body.get("settings") != null) {
                settings.clear();
                for (Map.Entry<String, Object> e : U.map(body.get("settings")).entrySet()) if (!U.map(e.getValue()).isEmpty()) settings.put(e.getKey(), U.map(e.getValue()));
            }
            if (body.get("settings") == null)   // settings of a block no longer in its slot go with it
                for (String k : new ArrayList<>(settings.keySet())) if (!U.str(slots, k).equals(U.str(U.map(start.get("slots")), k))) settings.remove(k);
            String bad = TemplateSettingsChecks.templateError(slots, settings);
            if (bad != null) return Resp.err(400, bad);
            // (code review 2026-12-02 #4) built on a copy: a check below that fails leaves the live template as it was
            Map<String, Object> t = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("t"), "created", U.stamp());
            t.put("name", name);
            t.put("note", body.containsKey("note") ? U.str(body, "note").strip() : U.str(start, "note"));
            if (U.str(t, "note").length() > 300) return Resp.err(400, "The note is at most 300 characters.");
            t.put("slots", slots);
            t.put("settings", settings);
            // (code review 2026-12-08 #27) a copy (from) keeps every part of its template the body leaves out, as ⧉ Duplicate does
            if (from != null) for (String k : List.of("instructions_own", "cast", "sfx", "elements", "bg_motion", "needs_own"))
                if (!body.containsKey(k) && from.get(k) != null) t.put(k, Json.parse(Json.write(from.get(k))));
            if (body.containsKey("instructions_own")) {   // the owner's own words for renderers and agents (✨ writes them from the template)
                String io = body.get("instructions_own") == null ? "" : U.str(body, "instructions_own").strip();
                if (io.length() > 6000) return Resp.err(400, "Its instructions are at most 6,000 characters.");
                if (io.isEmpty()) t.remove("instructions_own"); else t.put("instructions_own", io);
            }
            if (body.containsKey("cast")) {   // its characters and things, each with its own place, size, look and move
                String badCast = TemplateNeeds.castError(body.get("cast"));
                if (badCast != null) return Resp.err(400, badCast);
                Map<String, Object> cast = U.clean(U.map(body.get("cast")));
                if (body.get("cast") == null || cast.isEmpty()) t.remove("cast"); else t.put("cast", cast);
            }
            if (body.containsKey("sfx")) {   // its sound effects, pinned to moments (the template editor's 🔊 SFX)
                String badSfx = TemplateElements.sfxError(body.get("sfx"));
                if (badSfx != null) return Resp.err(400, badSfx);
                if (body.get("sfx") == null || U.list(body.get("sfx")).isEmpty()) t.remove("sfx"); else t.put("sfx", new ArrayList<>(U.list(body.get("sfx"))));
            }
            if (body.containsKey("elements")) {   // things moving in its background (Background → Elements)
                String badEl = TemplateElements.elementsError(body.get("elements"));
                if (badEl != null) return Resp.err(400, badEl);
                if (body.get("elements") == null || U.list(body.get("elements")).isEmpty()) t.remove("elements"); else t.put("elements", TemplateElements.elementsClean(body.get("elements")));
            }
            if (body.containsKey("bg_motion")) {   // (2026-12-02) motion drawn over its background picture (Backgrounds → Motion on top)
                List<String> mo = Videos.motions(body.get("bg_motion"));
                if (mo == null) return Resp.err(400, "bg_motion is a list of at most 6 of " + String.join(", ", Videos.MOTIONS));
                if (mo.isEmpty()) t.remove("bg_motion"); else t.put("bg_motion", new ArrayList<Object>(mo));
            }
            if (body.containsKey("needs_own")) {   // What it needs, as the owner set it (else worked out from its blocks)
                String badNeeds = TemplateNeeds.needsOwnError(body.get("needs_own"));
                if (badNeeds != null) return Resp.err(400, badNeeds);
                Map<String, Object> no = new LinkedHashMap<>();
                for (var e : U.map(body.get("needs_own")).entrySet()) if (e.getValue() != null) no.put(e.getKey(), e.getValue() instanceof Number n ? (Object) n.longValue() : e.getValue());
                if (no.isEmpty()) t.remove("needs_own"); else t.put("needs_own", no);
            }
            if (t.get("cast") instanceof Map || t.get("sfx") instanceof List || U.map(t.get("settings")).get("camera") instanceof Map)   // (2026-12-08) nothing pointing at a character or thing it doesn't have
                TemplateMembers.unpointAll(t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("sfx"), U.map(t.get("settings")).get("camera") instanceof Map ? U.map(U.map(t.get("settings")).get("camera")) : null);
            TemplateData.MY_TEMPLATES.put(U.str(t, "id"), t);
            StoreFiles.writeJson(Templates.templatePath(U.str(t, "id")), t);
            return Resp.ok(Templates.template(U.str(t, "id")));
        }
        if (!blocks && p.size() == 2 && q.method().equals("DELETE")) {
            if (Templates.isBuiltinTemplate(p.get(1))) return Resp.err(400, "Built-in templates can't be removed.");
            if (!TemplateData.MY_TEMPLATES.containsKey(p.get(1))) return Resp.err(404, "No such template.");
            List<String> uses = TemplateSettingsChecks.usesOfTemplate(p.get(1));
            if (!uses.isEmpty()) return Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
            Bin.put("template", U.str(TemplateData.MY_TEMPLATES.remove(p.get(1)), "name"), List.of(Templates.templatePath(p.get(1))), U.obj("id", p.get(1)));   // into Recently deleted
            StoreChanges.touch(Templates.templatePath(p.get(1)));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
