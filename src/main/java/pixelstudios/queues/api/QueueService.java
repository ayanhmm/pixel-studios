package pixelstudios.queues.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The waiting lines of work, one per connection (2026-12-29). Called outside the lock. */
public interface QueueService {
    /** Puts a job in its line (its fields: QueueKeys, and its kind's own). One with the same id already waiting is left as
     *  it is ({already: true}); a failed one is put back in line. queueName names the line, the first time. */
    Response add(Map<String, Object> job, String queueName);

    /** Every line with its jobs, and the failed jobs: GET /api/queues. */
    Response list();

    /** Pauses or resumes a line (kept across a restart). */
    Response pause(String queue, boolean paused);

    /** One job: "front" (first in its line), "skip" (taken out of it), "retry" (a failed one back in line). */
    Response act(String job, String what);

    /** The job with this id, as the listing shows it, or null when none waits or failed. */
    Map<String, Object> job(String id);
}
