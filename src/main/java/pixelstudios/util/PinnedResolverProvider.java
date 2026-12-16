package pixelstudios.util;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** (review 2026-12-15, DNS rebinding) Java's name lookups, with a short list of pinned names: a name a downloaded file's
 *  address was checked for (Net.fileAddress) answers the very addresses that were checked until its pin runs out, so a
 *  name server can't answer a public address to the check and this Mac or a private network to the download. Every
 *  other name goes to Java's own lookup. Java finds this class through build/classes/META-INF/services, which run.sh
 *  writes. */
public final class PinnedResolverProvider extends InetAddressResolverProvider {
    private record Pin(List<InetAddress> addresses, long until) {}

    private static final Map<String, Pin> PINS = new ConcurrentHashMap<>();
    private static volatile boolean active, warned;
    private static volatile InetAddressResolver builtin;

    /** Whether Java uses this class for its lookups (false when the classes were built without run.sh's services file). */
    public static boolean active() { return active; }

    /** From now until for has passed, a lookup of host answers these addresses. */
    static void pin(String host, InetAddress[] addresses, Duration forHow) {
        if (host == null || host.isEmpty() || addresses.length == 0) return;
        long now = System.nanoTime();
        PINS.values().removeIf(p -> p.until - now < 0);
        PINS.put(host.toLowerCase(Locale.ROOT), new Pin(List.of(addresses), now + forHow.toNanos()));
    }

    /** The name's addresses as the name server gives them now (not Java's cache, nor a pin of ours), for checking. */
    static InetAddress[] fresh(String host) throws UnknownHostException {
        InetAddress[] lit = literal(host);
        if (lit != null) return lit;
        InetAddress.getAllByName("localhost");   // Java picks its resolver at the first lookup of a name: make sure it has
        InetAddressResolver b = builtin;
        if (b == null) {
            if (!warned) { warned = true; System.err.println("Downloads: built without run.sh's META-INF/services, so a checked name isn't pinned for the download."); }
            return InetAddress.getAllByName(host);
        }
        InetAddress[] all = b.lookupByName(host, InetAddressResolver.LookupPolicy.of(InetAddressResolver.LookupPolicy.IPV4 | InetAddressResolver.LookupPolicy.IPV6)).toArray(InetAddress[]::new);
        if (all.length == 0) throw new UnknownHostException(host);
        return all;
    }

    /** An address written as numbers (no lookup), or null. */
    private static InetAddress[] literal(String host) throws UnknownHostException {
        String h = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        boolean v4 = h.matches("[0-9.]+"), v6 = h.indexOf(':') >= 0;
        return v4 || v6 ? new InetAddress[] {InetAddress.getByName(h)} : null;
    }

    /** The addresses a name is pinned to now, or null (for the tests). */
    static List<InetAddress> pinned(String host) {
        Pin p = PINS.get(host.toLowerCase(Locale.ROOT));
        return p == null || p.until - System.nanoTime() < 0 ? null : p.addresses;
    }

    @Override public InetAddressResolver get(Configuration configuration) {
        InetAddressResolver builtin = configuration.builtinResolver();
        PinnedResolverProvider.builtin = builtin;
        active = true;
        return new InetAddressResolver() {
            @Override public Stream<InetAddress> lookupByName(String host, LookupPolicy policy) throws UnknownHostException {
                Pin p = host == null ? null : PINS.get(host.toLowerCase(Locale.ROOT));
                if (p == null || p.until - System.nanoTime() < 0) return builtin.lookupByName(host, policy);
                int c = policy.characteristics();
                boolean v4 = (c & LookupPolicy.IPV4) != 0, v6 = (c & LookupPolicy.IPV6) != 0;
                List<InetAddress> out = p.addresses.stream().filter(a -> a instanceof Inet4Address ? v4 : v6).toList();
                if (out.isEmpty()) throw new UnknownHostException(host);
                if ((c & LookupPolicy.IPV4_FIRST) != 0) out = out.stream().sorted(Comparator.comparingInt(a -> a instanceof Inet4Address ? 0 : 1)).toList();
                else if ((c & LookupPolicy.IPV6_FIRST) != 0) out = out.stream().sorted(Comparator.comparingInt(a -> a instanceof Inet4Address ? 1 : 0)).toList();
                return out.stream();
            }

            @Override public String lookupByAddress(byte[] addr) throws UnknownHostException {
                return builtin.lookupByAddress(Arrays.copyOf(addr, addr.length));
            }
        };
    }

    @Override public String name() { return "pixel-studios-pinned"; }
}
