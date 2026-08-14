package com.yuuhamu.researchlib.energy;

import net.minecraftforge.energy.EnergyStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForgeEnergyHandlerAdapterTest {

    @Test
    void delegatesToUnderlyingEnergyStorage() {
        EnergyStorage storage = new EnergyStorage(10000, 100, 100, 0);
        ForgeEnergyHandlerAdapter adapter = new ForgeEnergyHandlerAdapter(storage);

        assertEquals(0, adapter.getEnergyStored());
        assertEquals(10000, adapter.getMaxEnergyStored());
        assertTrue(adapter.canReceive());

        int received = adapter.receiveEnergy(50, false);

        assertEquals(50, received);
        assertEquals(50, adapter.getEnergyStored());
    }
}
