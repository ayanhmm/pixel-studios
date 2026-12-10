package pixelstudios.ai;

import pixelstudios.util.FileTypes;
import java.nio.file.Path;

/**
 * Accuracy score: how well a picture, sound or video in the Catalog matches what it's meant to show (its name and
 * description), judged by a connection from Connections → Scoring. Kept on the item as {@code accuracy: [{by, by_name,
 * at, score?, output, sent: {title, description}}]}, newest first, at most 10.
 *
 * <ul>
 *   <li>A locally hosted scorer (role score): {@code POST /score} with JSON {kind: image | audio | video, title,
 *       description, text (title and description), file (its path on this Mac), mime} → JSON {score, scale?, details?,
 *       text?}; the studio keeps its whole answer as the output.</li>
 *   <li>A website or open API: the owner runs it in its own page (the page copies the title and description and opens
 *       it) and pastes what it said: {@code {via, output}}; a number in it is kept as the score.</li>
 * </ul>
 * Route: {@code POST /<images|audio|videos>/<id>/score {via, output?}}, outside the lock ({@code ai.service.ScoreServiceImpl}).
 */
public final class Scores {
    private Scores() {}

    public static Double firstNumber(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("-?\\d+(?:\\.\\d+)?").matcher(s);
        return m.find() ? Double.valueOf(m.group()) : null;
    }

    public static String mime(Path f) {
        return switch (FileTypes.ext(f)) {
            case ".png" -> "image/png"; case ".jpg", ".jpeg" -> "image/jpeg"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; case ".svg" -> "image/svg+xml";
            case ".mp3" -> "audio/mpeg"; case ".wav" -> "audio/wav"; case ".m4a", ".aac" -> "audio/mp4"; case ".ogg" -> "audio/ogg"; case ".flac" -> "audio/flac";
            case ".mp4", ".m4v" -> "video/mp4"; case ".mov" -> "video/quicktime"; case ".webm" -> "video/webm";
            default -> "application/octet-stream";
        };
    }
}
