package pixelstudios.addons.player3d.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the 3D player uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class Player3dKeys {
    private Player3dKeys() {}

    public static final String CHARACTER_SPEC = "character_spec", DEF = "def", MAP = "map", MODEL_META = "model_meta", RENAME = "rename", SCENE3D = "scene3d";

    /** The folder of the 3D models, inside the studio's pictures folder (the add-ons it holds put their previews there). */
    public static final String MODELS_FOLDER = "models";
}
