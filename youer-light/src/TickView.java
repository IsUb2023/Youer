package dev.youer.light.mixin;

import dev.youer.light.TrafficHooks;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value=ServerChunkCache.class, priority=500)
abstract class TickView {
    // Limit this to the loop that already filters by getTickingChunk before shuffling.
    @Redirect(method="tickChunks", at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ChunkMap;getChunks()Ljava/lang/Iterable;"),
        require=0, expect=0, allow=1)
    private Iterable<ChunkHolder> youer$tickView(ChunkMap map) {
        return ((TrafficHooks.Candidates)map).youer$tickView();
    }
}
