package com.yuhhamu.researchlib.core.compat.mekanism;

import com.yuhhamu.researchlib.core.compat.generic.GenericCraftGate;
import mekanism.api.security.IOwnerObject;

import java.util.Optional;

public final class MekanismOwners {

    public static void register() {
        GenericCraftGate.registerOwnerResolver(entity -> entity instanceof IOwnerObject owned
                ? Optional.ofNullable(owned.getOwnerUUID())
                : Optional.empty());
    }

    private MekanismOwners() {
    }
}
