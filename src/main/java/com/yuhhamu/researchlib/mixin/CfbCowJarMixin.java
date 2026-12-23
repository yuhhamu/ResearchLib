package com.yuhhamu.researchlib.mixin;

import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.lock.ActionLockSupport;
import com.yuhhamu.researchlib.core.lock.ModActionLock;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Optional;
import java.util.UUID;

/**
 * {@code cookingforblockheads:compress_cow}: a falling anvil on a cow next to a milk jar turns the jar
 * into a cow jar. An anvil has no owner, so the lock is judged by who placed the milk jar. While locked
 * the jar is not found and the anvil just hurts the cow.
 */
@Pseudo
@Mixin(targets = "net.blay09.mods.cookingforblockheads.CowJarHandler", remap = false)
public abstract class CfbCowJarMixin {

    @Unique
    private static final ResourceLocation researchlib$COMPRESS_COW =
            new ResourceLocation("cookingforblockheads", "compress_cow");

    @Shadow(remap = false)
    private static Optional<BlockPos> findMilkJar(Level level, BlockPos pos) {
        throw new AssertionError();
    }

    @Redirect(method = "onLivingDamage", at = @At(value = "INVOKE",
            target = "Lnet/blay09/mods/cookingforblockheads/CowJarHandler;findMilkJar(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Ljava/util/Optional;"))
    private static Optional<BlockPos> researchlib$hideLockedJar(Level level, BlockPos cowPos) {
        Optional<BlockPos> jar = findMilkJar(level, cowPos);
        if (jar.isEmpty() || !(level instanceof ServerLevel serverLevel)
                || !ModActionLock.isLockedFor(serverLevel.getBlockEntity(jar.get()), researchlib$COMPRESS_COW)) {
            return jar;
        }
        researchlib$tellNearby(serverLevel, jar.get());
        return Optional.empty();
    }

    @Unique
    private static void researchlib$tellNearby(ServerLevel level, BlockPos jar) {
        UUID scope = WhoPutItTherePlacerLookup.placerScopeOf(level, jar)
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        Component message = scope == null ? Component.translatable("research_lib.action.locked")
                : ActionLockSupport.lockedMessage(level.getServer().overworld(), scope, researchlib$COMPRESS_COW);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(jar, 16)) {
                player.displayClientMessage(message, true);
            }
        }
    }
}
