package dev.youer.light.mixin;

import dev.youer.light.Engine;
import dev.youer.light.patches.starlight.light.*;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ThreadedLevelLightEngine.class)
abstract class ThreadedLight {
    // Replace only the PRE_UPDATE action. Youer retains ticket ownership,
    // task ordering, POST_UPDATE completion and waitForPendingTasks.
    @Redirect(method="lightChunk", at=@At(value="INVOKE",
        target="Lnet/minecraft/Util;name(Ljava/lang/Runnable;Ljava/util/function/Supplier;)Ljava/lang/Runnable;"))
    private Runnable light(Runnable original, java.util.function.Supplier<String> label, ChunkAccess chunk,
                           boolean lit) {
        StarLightInterface engine=((Engine)this).youer$getLight();
        if (engine==null) return original;
        return dev.youer.light.Timings.lighting(() -> {
            Boolean[] empty=StarLightEngine.getEmptySectionsForChunk(chunk);
            if (lit && chunk.getPersistedStatus().isOrAfter(ChunkStatus.LIGHT)) {
                engine.forceLoadInChunk(chunk,empty);
                engine.checkChunkEdges(chunk.getPos().x,chunk.getPos().z);
            } else {
                engine.lightChunk(chunk,empty);
            }
        }, lit);
    }
}
