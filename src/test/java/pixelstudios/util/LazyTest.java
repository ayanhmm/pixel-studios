package pixelstudios.util;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: lazy values and lazy services (2026-12-17). Made at the first call, once; a maker that fails is tried
 *  again; a service's own failure reaches the caller as it was thrown. */
public final class LazyTest {
    private LazyTest() {}

    /** A small service, as the routes take them. */
    interface Greeter { String greet(String name) throws java.io.IOException; }

    public static void run() throws Exception {
        AtomicInteger made = new AtomicInteger();
        Lazy<String> value = Lazy.of(() -> { made.incrementAndGet(); return "ready"; });
        check(!value.made(), "nothing made before the first call");
        eq(value.get(), "ready");
        eq(value.get(), "ready");
        eq(made.get(), 1, "made once");
        check(value.made());

        AtomicInteger tries = new AtomicInteger();
        Lazy<String> flaky = Lazy.of(() -> { if (tries.incrementAndGet() == 1) throw new IllegalStateException("not yet"); return "second time"; });
        try { flaky.get(); check(false, "the first try should fail"); } catch (IllegalStateException expected) { eq(expected.getMessage(), "not yet"); }
        eq(flaky.get(), "second time", "a failed maker is tried again");

        AtomicInteger services = new AtomicInteger();
        Supplier<Greeter> maker = () -> { services.incrementAndGet(); return n -> { if (n.isEmpty()) throw new java.io.IOException("no name"); return "hello " + n; }; };
        Greeter g = Lazy.proxy(Greeter.class, maker);
        eq(services.get(), 0, "the service isn't made when it's handed over");
        check(g.toString().contains("Greeter"), "toString doesn't make it");
        check(g.equals(g) && !g.equals(Lazy.proxy(Greeter.class, maker)), "equals doesn't make it");
        g.hashCode();
        eq(services.get(), 0);
        eq(g.greet("Mira"), "hello Mira");
        eq(g.greet("Sam"), "hello Sam");
        eq(services.get(), 1, "made once, at the first call");
        try { g.greet(""); check(false, "the service's error should reach the caller"); } catch (java.io.IOException expected) { eq(expected.getMessage(), "no name"); }
        try { Lazy.proxy(String.class, () -> "x"); check(false, "only interfaces"); } catch (IllegalArgumentException expected) { }
    }
}
