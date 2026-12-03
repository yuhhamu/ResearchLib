package com.yuhhamu.researchlib.core.compat.probejs;

import com.mojang.logging.LogUtils;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.util.KubeJSPlugins;

import java.lang.reflect.Field;
import java.util.List;

/**
 * §97 (2026-12-03): ProbeJS typings for {@code ResearchLibEvents.define} and the {@code ResearchLib}
 * binding - suggestions for item / block selectors, the recipe filter object, action ids, packs, trees
 * and nodes. Listed in {@code kubejs.plugins.txt} with the {@code probejs} condition, so it only loads
 * with ProbeJS; it then picks the API of the installed line (7.x {@code moe.wolfgirl.probejs} or
 * 6.x {@code com.probejs}) and never loads the other one's classes.
 */
public class ProbeJSCompatPlugin extends KubeJSPlugin {

    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();

    private static final boolean V7 = present("moe.wolfgirl.probejs.plugin.ProbeJSPlugin");
    private static final boolean V6 = !V7 && present("com.probejs.features.plugin.ProbeJSEvents");

    public ProbeJSCompatPlugin() {
        if (V7) {
            // ProbeJS 7 only asks KubeJS plugins that extend its own plugin class. That class cannot be
            // named in kubejs.plugins.txt (it would fail to load under ProbeJS 6), so it is added to
            // KubeJS's plugin list here, while KubeJS is still filling that list.
            try {
                Field field = KubeJSPlugins.class.getDeclaredField("LIST");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<KubeJSPlugin> list = (List<KubeJSPlugin>) field.get(null);
                list.add(new ProbeJS7Plugin());
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOGGER.warn("ResearchLib: could not add the ProbeJS 7 typings: {}", e.toString());
            }
        }
    }

    @Override
    public void onServerReload() {
        if (V6) {
            ProbeJS6Hook.register();
        }
    }

    private static boolean present(String name) {
        try {
            Class.forName(name, false, ProbeJSCompatPlugin.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
