package dev.youer.light.mixin;

import dev.youer.light.TrafficHooks;
import java.util.List;
import net.minecraft.util.ClassInstanceMultiMap;
import org.spongepowered.asm.mixin.*;

@Mixin(ClassInstanceMultiMap.class)
abstract class SectionTypes implements TrafficHooks.Section {
    @Shadow @Final private List<?> allInstances;
    @Shadow @Final private Class<?> baseClass;

    @Override public boolean youer$definitelyEmpty(Class<?> type) {
        if (type == null || type == baseClass || !baseClass.isAssignableFrom(type)) return false;
        int n = allInstances.size();
        return n == 0 || (n == 1 && !type.isInstance(allInstances.get(0)));
    }
}
