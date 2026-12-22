package com.yuhhamu.researchlib.client.emi;

import com.mojang.logging.LogUtils;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeDecorator;
import dev.emi.emi.api.widget.WidgetHolder;
import org.slf4j.Logger;

/**
 * Adds a {@link LockedRecipeWidget} to every EMI recipe that research could lock. Whether the recipe
 * is locked right now is decided by the widget each frame, so finishing a research needs no EMI
 * reload.
 */
final class LockedRecipeDecorator implements EmiRecipeDecorator {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void decorateRecipe(EmiRecipe recipe, WidgetHolder widgets) {
        RecipeLockTarget target;
        try {
            target = RecipeLockTarget.of(recipe);
        } catch (RuntimeException e) {
            LOGGER.debug("research_lib: could not read the EMI recipe {}, no lock marker", recipe.getClass().getName(), e);
            return;
        }
        if (target == null) {
            return;
        }
        LOGGER.debug("research_lib: EMI lock marker attached to {} (locked: {})", target, target.isLocked());
        widgets.add(new LockedRecipeWidget(target, widgets.getWidth(), widgets.getHeight()));
    }
}
