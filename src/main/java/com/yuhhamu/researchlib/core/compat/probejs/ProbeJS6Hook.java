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
import java.util.Set;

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
        for (Class<?> clazz : ResearchLibTypings.documentedClasses()) {
            List<ResearchLibTypings.Method> methods = ResearchLibTypings.METHODS.getOrDefault(clazz, List.of());
            Set<String> self = ResearchLibTypings.selfReturningMethods(clazz);
            event.transformDocument(clazz, doc -> retype(doc, methods, self));
        }
    }

    private static void retype(DocumentClass doc, List<ResearchLibTypings.Method> methods, Set<String> self) {
        for (DocumentMethod method : doc.methods) {
            if (!method.isStatic && self.contains(method.name + "/" + method.params.size())) {
                method.returns = new PropertyType.Native("this");
            }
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
