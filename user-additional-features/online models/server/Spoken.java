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

/** An online model's answer in the shape the studio reads from any model: a WAV, or {error: why} with its status. */
record Spoken(int statusCode, byte[] body, String error) implements HttpResponse<byte[]> {
    static Spoken sound(byte[] wav) { return new Spoken(200, wav, ""); }

    static Spoken no(int status, String why) { return new Spoken(status, Json.write(Util.obj(Keys.ERROR, why)).getBytes(StandardCharsets.UTF_8), why); }

    @Override public HttpHeaders headers() { return HttpHeaders.of(Map.of("Content-Type", List.of(statusCode == 200 ? "audio/wav" : "application/json")), (a, b) -> true); }
    @Override public HttpRequest request() { return null; }
    @Override public Optional<HttpResponse<byte[]>> previousResponse() { return Optional.empty(); }
    @Override public Optional<SSLSession> sslSession() { return Optional.empty(); }
    @Override public URI uri() { return null; }
    @Override public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
}
