package com.yuhhamu.researchlib.core.compat.irons;

import com.yuhhamu.researchlib.core.lock.ModActionLock;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import io.redspace.ironsspellbooks.api.events.InscribeSpellEvent;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.item.Scroll;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

/**
 * {@code <namespace>:spell/<path>} and {@code <namespace>:school/<path>} action locks for casting and
 * writing spells; either one being locked is enough. Mobs never post these player events.
 */
public final class IronsSpellLock {

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(IronsSpellLock::onPreCast);
        MinecraftForge.EVENT_BUS.addListener(IronsSpellLock::onInscribe);
    }

    private static void onPreCast(SpellPreCastEvent event) {
        ResourceLocation spell = ResourceLocation.tryParse(event.getSpellId());
        if (spell != null && deny(event.getEntity(), spell, event.getSchoolType().getId())) {
            event.setCanceled(true);
        }
    }

    private static void onInscribe(InscribeSpellEvent event) {
        if (deny(event.getEntity(), event.getSpellData().getSpell())) {
            event.setCanceled(true);
        }
    }

    /** The arcane anvil writes a scroll's spell onto gear, spell books and higher level scrolls. */
    public static boolean deniesAnvil(Player player, ItemStack input, ItemStack result) {
        if (!(input.getItem() instanceof Scroll) || !ISpellContainer.isSpellContainer(input)
                || !ISpellContainer.isSpellContainer(result)) {
            return false;
        }
        AbstractSpell spell = ISpellContainer.get(input).getSpellAtIndex(0).getSpell();
        return ISpellContainer.get(result).getIndexForSpell(spell) >= 0 && deny(player, spell);
    }

    /** The scroll forge: the same spell and school locks, on top of its scroll_forge recipe id. */
    public static boolean deniesForge(Player player, Object spell) {
        return spell instanceof AbstractSpell known && deny(player, known);
    }

    private static boolean deny(Player player, AbstractSpell spell) {
        return deny(player, spell.getSpellResource(), spell.getSchoolType().getId());
    }

    private static boolean deny(Player player, ResourceLocation spell, ResourceLocation school) {
        return ModActionLock.deny(player, VariantIds.of("spell", spell))
                || ModActionLock.deny(player, VariantIds.of("school", school));
    }

    private IronsSpellLock() {
    }
}
