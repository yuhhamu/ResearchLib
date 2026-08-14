package com.yuuhamu.researchlib.client;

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

    private ModKeyMappings() {
    }
}
