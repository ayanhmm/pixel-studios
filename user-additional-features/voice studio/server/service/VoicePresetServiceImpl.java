package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.VoicePresetService;
import pixelstudios.addons.voicestudio.dao.VoicePresetDao;
import pixelstudios.addons.voicestudio.validation.ReadyTunings;
import pixelstudios.addons.voicestudio.validation.VoicePresetValidator;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The owner's own voice tunings (called voices until 2026-12-31): Catalog → Audio → Voice tuning. */
public final class VoicePresetServiceImpl implements VoicePresetService {
    // ---- (2026-12-08, owner: "allow user to add/rename custom voices with his own sliding settings") the owner's own
    // voices: named settings of the Voice and Clean tabs, listed with the ready-made ones in the Voice tab's dropdown.
    // Picking one copies its settings onto the take (or a voice card's effects): changing or deleting it later changes
    // nothing already set. Kept in user-data/settings/voice-studio-voices.json (on its own: this folder's user-data/).
    @Override public Response list() {
        synchronized (Store.LOCK) { return Response.ok(Util.obj(Keys.VOICES, new ArrayList<>(VoicePresetDao.list()), "ready", ReadyTunings.all())); }   // (2027-01-02) and the ready-made ones
    }

    @Override public Response remove(String id) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(VoicePresetDao.list());
            Map<String, Object> gone = all.stream().filter(v -> Util.str(v, Keys.ID).equals(id)).findFirst().orElse(null);
            if (gone == null) return Response.err(404, "There's no voice " + id + ".");
            all.remove(gone);
            VoicePresetDao.write(all);
            Bin.put("voice-preset", Util.str(gone, Keys.NAME), List.of(), Util.obj(Keys.VOICE, gone));   // (code review 2026-12-08 #7) to Recently deleted
            return Response.ok(Util.obj(Keys.VOICES, all));
        }
    }

    @Override public Response save(Map<String, Object> b) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(VoicePresetDao.list());
            String fields = VoicePresetValidator.fieldsError(b);
            if (fields != null) return Response.err(400, fields);
            String id = Util.str(b, Keys.ID);
            Map<String, Object> was = id.isEmpty() ? null : all.stream().filter(v -> Util.str(v, Keys.ID).equals(id)).findFirst().orElse(null);
            if (!id.isEmpty() && was == null) return Response.err(404, "There's no voice " + id + ".");
            String name = b.containsKey(Keys.NAME) ? Util.str(b, Keys.NAME).strip() : Util.str(was, Keys.NAME);
            String badName = VoicePresetValidator.nameError(name);
            if (badName != null) return Response.err(400, badName);
            if (all.stream().anyMatch(v -> v != was && Util.str(v, Keys.NAME).equalsIgnoreCase(name))) return Response.err(409, "You already have a voice tuning called “" + name + "”.");
            Map<String, Object> clean = b.containsKey(Keys.CLEAN) ? Util.map(b.get(Keys.CLEAN)) : Util.map(was == null ? null : was.get(Keys.CLEAN)),
                    voice = b.containsKey(Keys.VOICE) ? Util.map(b.get(Keys.VOICE)) : Util.map(was == null ? null : was.get(Keys.VOICE));
            String bad = VoicePresetValidator.settingsError(clean, voice);
            if (bad != null) return Response.err(400, bad);
            String full = was == null ? VoicePresetValidator.roomError(all.size()) : null;
            if (full != null) return Response.err(400, full);
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            v.put(Keys.ID, was == null ? Util.newId("vv") : id);
            v.put(Keys.NAME, name);
            v.put(Keys.DESCRIPTION, b.containsKey(Keys.DESCRIPTION) ? Util.str(b, Keys.DESCRIPTION).strip() : was == null ? "" : Util.str(was, Keys.DESCRIPTION));   // (2026-12-31) its card in Catalog → Audio → Voice tuning
            v.put(Keys.TAGS, b.containsKey(Keys.TAGS) ? MediaDetails.tags(b.get(Keys.TAGS)) : Util.list(was == null ? null : was.get(Keys.TAGS)));
            v.put(Keys.CLEAN, new java.util.LinkedHashMap<>(clean));
            v.put(Keys.VOICE, new java.util.LinkedHashMap<>(voice));
            if (was == null) all.add(v); else all.set(all.indexOf(was), v);
            VoicePresetDao.write(all);
            return Response.ok(Util.obj(Keys.VOICE, v, Keys.VOICES, all));
        }
    }
}
