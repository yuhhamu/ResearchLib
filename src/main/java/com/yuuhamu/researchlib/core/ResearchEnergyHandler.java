package com.yuuhamu.researchlib.core;

/**
 * Platform-agnostic energy handler abstraction used by the research lab block.
 * Implementations wrap a loader-specific energy API (Forge Energy on Forge/NeoForge,
 * Team Reborn Energy on Fabric) so that core logic never depends on a specific
 * loader's energy API directly. See design doc section 7.2 (Ports and Adapters).
 */
public interface ResearchEnergyHandler {

    int getEnergyStored();

    int getMaxEnergyStored();

    int receiveEnergy(int maxReceive, boolean simulate);

    boolean canReceive();
}
