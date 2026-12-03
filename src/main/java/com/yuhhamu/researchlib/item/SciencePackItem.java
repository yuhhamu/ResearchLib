package com.yuhhamu.researchlib.item;

import com.yuhhamu.researchlib.core.pack.PackWear;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * §85 (2026-12-03, ユーザー要望「バニラ風の見た目にしてください」- 耐久バー): ResearchLib's own science
 * packs. The only thing they add over a plain {@link Item} is the durability bar of a partly-used
 * pack ({@link PackWear}), answered through vanilla's own {@code isBarVisible / getBarWidth /
 * getBarColor} - so the bar is drawn by vanilla's code, pixel for pixel the bar of a worn tool.
 *
 * <p>The packs stay non-damageable on purpose (no {@code Damage}, no Unbreaking/Mending, no anvil
 * repair); see {@link PackWear} for why. Packs of other mods named by a {@code research_conversion}
 * still get the same bar from {@code PackWearDecorator}.</p>
 */
public class SciencePackItem extends Item {

    public SciencePackItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return PackWear.get(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * PackWear.topRemainingFraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float left = Math.max(0.0F, PackWear.topRemainingFraction(stack));
        return Mth.hsvToRgb(left / 3.0F, 1.0F, 1.0F);
    }
}
