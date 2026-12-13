package com.yuhhamu.researchlib.core.compat.thermal;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

public final class ThermalRecipeIds {

    private static final Map<Object, ResourceLocation> IDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Deque<Optional<ResourceLocation>>> CURRENT = ThreadLocal.withInitial(ArrayDeque::new);

    public static void begin(@Nullable ResourceLocation id) {
        CURRENT.get().push(Optional.ofNullable(id));
    }

    public static void end() {
        Deque<Optional<ResourceLocation>> stack = CURRENT.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
    }

    public static void bindCurrent(Object machineRecipe) {
        Optional<ResourceLocation> id = CURRENT.get().peek();
        if (id != null && id.isPresent()) {
            IDS.put(machineRecipe, id.get());
        }
    }

    public static void bind(Object machineRecipe, @Nullable ResourceLocation id) {
        if (id != null) {
            IDS.put(machineRecipe, id);
        }
    }

    public static boolean isLockedNow(@Nullable Object machineRecipe) {
        if (machineRecipe == null) {
            return false;
        }
        ResourceLocation id = IDS.get(machineRecipe);
        return id != null && GenericCraftGate.isLockedNow(id);
    }

    private ThermalRecipeIds() {
    }
}
