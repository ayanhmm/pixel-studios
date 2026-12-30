package testsupport.helpers;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * Opens a page in headless Chrome and waits, on the ordinary clock, until something on it has text.
 * (2026-12-26) It replaces Chrome's own --virtual-time-budget with --dump-dom: that made-up clock stopped for good in
 * some runs on a busy computer, so the page checks never ended though nothing was wrong.
 */
public final class ChromePage {
    private ChromePage() {}

    /** The text of the element this selector finds, once it has some; an error after this many seconds. */
    public static String textOf(String url, String selector, int seconds) {
        Path profile = TempDirs.make("pixelstudios-chrome-");
        Process chrome = null;
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        String ask = JsonValue.obj("id", 1, "method", "Runtime.evaluate", "params", JsonValue.obj("returnByValue", true,
                "expression", "document.querySelector(" + JsonValue.of(selector) + ")?.textContent || ''")).toString();
        try (HttpClient http = HttpClient.newHttpClient()) {
            chrome = Programs.builder(TestEnvironment.CHROME, "--headless=new", "--disable-gpu", "--enable-unsafe-swiftshader", "--no-first-run",
                            "--no-default-browser-check", "--remote-debugging-port=0", "--user-data-dir=" + profile, url)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String socket = "";
            while (System.nanoTime() < end) {
                Thread.sleep(250);
                if (!chrome.isAlive()) throw new AssertionError("Chrome closed before the page was done: " + url);
                if (socket.isEmpty()) socket = pageSocket(http, profile.resolve("DevToolsActivePort"));
                if (socket.isEmpty()) continue;
                String text = JsonValue.parse(answer(http, socket, ask)).get("result").get("result").str("value");
                if (!text.isEmpty()) return text;
            }
            String at = JsonValue.parse(answer(http, socket, ask.replace("document.querySelector(" , "window.selftestNow || document.querySelector("))).get("result").get("result").str("value");
            throw new AssertionError("nothing in " + selector + " after " + seconds + " s" + (at.isEmpty() ? "" : ", it was at: " + at) + ": " + url);
        } catch (IOException e) {
            throw new AssertionError("could not open " + url + " in Chrome: " + e);
        } catch (InterruptedException e) {
            throw new AssertionError("interrupted: " + url);
        } finally {
            if (chrome != null) Programs.kill(chrome);
            TempDirs.remove(profile);
        }
    }

    /** The address to talk to the open page, or "" while Chrome is still starting. */
    private static String pageSocket(HttpClient http, Path portFile) throws InterruptedException {
        try {
            String port = Files.readString(portFile).lines().findFirst().orElse("");
            String list = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/list")).build(), HttpResponse.BodyHandlers.ofString()).body();
            for (JsonValue page : JsonValue.parse(list).filter(x -> x.str("type").equals("page") && x.str("url").startsWith("http://127.0.0.1:")))
                return page.str("webSocketDebuggerUrl");
        } catch (IOException | IllegalArgumentException stillStarting) {
            return "";
        }
        return "";
    }

    /** One question to the page and its answer. */
    private static String answer(HttpClient http, String socket, String ask) {
        CompletableFuture<String> whole = new CompletableFuture<>();
        WebSocket ws = http.newWebSocketBuilder().buildAsync(URI.create(socket), new WebSocket.Listener() {
            private final StringBuilder parts = new StringBuilder();
            @Override public CompletionStage<?> onText(WebSocket w, CharSequence part, boolean last) {
                parts.append(part);
                if (last) whole.complete(parts.toString());
                w.request(1);
                return null;
            }
            @Override public void onError(WebSocket w, Throwable e) { whole.completeExceptionally(e); }
        }).orTimeout(10, TimeUnit.SECONDS).join();
        try {
            ws.sendText(ask, true);
            return whole.orTimeout(30, TimeUnit.SECONDS).join();
        } finally {
            ws.abort();
        }
    }
}
