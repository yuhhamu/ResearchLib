package com.yuhhamu.researchlib.core.compat.extendedae;

import java.lang.reflect.Field;

/**
 * The block entity behind an ExtendedAE worker thread. Read by reflection because the field's
 * declared type differs between ExtendedAE versions (1.1.x and 1.4.x).
 */
public final class ExtendedAEHosts {

    public static Object hostOf(Object thread) {
        for (Class<?> type = thread.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("host");
                field.setAccessible(true);
                return field.get(thread);
            } catch (NoSuchFieldException ignored) {
                // declared further up
            } catch (IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }

    private ExtendedAEHosts() {
    }
}
