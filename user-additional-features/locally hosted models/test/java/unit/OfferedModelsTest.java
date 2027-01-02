package addontests.localmodels.unit;

import pixelstudios.addons.localmodels.service.HostNotes;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-02, the owner: "messages that name a model, such as 'add one (goonj, Kokoro...)', take the names from the
 *  models really offered for that job"): the names come from the hosts in user-accessible-models/, by role, each once, and no
 *  message names a model in its own words. */
public final class OfferedModelsTest {
    private OfferedModelsTest() {}

    public static void run() {
        Path root = TestEnvironment.ROOT;
        Map<String, List<String>> by = HostNotes.offered(root.resolve("user-additional-features/locally hosted models/user-accessible-models"));
        eq(by.get("voice"), List.of("goonj", "IndexTTS", "Indic-Mio", "Kokoro", "Qwen3-TTS"), "the voice models that come with the app");
        eq(by.get("timing"), List.of("whisper.cpp"), "the word-timing models that come with the app");
        check(HostNotes.offered(root.resolve("no such folder")).isEmpty(), "a missing folder offers no model");
        for (String f : List.of("src/main/java/pixelstudios/voices/VoiceMaker.java", "src/main/java/pixelstudios/voices/VoiceMore.java", "static/js/videos/music.js")) {
            String t = Text.read(root.resolve(f));
            check(!t.contains("(goonj, Kokoro") && !t.contains("add one (Whisper)"), f + " names models in its own words: take them from Models.offered / offeredModels");
        }
    }
}
