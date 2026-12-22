package com.yuhhamu.researchlib.core.compat.jade;

import com.mojang.logging.LogUtils;
import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.compat.vanilla.VanillaStationCraftGate;
import com.yuhhamu.researchlib.core.compat.whoputitthere.WhoPutItTherePlacerLookup;
import com.yuhhamu.researchlib.core.data.ResearchDataManager;
import com.yuhhamu.researchlib.core.data.ResearchNode;
import com.yuhhamu.researchlib.core.lock.BrewingLockSupport;
import com.yuhhamu.researchlib.core.lock.ResearchBrewingIndex;
import com.yuhhamu.researchlib.core.progress.ResearchProgressStore;
import com.yuhhamu.researchlib.core.progress.ResearchScopeResolver;
import com.yuhhamu.researchlib.core.recipe.ResearchRecipeIndex;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server half of the Jade integration: machines are gated by their <em>placer's</em> research, which
 * only the server knows. Reports the research nodes that block what the machine currently holds:
 * vanilla furnaces, campfires and brewing stands are judged here, other machines from the refusals in
 * {@link MachineLockRecorder}.
 */
enum MachineLockDataProvider implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    /** List of blocking node title keys; an empty string means no node can be named. */
    static final String LOCKS_KEY = "research_lib:locks";
    static final String UNKNOWN_OWNER_KEY = "research_lib:unknown_owner";

    private static final Logger LOGGER = LogUtils.getLogger();

    private String lastLogged = "";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        BlockEntity machine = accessor.getBlockEntity();
        if (!(accessor.getLevel() instanceof ServerLevel level) || machine == null) {
            return;
        }
        UUID scopeKey = WhoPutItTherePlacerLookup.placerScopeOf(level, machine.getBlockPos())
                .or(() -> ResearchScopeResolver.get().scopeForUnknownActor()).orElse(null);
        Set<String> titles = new LinkedHashSet<>();
        if (machine instanceof FurnaceBlockEntity furnace) {
            collectCooking(titles, level, scopeKey, furnace, RecipeType.SMELTING, furnace.getItem(0));
        } else if (machine instanceof BlastFurnaceBlockEntity furnace) {
            collectCooking(titles, level, scopeKey, furnace, RecipeType.BLASTING, furnace.getItem(0));
        } else if (machine instanceof SmokerBlockEntity furnace) {
            collectCooking(titles, level, scopeKey, furnace, RecipeType.SMOKING, furnace.getItem(0));
        } else if (machine instanceof CampfireBlockEntity campfire) {
            for (ItemStack stack : campfire.getItems()) {
                collectCooking(titles, level, scopeKey, campfire, RecipeType.CAMPFIRE_COOKING, stack);
            }
        } else if (machine instanceof BrewingStandBlockEntity stand) {
            collectBrewing(titles, level, scopeKey, stand);
        }
        boolean unknownOwner = !titles.isEmpty() && scopeKey == null;
        for (MachineLockRecorder.Stop stop : MachineLockRecorder.stops(level, machine)) {
            titles.add(blockingTitle(level, stop.scope(), ResearchRecipeIndex.revealersFor(stop.recipeId())));
            unknownOwner |= stop.scope() == null;
        }
        if (titles.isEmpty()) {
            return;
        }
        ListTag list = new ListTag();
        for (String title : titles) {
            list.add(StringTag.valueOf(title));
        }
        data.put(LOCKS_KEY, list);
        data.putBoolean(UNKNOWN_OWNER_KEY, unknownOwner);
        String summary = machine.getBlockPos().toShortString() + " " + titles + " unknownOwner=" + unknownOwner;
        if (!summary.equals(lastLogged)) {
            lastLogged = summary;
            LOGGER.debug("research_lib: Jade reports locked machine at {}", summary);
        }
    }

    private static <C extends Container, T extends Recipe<C>> void collectCooking(
            Set<String> titles, ServerLevel level, @Nullable UUID scopeKey, BlockEntity machine,
            RecipeType<T> type, ItemStack input) {
        if (input.isEmpty()) {
            return;
        }
        @SuppressWarnings("unchecked")
        C container = (C) new SimpleContainer(input);
        Optional<T> recipe = level.getRecipeManager().getRecipeFor(type, container, level);
        if (recipe.isEmpty() || !VanillaStationCraftGate.isLocked(machine, recipe.get().getId())) {
            return;
        }
        titles.add(blockingTitle(level, scopeKey, ResearchRecipeIndex.revealersFor(recipe.get().getId())));
    }

    private static void collectBrewing(Set<String> titles, ServerLevel level, @Nullable UUID scopeKey,
                                       BrewingStandBlockEntity stand) {
        if (!ResearchLibServerConfig.enableBrewingLock() || ResearchBrewingIndex.gatedMatches().isEmpty()) {
            return;
        }
        ItemStack ingredient = stand.getItem(3);
        if (ingredient.isEmpty()) {
            return;
        }
        ResourceLocation ingredientId = ForgeRegistries.ITEMS.getKey(ingredient.getItem());
        for (int slot = 0; slot < 3; slot++) {
            ItemStack bottle = stand.getItem(slot);
            if (bottle.isEmpty()) {
                continue;
            }
            ItemStack output = BrewingRecipeRegistry.getOutput(bottle, ingredient);
            if (output.isEmpty()) {
                continue;
            }
            ResourceLocation base = ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(bottle));
            ResourceLocation result = ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(output));
            for (ResearchBrewingIndex.Match match : ResearchBrewingIndex.gatedMatches()) {
                if (match.ingredient().equals(ingredientId)
                        && match.basePotion().map(id -> id.equals(base)).orElse(true)
                        && match.resultPotion().map(id -> id.equals(result)).orElse(true)
                        && BrewingLockSupport.isKeyLocked(level.getServer().overworld(), scopeKey, match)) {
                    titles.add(blockingTitle(level, scopeKey, ResearchBrewingIndex.revealersFor(match)));
                }
            }
        }
    }

    /** Same pick as the action-lock message: a researchable revealer first, else the first locked one. */
    private static String blockingTitle(ServerLevel level, @Nullable UUID scopeKey, List<ResourceLocation> revealers) {
        ServerLevel overworld = level.getServer().overworld();
        String firstLocked = "";
        for (ResourceLocation nodeId : revealers) {
            ResearchNode node = ResearchDataManager.nodes().get(nodeId);
            if (node == null || scopeKey != null && ResearchProgressStore.isUnlocked(overworld, scopeKey, nodeId)) {
                continue;
            }
            if (scopeKey != null && ResearchProgressStore.prerequisitesMet(overworld, scopeKey, nodeId)) {
                return node.display().title();
            }
            if (firstLocked.isEmpty()) {
                firstLocked = node.display().title();
            }
        }
        return firstLocked;
    }

    @Override
    public ResourceLocation getUid() {
        return ResearchLibJadePlugin.UID;
    }
}
