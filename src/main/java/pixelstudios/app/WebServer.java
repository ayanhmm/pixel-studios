package pixelstudios.app;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import pixelstudios.config.Config;
import pixelstudios.web.HttpDoor;

/** The local web server on 127.0.0.1 (2026-12-17, out of {@code Main}). */
final class WebServer {
    private WebServer() {}

    static HttpServer start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", Config.port()), 0);
        // (code review 2026-12-08 #44) Requests that change something (POST and the rest) can wait a long time (a build
        // with wait=1, a scene rendering, a voice or score waiting its turn on a model, the folder window): they run on
        // their own pool, which grows as needed, so the 16 threads for reading (the page's state, files) are never all
        // taken, and Save or Cancel always gets a thread. The answers are the same.
        ExecutorService changes = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "request"); t.setDaemon(true); return t; });
        server.createContext("/", ex -> {
            String m = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            if (m.equals("GET") || m.equals("HEAD")) HttpDoor.handle(ex); else changes.execute(() -> HttpDoor.handle(ex));
        });
        server.setExecutor(Executors.newFixedThreadPool(16, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        return server;
    }
}
