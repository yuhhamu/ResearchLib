package com.yuhhamu.researchlib.client.edit;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;

/**
 * §82: what {@link TreeEditController} needs from the tree screen it edits. An interface rather than
 * direct calls because the screen's camera, layout constants and node list are all private to it - the
 * controller only ever asks "which node is under this pixel" and "which slot is under this pixel".
 */
public interface TreeEditHost {

    Screen editScreen();

    Font editFont();

    int editScreenWidth();

    int editScreenHeight();

    /** Left edge of the canvas in screen pixels (everything to its left is the side panel). */
    int editCanvasLeft();

    /** The node drawn under the pixel, or null. */
    ResourceLocation editNodeAt(double mouseX, double mouseY);

    /** Top-left pixel and size of a drawn node: {@code [x, y, size]}, or null if it is not drawn. */
    int[] editNodeBox(ResourceLocation id);

    /** Where the node sits on the canvas right now: {@code [x slot, y slot]}, or null. */
    int[] editSlotOf(ResourceLocation id);

    /** The horizontal slot whose left edge is nearest the pixel. */
    int editSlotXAt(double screenX);

    /** The depth slot whose top edge is nearest the pixel. */
    int editSlotYAt(double screenY);

    /** Top-left pixel of slot ({@code x}, {@code y}). */
    int[] editSlotToScreen(int slotX, int slotY);

    boolean editSlotOccupied(int slotX, int slotY, ResourceLocation ignore);

    ResourceLocation editSelected();

    void editSelect(ResourceLocation id);

    /** True while a click-filter is showing a re-laid-out subset - slots mean nothing then. */
    boolean editBlocked();
}
