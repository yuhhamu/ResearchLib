package com.yuhhamu.researchlib.core.compat.kubejs;

import com.yuhhamu.researchlib.client.gui.MachineGuiHooks;

final class ClientGuiInstaller {

    static void install() {
        MachineGuiHooks.set(new KubeJSMachineGuiListener());
    }

    private ClientGuiInstaller() {
    }
}
