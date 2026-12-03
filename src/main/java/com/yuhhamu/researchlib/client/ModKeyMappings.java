package com.yuhhamu.researchlib.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

/** Design doc §6.4: the tree GUI can be opened at any time, not just in front of a lab block. */
public final class ModKeyMappings {

    public static final String CATEGORY = "key.categories.research_lib";

    public static final KeyMapping OPEN_RESEARCH_TREE = new KeyMapping(
            "key.research_lib.open_research_tree",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_J,
            CATEGORY
    );

    /**
     * §69 (F-3): temporarily shows/hides the research progress HUD. Bound to nothing by default -
     * the HUD is meant to be always-on (that is the entire point of F-3), so claiming a key on every
     * installation for a feature most players will never toggle would be rude; a player who does
     * want the toggle assigns it in Controls. The durable "off" switch is the client config.
     */
    public static final KeyMapping TOGGLE_RESEARCH_HUD = new KeyMapping(
            "key.research_lib.toggle_research_hud",
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY
    );

    private ModKeyMappings() {
    }
}
