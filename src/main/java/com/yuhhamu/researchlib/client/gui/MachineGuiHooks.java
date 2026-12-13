package com.yuhhamu.researchlib.client.gui;

import net.minecraft.network.chat.Component;

import java.util.List;

public final class MachineGuiHooks {

    public interface Listener {
        void draw(MachineGuiContext context);

        void tooltip(MachineGuiContext context, List<Component> lines);

        void closed(MachineGuiContext context);
    }

    private static final Listener NONE = new Listener() {
        @Override
        public void draw(MachineGuiContext context) {
        }

        @Override
        public void tooltip(MachineGuiContext context, List<Component> lines) {
        }

        @Override
        public void closed(MachineGuiContext context) {
        }
    };

    private static volatile Listener listener = NONE;

    public static void set(Listener l) {
        listener = l == null ? NONE : l;
    }

    public static Listener get() {
        return listener;
    }

    private MachineGuiHooks() {
    }
}
