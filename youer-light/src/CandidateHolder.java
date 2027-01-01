package dev.youer.light.mixin;

import dev.youer.light.TrafficHooks;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.level.*;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
abstract class CandidateHolder implements TrafficHooks.Holder {
    @Shadow @Final private static CompletableFuture<?> UNLOADED_LEVEL_CHUNK_FUTURE;
    @Shadow private volatile CompletableFuture<?> tickingChunkFuture;

    @Override public boolean youer$unloaded() {
        return tickingChunkFuture == UNLOADED_LEVEL_CHUNK_FUTURE;
    }

    // Only the two assignments in updateFutures change membership after construction.
    @Inject(method="updateFutures", at=@At(value="FIELD", opcode=Opcodes.PUTFIELD,
        target="Lnet/minecraft/server/level/ChunkHolder;tickingChunkFuture:Ljava/util/concurrent/CompletableFuture;"),
        require=2, allow=2)
    private void youer$invalidateBeforeWrite(ChunkMap owner, Executor executor, CallbackInfo ci) {
        ((TrafficHooks.Candidates)owner).youer$invalidate();
    }
}
