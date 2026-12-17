package pixelstudios.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Something made the first time it is asked for, then kept (2026-12-17). Safe from any thread: it is made once.
 *
 * <p>{@link #of} gives the value through {@link #get()}; {@link #proxy} gives an object of an interface that makes the
 * real one at its first call, so a route can be handed its service at start without the service (and every class it
 * uses) being loaded until a request needs it.
 */
public final class Lazy<T> implements Supplier<T> {
    private final Supplier<? extends T> maker;
    private volatile T value;

    private Lazy(Supplier<? extends T> maker) { this.maker = Objects.requireNonNull(maker); }

    /** A value made by {@code maker} the first time {@link #get()} is called. */
    public static <T> Lazy<T> of(Supplier<? extends T> maker) { return new Lazy<>(maker); }

    /** The value, made now if this is the first call. A maker that throws leaves nothing kept, so the next call tries again. */
    @Override public T get() {
        T v = value;
        if (v != null) return v;
        synchronized (this) {
            if (value == null) value = Objects.requireNonNull(maker.get(), "a lazy value can't be null");
            return value;
        }
    }

    /** Whether the value has been made yet. */
    public boolean made() { return value != null; }

    /** An object of {@code type} (an interface) that makes the real one with {@code maker} at its first call and passes
     *  every call on to it. A failure inside the real object reaches the caller as it was thrown. */
    public static <T> T proxy(Class<T> type, Supplier<? extends T> maker) {
        if (!type.isInterface()) throw new IllegalArgumentException(type.getName() + " is not an interface");
        Lazy<T> real = of(maker);
        Object p = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(self, method, args, type, real);
            try {
                return method.invoke(real.get(), args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
        return type.cast(p);
    }

    private static Object objectMethod(Object self, Method method, Object[] args, Class<?> type, Lazy<?> real) {
        return switch (method.getName()) {
            case "equals" -> self == args[0];
            case "hashCode" -> System.identityHashCode(self);
            default -> "Lazy " + type.getSimpleName() + (real.made() ? " (made)" : " (not made yet)");
        };
    }
}
