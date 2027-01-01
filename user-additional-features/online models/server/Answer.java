package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.net.ssl.SSLSession;

/** An online model's answer in the shape the studio reads from any model: what it made (a WAV, a PNG, JSON), or {error: why} with its status. */
record Answer(int statusCode, byte[] body, String error, String type) implements HttpResponse<byte[]> {
    static Answer sound(byte[] wav) { return new Answer(200, wav, "", "audio/wav"); }

    static Answer made(byte[] data, String type) { return new Answer(200, data, "", type); }

    static Answer json(Object value) { return made(Json.write(value).getBytes(StandardCharsets.UTF_8), "application/json"); }

    /** Refused for a limit (2027-01-01): which one ("day" or "minute") and how long the service said to wait (s, 0 when it didn't). */
    static Answer limited(String why, String limit, double retryS) { return new Answer(429, Json.write(Util.obj(Keys.ERROR, why, "limit", limit, "retry_s", retryS)).getBytes(StandardCharsets.UTF_8), why, "application/json"); }

    static Answer no(int status, String why) { return new Answer(status, Json.write(Util.obj(Keys.ERROR, why)).getBytes(StandardCharsets.UTF_8), why, "application/json"); }

    @Override public HttpHeaders headers() { return HttpHeaders.of(Map.of("Content-Type", List.of(type)), (a, b) -> true); }
    @Override public HttpRequest request() { return null; }
    @Override public Optional<HttpResponse<byte[]>> previousResponse() { return Optional.empty(); }
    @Override public Optional<SSLSession> sslSession() { return Optional.empty(); }
    @Override public URI uri() { return null; }
    @Override public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
}
