package com.yuhhamu.researchlib.core.compat.pneumaticcraft;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class PncRecipes {

    private static final Map<ResourceLocation, List<ResourceLocation>> CHAIN_PARTS = new ConcurrentHashMap<>();

    public static void register() {
        GenericCraftGate.registerOwnerResolver(entity -> entity instanceof DroneEntity drone
                ? Optional.ofNullable(drone.getOwnerUUID())
                : Optional.empty());
    }

    public static void recordChain(ResourceLocation chainId, ResourceLocation drillId, ResourceLocation laserId) {
        CHAIN_PARTS.put(chainId, List.of(drillId, laserId));
    }

    public static boolean isLockedNow(ResourceLocation id) {
        if (GenericCraftGate.isLockedUnmatched(id)) {
            return true;
        }
        List<ResourceLocation> parts = CHAIN_PARTS.get(id);
        if (parts != null) {
            for (ResourceLocation part : parts) {
                if (GenericCraftGate.isLockedUnmatched(part)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static <T> Map<ResourceLocation, T> unlockedOnly(Map<ResourceLocation, T> all) {
        if (all == null || all.isEmpty() || !GenericCraftGate.hasContext()) {
            return all;
        }
        Map<ResourceLocation, T> out = null;
        for (Map.Entry<ResourceLocation, T> entry : all.entrySet()) {
            if (isLockedNow(entry.getKey())) {
                if (out == null) {
                    out = new LinkedHashMap<>();
                    for (Map.Entry<ResourceLocation, T> before : all.entrySet()) {
                        if (before.getKey().equals(entry.getKey())) {
                            break;
                        }
                        out.put(before.getKey(), before.getValue());
                    }
                }
                GenericCraftGate.noteHidden();
            } else if (out != null) {
                out.put(entry.getKey(), entry.getValue());
            }
        }
        return out == null ? all : out;
    }

    private PncRecipes() {
    }
}
