package pixelstudios.store.dao;

import java.nio.file.Path;
import pixelstudios.store.Layout;

/** The waiting lines of work, one per connection (2026-12-29): {@code user-data/work/queues/<queue>/}, a small file per
 *  job ({@code <job>.json}) and the line's own {@code queue.json} (paused or not, how long its jobs took). */
public final class QueueDao {
    private QueueDao() {}

    /** All the lines. */
    public static Path dir() { return Layout.dir("queues"); }
    /** One line's folder (its id is a file name the queues made safe). */
    public static Path queue(String id) { return dir().resolve(id); }
    /** One job's file in a line. */
    public static Path job(String queue, String id) { return queue(queue).resolve(id + ".json"); }
    /** A line's own settings. */
    public static Path state(String queue) { return queue(queue).resolve("queue.json"); }
}
