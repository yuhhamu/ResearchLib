package com.yuhhamu.researchlib.core.compat.opac;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import com.yuhhamu.researchlib.core.lock.ResearchActionIndex;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.unlock.ClaimBonusEffect;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.UUID;

/**
 * Research state as Open Parties and Claims needs it: by claim owner UUID, online or not. No OPAC
 * types here, so the limit mixin can use it whether or not the action listener could be registered.
 */
public final class OpacClaimLimits {

    public static final ResourceLocation CLAIM = new ResourceLocation("openpartiesandclaims", "claim");
    public static final ResourceLocation FORCELOAD = new ResourceLocation("openpartiesandclaims", "forceload");

    /** OPAC's pseudo owners of server claims and expired claims; they are not players. */
    private static final UUID SERVER_CLAIMS = new UUID(0L, 0L);
    private static final UUID EXPIRED_CLAIMS = new UUID(0L, 1L);

    /** Set once OPAC accepted the action listener. */
    static volatile boolean listenerRegistered;

    public static int claimLimit(UUID owner, int original) {
        return limit(owner, original, false);
    }

    public static int forceloadLimit(UUID owner, int original) {
        return limit(owner, original, true);
    }

    /** True while {@code action} is locked for this claim owner. */
    static boolean isLocked(ServerLevel overworld, UUID owner, ResourceLocation action) {
        if (!isPlayer(owner) || !ResearchLibServerConfig.enableActionLock() || !ResearchActionIndex.isActionGated(action)) {
            return false;
        }
        return ActionLockSupport.isActionLocked(overworld, scopeOf(owner), action);
    }

    static UUID scopeOf(UUID owner) {
        return ResearchScopeResolver.get().resolveScopeKeyForPlayer(owner);
    }

    private static boolean isPlayer(UUID owner) {
        return owner != null && !SERVER_CLAIMS.equals(owner) && !EXPIRED_CLAIMS.equals(owner);
    }

    private static int limit(UUID owner, int original, boolean forceload) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        // OPAC loads claims at ServerAboutToStart, before any level exists: research cannot be read
        // then, and no forceload ticket can be enabled then either.
        ServerLevel overworld = server == null ? null : server.overworld();
        if (overworld == null || original == Integer.MAX_VALUE || !isPlayer(owner)) {
            return original;
        }
        // Without the listener (an OPAC version with a different API) a locked owner gets no capacity.
        if (!listenerRegistered && isLocked(overworld, owner, forceload ? FORCELOAD : CLAIM)) {
            return 0;
        }
        ClaimBonusEffect.Totals bonus = ClaimBonusEffect.totalFor(overworld, scopeOf(owner));
        long add = forceload ? bonus.forceloads() : bonus.claims();
        return add == 0 ? original : (int) Math.max(0L, Math.min(Integer.MAX_VALUE, original + add));
    }

    private OpacClaimLimits() {
    }
}
