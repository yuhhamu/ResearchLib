package com.yuhhamu.researchlib.mixin;

import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.common.items.AnnotatedCodex;
import com.yuhhamu.researchlib.core.compat.arsnouveau.ArsGlyphLock;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collection;

/** A locked glyph is treated as already known, so it is neither learned nor counted as a use of the codex. */
@Mixin(value = AnnotatedCodex.class, remap = false)
public abstract class ArsCodexMixin {

    @Redirect(method = {"use", "m_7203_"}, at = @At(value = "INVOKE",
            target = "Ljava/util/Collection;contains(Ljava/lang/Object;)Z", ordinal = 1))
    private boolean researchlib$skipLocked(Collection<?> known, Object part, Level level, Player player,
                                           InteractionHand hand) {
        if (known.contains(part)) {
            return true;
        }
        if (part instanceof AbstractSpellPart glyph && ArsGlyphLock.isCopyLocked(player, glyph)) {
            ArsGlyphLock.notify(player);
            return true;
        }
        return false;
    }
}
