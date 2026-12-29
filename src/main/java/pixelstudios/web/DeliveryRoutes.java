package pixelstudios.web;

import pixelstudios.catalog.api.DeliveryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.voices.api.DeliverySampler;
import java.util.List;

/** Catalog → Audio → Dialogue delivery: the routes. */
public final class DeliveryRoutes {
    private DeliveryRoutes() {}

    private static DeliveryService service;
    private static DeliverySampler sampler;

    /** app.Main calls this before anything runs. */
    public static void use(DeliveryService service, DeliverySampler sampler) { DeliveryRoutes.service = service; DeliveryRoutes.sampler = sampler; }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("deliveries")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && p.get(1).equals("sample") && q.method().equals("POST")) return sampler.speak(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
