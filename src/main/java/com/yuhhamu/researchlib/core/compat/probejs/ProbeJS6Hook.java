package com.yuhhamu.researchlib.core.compat.probejs;

import com.probejs.features.plugin.DocGenerationEventJS;
import com.probejs.features.plugin.ProbeJSEvents;
import com.probejs.jdoc.document.DocumentClass;
import com.probejs.jdoc.document.DocumentMethod;
import com.probejs.jdoc.property.PropertyParam;
import com.probejs.jdoc.property.PropertyType;
import dev.latvian.mods.kubejs.script.ScriptType;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * §97: ProbeJS 6.x ({@code com.probejs}). 6.x has no Java plugin API; it posts
 * {@code ProbeJSEvents.generateDoc} on {@code /probejs dump}, so a Java listener is added after every
 * server script load (a reload drops all listeners). Only touched when 6.x is installed.
 */
final class ProbeJS6Hook {

    private static WeakReference<Object> lastEvent = new WeakReference<>(null);

    static void register() {
        ProbeJSEvents.DOC_GEN.listenJava(ScriptType.SERVER, null, e -> {
            if (e instanceof DocGenerationEventJS event && lastEvent.get() != event) {
                lastEvent = new WeakReference<>(event);
                apply(event);
            }
            return null;
        });
    }

    private static void apply(DocGenerationEventJS event) {
        ResearchLibTypings.declarations().forEach((name, type) -> event.specialType(name, List.of(type)));
        ResearchLibTypings.METHODS.forEach((clazz, methods) -> event.transformDocument(clazz, doc -> retype(doc, methods)));
    }

    private static void retype(DocumentClass doc, List<ResearchLibTypings.Method> methods) {
        for (DocumentMethod method : doc.methods) {
            for (ResearchLibTypings.Method m : methods) {
                if (!m.name().equals(method.name) || m.params().size() != method.params.size()) {
                    continue;
                }
                for (int i = 0; i < m.params().size(); i++) {
                    PropertyParam old = method.params.get(i);
                    ResearchLibTypings.Param want = m.params().get(i);
                    PropertyType<?> type = want.type() == null ? old.getType() : new PropertyType.Native(want.type());
                    method.params.set(i, new PropertyParam(want.name(), type, old.isVarArg()));
                }
            }
        }
    }

    private ProbeJS6Hook() {
    }
}
