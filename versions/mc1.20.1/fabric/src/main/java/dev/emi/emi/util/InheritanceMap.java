package dev.emi.emi.util;

import java.util.HashMap;
import java.util.Map;

public class InheritanceMap<T> {
    public Map<Class<?>, T> map = new HashMap<>();
    public Class<?> getKey(Class<?> clazz) {
        Class<?> c = clazz;
        while (c != null) {
            if (map.containsKey(c)) return c;
            c = c.getSuperclass();
        }
        return null;
    }
}
