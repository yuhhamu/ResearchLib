package com.yuhhamu.researchlib.core.compat.kubejs;

import com.yuhhamu.researchlib.client.gui.MachineGuiContext;
import com.yuhhamu.researchlib.client.gui.MachineGuiHooks;
import dev.latvian.mods.kubejs.client.painter.Painter;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.network.chat.Component;

import java.util.List;

final class KubeJSMachineGuiListener implements MachineGuiHooks.Listener {

    @Override
    public void draw(MachineGuiContext ctx) {
        if ("background".equals(ctx.phase)) {
            var v = Painter.INSTANCE.getVariables();
            v.set("research_gui_open", 1);
            v.set("research_progress", ctx.progress);
            v.set("research_cycle", ctx.cycle);
            v.set("research_productivity", ctx.productivity);
            v.set("research_energy", ctx.energy);
            v.set("research_energy_capacity", ctx.energyCapacity);
            v.set("research_fuel", ctx.fuel);
            v.set("research_active", ctx.active ? 1 : 0);
            v.set("research_boost", ctx.boosting ? 1 : 0);
            v.set("research_qte", ctx.qte ? 1 : 0);
            v.set("research_gui_left", ctx.left);
            v.set("research_gui_top", ctx.top);
            v.set("research_gui_width", ctx.width);
            v.set("research_gui_height", ctx.height);
        }
        if (ResearchLibKubeJSEvents.DRAW_GUI.hasListeners()) {
            ResearchLibKubeJSEvents.DRAW_GUI.post(ScriptType.CLIENT, ctx.blockId, new MachineGuiEventJS(ctx, null));
        }
    }

    @Override
    public void tooltip(MachineGuiContext ctx, List<Component> lines) {
        if (ResearchLibKubeJSEvents.GUI_TOOLTIP.hasListeners()) {
            ResearchLibKubeJSEvents.GUI_TOOLTIP.post(ScriptType.CLIENT, ctx.blockId, new MachineGuiEventJS(ctx, lines));
        }
    }

    @Override
    public void closed(MachineGuiContext ctx) {
        Painter.INSTANCE.getVariables().set("research_gui_open", 0);
    }
}
