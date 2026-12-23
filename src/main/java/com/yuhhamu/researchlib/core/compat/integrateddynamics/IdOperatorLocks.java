package com.yuhhamu.researchlib.core.compat.integrateddynamics;

import com.yuhhamu.researchlib.core.lock.InstallLock;
import com.yuhhamu.researchlib.core.lock.ItemLockKind;
import com.yuhhamu.researchlib.core.lock.ResearchElementIndex;
import com.yuhhamu.researchlib.core.lock.VariantIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.cyclops.integrateddynamics.api.evaluate.operator.IOperator;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValue;
import org.cyclops.integrateddynamics.api.logicprogrammer.ILogicProgrammerElement;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeList;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeOperator;
import org.cyclops.integrateddynamics.core.logicprogrammer.OperatorLPElement;
import org.cyclops.integrateddynamics.core.logicprogrammer.ValueTypeListLPElement;
import org.cyclops.integrateddynamics.core.logicprogrammer.ValueTypeOperatorLPElement;

/**
 * Logic Programmer operators as install-lock ids: {@code <namespace>:operator/<name>}, e.g.
 * {@code integrateddynamics:operator/arithmetic_addition}. Covers both applying an operator and
 * writing it as a constant value (alone or inside a list).
 */
public final class IdOperatorLocks {

    private static final int MAX_LIST_ENTRIES = 1000;

    public static boolean isLocked(Player player, ILogicProgrammerElement element) {
        if (element instanceof OperatorLPElement operation) {
            return isLocked(player, operation.getOperator());
        }
        if (element instanceof ValueTypeOperatorLPElement constant) {
            return isLocked(player, constant.getValue(), 0);
        }
        if (element instanceof ValueTypeListLPElement list) {
            return isLocked(player, list.getValue(), 0);
        }
        return false;
    }

    private static boolean isLocked(Player player, IValue value, int depth) {
        if (value instanceof ValueTypeOperator.ValueOperator operator) {
            return isLocked(player, operator.getRawValue());
        }
        if (value instanceof ValueTypeList.ValueList<?, ?> list && depth < 8) {
            int seen = 0;
            for (Object entry : (Iterable<?>) list.getRawValue()) {
                if (++seen > MAX_LIST_ENTRIES) {
                    break;
                }
                if (entry instanceof IValue inner && isLocked(player, inner, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isLocked(Player player, IOperator operator) {
        if (operator == null) {
            return false;
        }
        ResourceLocation id = VariantIds.of("operator", operator.getUniqueName());
        return ResearchElementIndex.isItemGated(ItemLockKind.INSTALL, id) && InstallLock.isLockedFor(player, id);
    }

    private IdOperatorLocks() {
    }
}
