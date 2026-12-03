package com.yuhhamu.researchlib.energy;

import com.yuhhamu.researchlib.core.ResearchEnergyHandler;
import net.minecraftforge.energy.EnergyStorage;

/**
 * <b>§81 (2026-10-31): UNUSED - kept as an extension point.</b> See
 * {@link ResearchEnergyHandler}'s own notice: the research lab holds a Forge {@code EnergyStorage}
 * directly, so nothing constructs this adapter. It stays because it is the reference shape a
 * non-Forge port's adapter would copy.
 *
 * <p>Forge adapter that exposes a Forge EnergyStorage as the platform-agnostic
 * ResearchEnergyHandler interface. This is the "adapter-energy-forge" layer
 * described in the design doc (section 7.2): the research lab block entity
 * depends only on ResearchEnergyHandler, never on Forge Energy types directly.
 */
public class ForgeEnergyHandlerAdapter implements ResearchEnergyHandler {

    private final EnergyStorage delegate;

    public ForgeEnergyHandlerAdapter(EnergyStorage delegate) {
        this.delegate = delegate;
    }

    public EnergyStorage getDelegate() {
        return delegate;
    }

    @Override
    public int getEnergyStored() {
        return delegate.getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored() {
        return delegate.getMaxEnergyStored();
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return delegate.receiveEnergy(maxReceive, simulate);
    }

    @Override
    public boolean canReceive() {
        return delegate.canReceive();
    }
}
