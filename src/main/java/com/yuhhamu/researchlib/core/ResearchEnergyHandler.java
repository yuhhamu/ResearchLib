package com.yuhhamu.researchlib.core;

/**
 * <b>§81 (2026-10-31): UNUSED - kept as an extension point.</b> Nothing in the mod references this
 * interface or its {@code ForgeEnergyHandlerAdapter} implementation: {@code ResearchLabBlockEntity}
 * holds a Forge {@code EnergyStorage} directly and exposes it through
 * {@code ForgeCapabilities.ENERGY}. The pair is deliberately retained rather than deleted, because
 * it is the §7.2 port that a Fabric / Team Reborn Energy build of ResearchLib would implement, and
 * a port starting from a blank file would have to re-derive the exact same four methods. Treat it as
 * API surface for that port, not as live code - and if the lab is ever rewritten to go through it,
 * delete this notice rather than leaving two stories in the tree.
 *
 * <p>Platform-agnostic energy handler abstraction intended for the research lab block.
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
