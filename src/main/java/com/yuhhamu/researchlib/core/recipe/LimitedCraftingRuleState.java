package com.yuhhamu.researchlib.core.recipe;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * §81 (2026-10-31): remembers whether <b>ResearchLib itself</b> turned the {@code doLimitedCrafting}
 * game rule on for this world, so that turning {@code enable_vanilla_crafting_table_lock} back off
 * can undo it.
 *
 * <p>The bug this exists for: {@code ModEventHandler#onServerStarting} force-enabled
 * {@code doLimitedCrafting} whenever the config said so (§12.1), but nothing ever turned it back
 * off. Flipping the config to {@code false} therefore left the game rule stuck at {@code true}
 * while {@link VanillaRecipeLockSync} - which is what grants the "every recipe no research node
 * gates" baseline into the recipe book - stopped running entirely. The result was a world where a
 * huge number of perfectly ordinary recipes simply could not be crafted, with no indication why.</p>
 *
 * <p>An operator's own {@code /gamerule doLimitedCrafting true} must survive, so the flag records
 * provenance rather than just the previous value: only a {@code true} written by ResearchLib is
 * ever reverted. Persisted per world (attached to the overworld, the same layer as
 * {@code ResearchProgressSavedData}/{@code ResearchTreeSelectionSavedData}, §6.9) because the
 * config can change between two server launches - an in-memory flag would forget.</p>
 */
public final class LimitedCraftingRuleState extends SavedData {

    private static final String DATA_NAME = "research_lib_limited_crafting";
    private static final String KEY_FORCED_BY_MOD = "forced_by_research_lib";

    private boolean forcedByMod;

    public static LimitedCraftingRuleState get(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                LimitedCraftingRuleState::load,
                LimitedCraftingRuleState::new,
                DATA_NAME
        );
    }

    /** True if ResearchLib is the one that switched {@code doLimitedCrafting} on in this world. */
    public boolean forcedByMod() {
        return forcedByMod;
    }

    public void setForcedByMod(boolean value) {
        if (this.forcedByMod != value) {
            this.forcedByMod = value;
            setDirty();
        }
    }

    private static LimitedCraftingRuleState load(CompoundTag tag) {
        LimitedCraftingRuleState state = new LimitedCraftingRuleState();
        state.forcedByMod = tag.getBoolean(KEY_FORCED_BY_MOD);
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean(KEY_FORCED_BY_MOD, forcedByMod);
        return tag;
    }
}
