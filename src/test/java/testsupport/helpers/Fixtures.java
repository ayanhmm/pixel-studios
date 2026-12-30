package testsupport.helpers;

/** Files several groups feed to the studio. */
public final class Fixtures {
    private Fixtures() {}

    /** A drawing with the parts the studio can move (head, eyes, mouth, a leg). */
    public static final String RIGGED = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400"><g id="ps-leg-l" data-pivot="89 252"><rect x="79" y="248" width="20" height="130"/></g><g id="ps-head" data-pivot="100 146"><circle cx="100" cy="92" r="46" fill="url(#skin)"/><g id="ps-eyes"><circle cx="83" cy="95" r="5"/></g><path id="ps-mouth-closed" d="M89 119 Q100 128 111 119"/><g id="ps-mouth-open" style="opacity:0"><ellipse cx="100" cy="121" rx="9" ry="7"/></g></g><defs><linearGradient id="skin"><stop offset="0" stop-color="#e3ad78"/></linearGradient></defs></svg>""";

    /** A stand-in model host (the studio starts its hosts with Python): a voice, a renderer, a scorer, a background remover. */
    public static String standInHost() { return Text.read(TestEnvironment.ROOT.resolve("src/test/resources/stand_in_host.py")); }

    /** A stand-in embedder (role embedder, POST /embed): words that mean the same share a number, so they come out close. */
    /** (2026-12-29) A stand-in voice host that writes down each /speak request in requests.jsonl in its folder. */
    public static String recordingVoiceHost() { return Text.read(TestEnvironment.ROOT.resolve("src/test/resources/recording_voice_host.py")); }

    /** (2026-12-29) A stand-in for an expressive voice host's model.py: its real serve.py and engine.py run around it. */
    public static String standInVoiceModel() { return Text.read(TestEnvironment.ROOT.resolve("src/test/resources/stand_in_voice_model.py")); }

    public static String fakeEmbedder() { return Text.read(TestEnvironment.ROOT.resolve("src/test/resources/fake_embedder.py")); }
}
