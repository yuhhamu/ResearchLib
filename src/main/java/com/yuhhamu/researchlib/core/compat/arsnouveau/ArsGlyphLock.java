package com.yuhhamu.researchlib.core.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.ANFakePlayer;
import com.hollingsworth.arsnouveau.api.event.SpellCastEvent;
import com.hollingsworth.arsnouveau.api.event.SpellResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.TileCaster;
import com.hollingsworth.arsnouveau.common.block.tile.RuneTile;
import com.hollingsworth.arsnouveau.common.crafting.recipes.GlyphRecipe;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import com.yuhhamu.researchlib.core.lock.ElementLockEventHandler;
import com.yuhhamu.researchlib.core.lock.ElementLockSupport;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A {@code use} element lock on a glyph item also stops spells containing that glyph. Players are
 * judged by their own research, turrets and runes by whoever placed them, mobs are left alone.
 */
public final class ArsGlyphLock {

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ArsGlyphLock::onCast);
        MinecraftForge.EVENT_BUS.addListener(ArsGlyphLock::onResolve);
    }

    private static void onCast(SpellCastEvent event) {
        if (isLocked(event.spell, event.context)) {
            event.setCanceled(true);
            notify(event.context.getUnwrappedCaster());
        }
    }

    /** Spell arrows and turret projectiles never post {@link SpellCastEvent}. */
    private static void onResolve(SpellResolveEvent.Pre event) {
        if (isLocked(event.spell, event.context)) {
            event.setCanceled(true);
            notify(event.context.getUnwrappedCaster());
        }
    }

    /** Learning from an Annotated Codex: also follows the scribe's table recipe locks of the glyph. */
    public static boolean isCopyLocked(Player player, AbstractSpellPart part) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        ResourceLocation glyph = gatedGlyph(part);
        if (glyph != null && ElementLockEventHandler.isItemLockedFor(serverPlayer, glyph, ItemLockKind.USE)) {
            return true;
        }
        boolean locked = false;
        for (Recipe<?> recipe : serverPlayer.serverLevel().getRecipeManager().getRecipes()) {
            if (recipe instanceof GlyphRecipe glyphRecipe && glyphRecipe.output.is(part.getGlyph())) {
                if (!GenericCraftGate.isLockedForPlayer(player, recipe.getId())) {
                    return false;
                }
                locked = true;
            }
        }
        return locked;
    }

    public static void notify(LivingEntity caster) {
        if (caster instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.displayClientMessage(Component.translatable("research_lib.element.locked_item"), true);
        }
    }

    private static boolean isLocked(Spell spell, SpellContext context) {
        if (!ResearchLibServerConfig.enableElementLock() || !(context.getUnwrappedCaster() != null
                && context.getUnwrappedCaster().level() instanceof ServerLevel)) {
            return false;
        }
        for (AbstractSpellPart part : spell.recipe) {
            ResourceLocation glyph = gatedGlyph(part);
            if (glyph != null && isLockedForCaster(context, glyph)) {
                return true;
            }
        }
        return false;
    }

    private static ResourceLocation gatedGlyph(AbstractSpellPart part) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(part.getGlyph());
        return id != null && ResearchElementIndex.isItemGated(ItemLockKind.USE, id) ? id : null;
    }

    private static boolean isLockedForCaster(SpellContext context, ResourceLocation glyph) {
        BlockEntity tile = context.getCaster() instanceof TileCaster caster ? caster.getTile() : context.castingTile;
        if (tile instanceof RuneTile rune && rune.uuid != null && tile.getLevel() instanceof ServerLevel level) {
            // a rune laid down by a turret belongs to the mod's fake player; that cast was already checked
            return !rune.uuid.equals(ANFakePlayer.getPlayer(level).getUUID())
                    && ElementLockSupport.isItemLocked(level.getServer().overworld(),
                    ResearchScopeResolver.get().resolveScopeKeyForPlayer(rune.uuid), glyph, ItemLockKind.USE);
        }
        if (tile != null) {
            return ElementLockSupport.isItemLockedFor(tile, glyph, ItemLockKind.USE);
        }
        return context.getUnwrappedCaster() instanceof ServerPlayer player
                && ElementLockEventHandler.isItemLockedFor(player, glyph, ItemLockKind.USE);
    }

    private ArsGlyphLock() {
    }
}
