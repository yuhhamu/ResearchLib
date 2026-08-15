package com.yuuhamu.researchlib.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Custom {@link Toast} for a research node unlock (design doc §15.3). Modeled directly on vanilla's
 * {@code AdvancementToast} (javap-verified bytecode reference, 2026-08-15): same fixed 160x32
 * background (the {@link Toast} interface's default {@code width()}/{@code height()}, unchanged),
 * item icon rendered via {@code GuiGraphics#renderFakeItem} at (8,8), a heading line at (30,7) and
 * the node's title at (30,18), and the same one-shot {@code SoundEvents.UI_TOAST_CHALLENGE_COMPLETE}
 * sound play (guarded by {@link #playedSound}) that vanilla's advancement/challenge toasts use -
 * this is the concrete implementation of §15.3's decision to reuse the existing advancement-unlock
 * sound rather than ship a dedicated sound asset.
 *
 * <p>A direct {@link Toast} implementation (rather than reusing {@code SystemToast}) was chosen
 * because {@code SystemToast}'s {@code SystemToastIds} enum is a fixed, unextendable vanilla
 * enum (§15.3 API investigation finding) - there is no supported way to register a new toast
 * "kind" through it from another mod.</p>
 */
public class ResearchNodeUnlockToast implements Toast {

    private static final long DISPLAY_TIME_MS = 5000L;

    private final ResourceLocation icon;
    private final Component title;
    private boolean playedSound;

    public ResearchNodeUnlockToast(ResourceLocation icon, Component title) {
        this.icon = icon;
        this.title = title;
    }

    @Override
    public Visibility render(GuiGraphics guiGraphics, ToastComponent toastComponent, long timeSinceLastVisible) {
        guiGraphics.blit(TEXTURE, 0, 0, 0, 0, width(), height());

        guiGraphics.drawString(toastComponent.getMinecraft().font,
                Component.translatable("research_lib.toast.unlocked"), 30, 7, -256, false);
        guiGraphics.drawString(toastComponent.getMinecraft().font, title, 30, 18, -1, false);

        if (!playedSound && timeSinceLastVisible > 0L) {
            playedSound = true;
            toastComponent.getMinecraft().getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F));
        }

        Item item = BuiltInRegistries.ITEM.get(icon);
        guiGraphics.renderFakeItem(new ItemStack(item), 8, 8);

        return timeSinceLastVisible >= DISPLAY_TIME_MS ? Visibility.HIDE : Visibility.SHOW;
    }
}
