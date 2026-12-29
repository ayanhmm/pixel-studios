package pixelstudios.queues;

import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueService;
import pixelstudios.queues.api.QueueWork;
import java.util.Map;

/** The waiting lines, as the routes and the other features ask for them (2026-12-29). */
public final class QueueServiceImpl implements QueueService {
    /** A kind of work done from the lines (app wires each feature's own). */
    public static void register(QueueWork w) { QueueRunner.register(w); QueueRunner.wake(); }

    /** Starts working the lines, once the data is in. */
    public static void start() { QueueRunner.start(); }

    @Override public Response add(Map<String, Object> job, String queueName) { return Queues.add(job, queueName == null ? "" : queueName); }
    @Override public Response list() { return Response.ok(Queues.listing()); }
    @Override public Response pause(String queue, boolean paused) { return Queues.pause(queue, paused); }
    @Override public Response act(String job, String what) { return Queues.act(job, what); }
    @Override public Map<String, Object> job(String id) { synchronized (Queues.FILES) { return Queues.find(id); } }
}
