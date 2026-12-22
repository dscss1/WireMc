package ua.dscss2.wiremc.annotation;

import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.handler.PacketHandler;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDefinition;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/** Builds a validated registration plan without modifying a network. */
public final class AnnotatedHandlers {
    private AnnotatedHandlers() {}

    public record Binding<C, T extends Packet>(PacketDefinition<T> definition, PacketHandler<C, T> handler) {}
    private record Signature(String name, List<Class<?>> parameters) {}

    public static <C> List<Binding<C, ?>> scan(Object... targets) {
        Objects.requireNonNull(targets);
        List<Binding<C, ?>> bindings = new ArrayList<>();
        Set<Class<? extends Packet>> handled = new HashSet<>();
        for (Object target : targets) {
            Objects.requireNonNull(target, "Handler instance must not be null");
            int before = bindings.size();
            Set<Signature> overridden = new HashSet<>();
            for (Class<?> type = target.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
                Method[] methods = type.getDeclaredMethods();
                Arrays.sort(methods, Comparator.comparing(Method::toGenericString));
                for (Method method : methods) {
                    if (method.isSynthetic() || method.isBridge()) continue;
                    Signature signature = new Signature(method.getName(), List.of(method.getParameterTypes()));
                    if (!Modifier.isPrivate(method.getModifiers()) && !overridden.add(signature)) continue;
                    if (!method.isAnnotationPresent(WireHandler.class)) continue;
                    Class<? extends Packet> packet = validate(method);
                    if (!handled.add(packet)) {
                        throw new IllegalArgumentException("Multiple @WireHandler methods for " + packet.getName());
                    }
                    bindings.add(bind(target, method, packet));
                }
            }
            if (bindings.size() == before) {
                throw new IllegalArgumentException("No @WireHandler methods found on " + target.getClass().getName());
            }
        }
        return List.copyOf(bindings);
    }

    private static Class<? extends Packet> validate(Method method) {
        Class<?>[] params = method.getParameterTypes();
        boolean signature = params.length == 1 || (params.length == 2 && params[0] == PacketContext.class);
        if (Modifier.isStatic(method.getModifiers()) || Modifier.isAbstract(method.getModifiers())
                || method.getReturnType() != void.class || !signature
                || !Packet.class.isAssignableFrom(params[params.length - 1])) {
            throw new IllegalArgumentException("@WireHandler must be an instance void method taking a packet or (PacketContext, packet): " + method);
        }
        if (!method.trySetAccessible()) {
            throw new IllegalArgumentException("Cannot access @WireHandler method: " + method);
        }
        return params[params.length - 1].asSubclass(Packet.class);
    }

    private static <C, T extends Packet> Binding<C, T> bind(Object target, Method method, Class<T> packetType) {
        var definition = AnnotatedPackets.describe(packetType);
        PacketHandler<C, T> handler = (context, packet) -> {
            try {
                if (method.getParameterCount() == 1) method.invoke(target, packet);
                else method.invoke(target, context, packet);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Cannot invoke @WireHandler method: " + method, e);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error error) throw error;
                throw new IllegalStateException("@WireHandler method failed: " + method, cause);
            }
        };
        return new Binding<>(definition, handler);
    }
}
