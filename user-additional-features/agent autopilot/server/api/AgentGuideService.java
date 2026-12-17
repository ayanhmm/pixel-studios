package pixelstudios.addons.autopilot.api;

import java.io.IOException;
import java.util.Map;

/** The guide for AI agents. */
public interface AgentGuideService {
    /** The agent files joined into one text: {name, files, text, updated}. */
    Map<String, Object> text() throws IOException;

    /** (2026-12-17) The stages of building a video step by step: {stages: [{id, title, description, route, n}], note}. */
    Map<String, Object> steps();

    /** (2026-12-17) One stage: its rules only, what the video (or project) has so far, and from the scenes on the story so
     *  far: {stage, n, of, title, text, next, state}; null when there's no such stage. */
    Map<String, Object> step(String stage, String video, String project) throws IOException;
}
