package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.api.VoicePresetService;
import pixelstudios.addons.voicestudio.dao.VoicePresetDao;
import pixelstudios.addons.voicestudio.validation.VoicePresetValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The owner's own named voices. */
public final class VoicePresetServiceImpl implements VoicePresetService {
    // ---- (2026-12-08, owner: "allow user to add/rename custom voices with his own sliding settings") the owner's own
    // voices: named settings of the Voice and Clean tabs, listed with the ready-made ones in the Voice tab's dropdown.
    // Picking one copies its settings onto the take (or a voice card's effects): changing or deleting it later changes
    // nothing already set. Kept in user-data/settings/voice-studio-voices.json (on its own: this folder's user-data/).
    @Override public Resp list() {
        synchronized (Store.LOCK) { return Resp.ok(U.obj(Keys.VOICES, new ArrayList<>(VoicePresetDao.list()))); }
    }

    @Override public Resp remove(String id) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(VoicePresetDao.list());
            Map<String, Object> gone = all.stream().filter(v -> U.str(v, Keys.ID).equals(id)).findFirst().orElse(null);
            if (gone == null) return Resp.err(404, "There's no voice " + id + ".");
            all.remove(gone);
            VoicePresetDao.write(all);
            Bin.put("voice-preset", U.str(gone, Keys.NAME), List.of(), U.obj(Keys.VOICE, gone));   // (code review 2026-12-08 #7) to Recently deleted
            return Resp.ok(U.obj(Keys.VOICES, all));
        }
    }

    @Override public Resp save(Map<String, Object> b) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(VoicePresetDao.list());
            String fields = VoicePresetValidator.fieldsError(b);
            if (fields != null) return Resp.err(400, fields);
            String id = U.str(b, Keys.ID);
            Map<String, Object> was = id.isEmpty() ? null : all.stream().filter(v -> U.str(v, Keys.ID).equals(id)).findFirst().orElse(null);
            if (!id.isEmpty() && was == null) return Resp.err(404, "There's no voice " + id + ".");
            String name = b.containsKey(Keys.NAME) ? U.str(b, Keys.NAME).strip() : U.str(was, Keys.NAME);
            String badName = VoicePresetValidator.nameError(name);
            if (badName != null) return Resp.err(400, badName);
            if (all.stream().anyMatch(v -> v != was && U.str(v, Keys.NAME).equalsIgnoreCase(name))) return Resp.err(409, "You already have a voice called “" + name + "”.");
            Map<String, Object> clean = b.containsKey(Keys.CLEAN) ? U.map(b.get(Keys.CLEAN)) : U.map(was == null ? null : was.get(Keys.CLEAN)),
                    voice = b.containsKey(Keys.VOICE) ? U.map(b.get(Keys.VOICE)) : U.map(was == null ? null : was.get(Keys.VOICE));
            String bad = VoicePresetValidator.settingsError(clean, voice);
            if (bad != null) return Resp.err(400, bad);
            String full = was == null ? VoicePresetValidator.roomError(all.size()) : null;
            if (full != null) return Resp.err(400, full);
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            v.put(Keys.ID, was == null ? "vv-" + U.hex(3) : id);
            v.put(Keys.NAME, name);
            v.put(Keys.CLEAN, new java.util.LinkedHashMap<>(clean));
            v.put(Keys.VOICE, new java.util.LinkedHashMap<>(voice));
            if (was == null) all.add(v); else all.set(all.indexOf(was), v);
            VoicePresetDao.write(all);
            return Resp.ok(U.obj(Keys.VOICE, v, Keys.VOICES, all));
        }
    }
}
