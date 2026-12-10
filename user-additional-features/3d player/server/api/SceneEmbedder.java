package pixelstudios.addons.player3d.api;

import java.io.IOException;

/** What puts the player inside a scene about to be rendered. */
public interface SceneEmbedder {
    /** The page with its 3D characters' models, the runtime and three.js inside it; as it is when it has none. */
    String expand(String html) throws IOException;
}
