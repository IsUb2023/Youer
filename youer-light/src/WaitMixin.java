package dev.youer.light.mixin;

import dev.youer.light.Timings;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ServerChunkCache.class)
abstract class WaitMixin {
    @Shadow @Final public ServerLevel level;

    // managedBlock may execute useful work while waiting, including nested chunk requests.
    @Redirect(method={"getChunk", "getChunkFuture"}, at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;managedBlock(Ljava/util/function/BooleanSupplier;)V"),
        require=2, allow=2)
    private void youer$measure(@Coerce BlockableEventLoop<?> loop, BooleanSupplier done,
                               int x, int z, ChunkStatus status, boolean create) {
        var event = Timings.waiting();
        if (event == null) {
            loop.managedBlock(done);
            return;
        }
        try { loop.managedBlock(done); }
        finally {
            event.end();
            if (event.shouldCommit()) {
                event.dimension = level.dimension().location().toString();
                event.status = status.toString();
                event.create = create;
                event.commit();
            }
        }
    }
}
