package pixelstudios.instructions.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only instructions uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class InstructionKeys {
    private InstructionKeys() {}

    public static final String ENABLED_TEXT = "enabled_text", HEADERS = "headers", OWNER_FILE = "owner_file", TOPICS = "topics";
}
