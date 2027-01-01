package dev.youer.light.mixin;

import dev.youer.light.TrafficHooks;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value=EntitySection.class, priority=500)
abstract class SectionLookup {
    // The local consumer only checks emptiness and iterates. Never change public find() views.
    @Redirect(method="getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;",
        at=@At(value="INVOKE", target="Lnet/minecraft/util/ClassInstanceMultiMap;find(Ljava/lang/Class;)Ljava/util/Collection;"),
        require=0, expect=0, allow=1)
    private Collection<?> youer$find(ClassInstanceMultiMap<?> map, Class<?> type) {
        if (map.getClass() == ClassInstanceMultiMap.class
                && ((TrafficHooks.Section)map).youer$definitelyEmpty(type)) {
            TrafficHooks.MISS.increment();
            return Collections.emptyList();
        }
        return map.find(type);
    }
}
