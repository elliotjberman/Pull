// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.testing;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;

/** Shared inert proxies; tests supply their own observations and mutation handling. */
public final class TestProxies
{
    private TestProxies () { }

    public static <T> T proxy (final Class<T> type, final InvocationHandler handler)
    {
        return type.cast (Proxy.newProxyInstance (type.getClassLoader (), new Class<?> [] { type }, handler));
    }

    /** Native API proxy: subscription plumbing is inert; each fake handles its own host contract. */
    public static <T> T nativeProxy (final Class<T> type, final java.util.function.BiFunction<String, Object[], Object> invocation)
    {
        return proxy (type, (instance, method, args) -> {
            if (method.isAnnotationPresent (Deprecated.class)) throw new AssertionError ("deprecated API call: " + method);
            return switch (method.getName ())
            {
                case "markInterested", "subscribe", "unsubscribe" -> null;
                case "isSubscribed" -> true;
                case "toString" -> type.getSimpleName ();
                case "hashCode" -> System.identityHashCode (instance);
                case "equals" -> instance == args[0];
                default -> invocation.apply (method.getName (), args);
            };
        });
    }

    public static <T> T relaxedProxy (final Class<T> type)
    {
        return proxy (type, (proxy, method, arguments) -> relaxedValue (returnType (type, method)));
    }

    /**
     * The return type as the proxied interface declares it. A bank's {@code getItemAt} is erased
     * to its bound, so a track bank would otherwise hand out items that are not tracks.
     */
    private static Class<?> returnType (final Class<?> proxied, final Method method)
    {
        if (method.getGenericReturnType () instanceof final TypeVariable<?> variable && variable.getGenericDeclaration () instanceof final Class<?> declaring &&
            binding (proxied, declaring, variable) instanceof final Class<?> bound)
            return bound;
        return method.getReturnType ();
    }

    private static Type binding (final Type from, final Class<?> declaring, final TypeVariable<?> variable)
    {
        final Class<?> raw = from instanceof final ParameterizedType parameterized ? (Class<?>) parameterized.getRawType () : (Class<?>) from;
        if (raw == declaring)
            return argument (from, raw, variable);
        for (final Type parent: raw.getGenericInterfaces ())
        {
            final Type found = binding (parent, declaring, variable);
            if (found != null)
                return found instanceof final TypeVariable<?> outer ? argument (from, raw, outer) : found;
        }
        return null;
    }

    private static Type argument (final Type from, final Class<?> raw, final TypeVariable<?> variable)
    {
        final TypeVariable<?> [] parameters = raw.getTypeParameters ();
        for (int index = 0; index < parameters.length; index++)
            if (parameters[index].equals (variable) && from instanceof final ParameterizedType parameterized)
                return parameterized.getActualTypeArguments ()[index];
        return variable;
    }

    public static Object relaxedValue (final Class<?> type)
    {
        if (type.isInterface ())
            return relaxedProxy (type);
        return defaultValue (type);
    }

    /** Inert recursive values with empty strings; unlike relaxedValue, nested strings are non-null. */
    public static Object empty (final Class<?> type)
    {
        if (type == String.class) return "";
        return type.isInterface () ? proxy (type, (p, method, args) -> empty (method.getReturnType ())) : defaultValue (type);
    }

    public static Object defaultValue (final Class<?> type)
    {
        if (!type.isPrimitive () || void.class.equals (type))
            return null;
        if (boolean.class.equals (type))
            return Boolean.FALSE;
        if (char.class.equals (type))
            return Character.valueOf ('\0');
        if (byte.class.equals (type))
            return Byte.valueOf ((byte) 0);
        if (short.class.equals (type))
            return Short.valueOf ((short) 0);
        if (int.class.equals (type))
            return Integer.valueOf (0);
        if (long.class.equals (type))
            return Long.valueOf (0L);
        if (float.class.equals (type))
            return Float.valueOf (0.0F);
        return Double.valueOf (0.0);
    }
}
