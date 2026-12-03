package com.yuhhamu.researchlib.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ItemCombinerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Accessor for {@code ItemCombinerMenu}'s {@code protected final Player player} field (design doc
 * §12.6, 2026-08-14).
 *
 * <p>{@code SmithingMenuMixin} originally tried {@code @Shadow} directly on {@code SmithingMenu} for
 * this field, which failed at server boot with
 * {@code InvalidMixinException: @Shadow field player was not located in the target class
 * net.minecraft.world.inventory.SmithingMenu}. The reason: Mixin's {@code @Shadow} can only see
 * fields declared in the exact bytecode of the {@code @Mixin} target class, not fields merely
 * inherited from a superclass — {@code player} is declared on {@code ItemCombinerMenu}
 * (verified via {@code javap} against the pinned Forge 47.4.6 official-mapped jar), and
 * {@code SmithingMenu} itself declares no {@code player} field of its own.</p>
 *
 * <p>The fix is this accessor-interface mixin targeting {@code ItemCombinerMenu} directly. Once
 * SpongePowered Mixin applies it, {@code ItemCombinerMenu} (and therefore every subclass instance,
 * including {@code SmithingMenu}, via ordinary Java inheritance) implements this interface, so
 * {@code SmithingMenuMixin} can read the field by casting {@code this} to
 * {@code ItemCombinerMenuAccessor} instead of shadowing it directly.</p>
 */
@Mixin(ItemCombinerMenu.class)
public interface ItemCombinerMenuAccessor {

    @Accessor("player")
    Player researchlib$getPlayer();
}
