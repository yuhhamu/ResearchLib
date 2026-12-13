package com.yuhhamu.researchlib.core.compat.probejs;

import moe.wolfgirl.probejs.lang.java.clazz.ClassPath;
import moe.wolfgirl.probejs.lang.typescript.ScriptDump;
import moe.wolfgirl.probejs.lang.typescript.TypeScriptFile;
import moe.wolfgirl.probejs.lang.typescript.code.member.ClassDecl;
import moe.wolfgirl.probejs.lang.typescript.code.member.MethodDecl;
import moe.wolfgirl.probejs.lang.typescript.code.member.ParamDecl;
import moe.wolfgirl.probejs.lang.typescript.code.member.TypeDecl;
import moe.wolfgirl.probejs.lang.typescript.code.ts.Wrapped;
import moe.wolfgirl.probejs.lang.typescript.code.type.Types;
import moe.wolfgirl.probejs.plugin.ProbeJSPlugin;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * §97: ProbeJS 7.x ({@code moe.wolfgirl.probejs}). Not listed in {@code kubejs.plugins.txt} - a
 * ProbeJS 6 install could not load it - but added by {@link ProbeJSCompatPlugin} when 7.x is present.
 */
public class ProbeJS7Plugin extends ProbeJSPlugin {

    @Override
    public void addGlobals(ScriptDump dump) {
        if (!dump.scriptType.isServer()) {
            return;
        }
        Wrapped.Namespace special = new Wrapped.Namespace("Special");
        ResearchLibTypings.declarations().forEach((name, type) -> special.addCode(new TypeDecl(name, Types.primitive(type))));
        dump.addGlobal("research_lib", special);
    }

    @Override
    public void modifyClasses(ScriptDump dump, Map<ClassPath, TypeScriptFile> classes) {
        for (Class<?> clazz : ResearchLibTypings.documentedClasses()) {
            List<ResearchLibTypings.Method> methods = ResearchLibTypings.METHODS.getOrDefault(clazz, List.of());
            Set<String> self = ResearchLibTypings.selfReturningMethods(clazz);
            TypeScriptFile file = classes.get(new ClassPath(clazz));
            ClassDecl decl = file == null ? null : file.findCode(ClassDecl.class).orElse(null);
            if (decl == null) {
                continue;
            }
            for (MethodDecl method : decl.methods) {
                if (!method.isStatic && self.contains(method.name + "/" + method.params.size())) {
                    method.returnType = Types.THIS;
                }
                for (ResearchLibTypings.Method m : methods) {
                    if (m.name().equals(method.name) && m.params().size() == method.params.size()) {
                        apply(m.params(), method.params);
                    }
                }
            }
        }
    }

    private static void apply(List<ResearchLibTypings.Param> wanted, List<ParamDecl> params) {
        for (int i = 0; i < wanted.size(); i++) {
            ParamDecl param = params.get(i);
            param.name = wanted.get(i).name();
            if (wanted.get(i).type() != null) {
                param.type = Types.primitive(wanted.get(i).type());
            }
        }
    }
}
