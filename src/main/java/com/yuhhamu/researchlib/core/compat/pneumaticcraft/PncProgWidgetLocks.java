package com.yuhhamu.researchlib.core.compat.pneumaticcraft;

import com.yuhhamu.researchlib.config.ResearchLibServerConfig;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import me.desht.pneumaticcraft.common.drone.progwidgets.IProgWidget;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Drone programming pieces as install-lock ids: {@code <namespace>:progwidget/<name>}, e.g.
 * {@code pneumaticcraft:progwidget/dig}.
 */
public final class PncProgWidgetLocks {

    /** The ids in this program that some research locks at all, whoever is asking. */
    public static Set<ResourceLocation> gatedIds(List<IProgWidget> widgets) {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        if (!ResearchLibServerConfig.enableElementLock()) {
            return ids;
        }
        for (IProgWidget widget : widgets) {
            ResourceLocation type = widget.getTypeID();
            if (type == null) {
                continue;
            }
            ResourceLocation id = VariantIds.of("progwidget", type);
            if (ResearchElementIndex.isItemGated(ItemLockKind.INSTALL, id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private PncProgWidgetLocks() {
    }
}
