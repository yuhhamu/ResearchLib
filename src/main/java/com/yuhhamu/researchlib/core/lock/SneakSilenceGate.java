package com.yuhhamu.researchlib.core.lock;

import net.minecraft.server.level.ServerPlayer;

/** §90: the "is a vibration listener judging right now" flag shared by the two warden-evasion mixins. */
public final class SneakSilenceGate {

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private SneakSilenceGate() {
    }

    public static void enter() {
        DEPTH.get()[0]++;
    }

    public static void exit() {
        int[] depth = DEPTH.get();
        if (depth[0] > 0) {
            depth[0]--;
        }
    }

    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /** No action-bar message: this runs for every step event near a sensor. */
    public static boolean locked(ServerPlayer player) {
        return VanillaActionLocks.lockedFor(player.serverLevel(), player.getUUID(), VanillaActionLocks.SNEAK_SILENT);
    }
}
