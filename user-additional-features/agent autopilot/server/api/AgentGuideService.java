package pixelstudios.addons.autopilot.api;

import java.io.IOException;
import java.util.Map;

/** The guide for AI agents. */
public interface AgentGuideService {
    /** The agent files joined into one text: {name, files, text, updated}. */
    Map<String, Object> text() throws IOException;
}
