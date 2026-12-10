package pixelstudios.addons.filmeditor.api;

import java.nio.file.Path;
import java.util.List;

/** What ffmpeg is given. */
public record RenderJob(List<String> cmd, double total, List<Path> temps) {}
