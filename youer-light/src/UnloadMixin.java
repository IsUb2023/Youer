package dev.youer.light.mixin;

import dev.youer.light.chunks.UnloadWindow;
import dev.youer.light.Selection;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class UnloadMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;
    @Shadow @Final private LongSet toDrop;
    @Shadow @Final public ServerLevel level;
    @Shadow private void scheduleUnload(long pos, ChunkHolder holder) { throw new AssertionError(); }
    @Shadow private void processUnloads(BooleanSupplier time) { throw new AssertionError(); }

    @Unique private final UnloadWindow<ChunkHolder> youer$window = new UnloadWindow<>();
    @Unique private boolean youer$flushing;
    @Unique private int youer$passes;
    @Unique private int youer$quietPasses, youer$trimCalls, youer$trimFailures, youer$peakQueue;
    @Unique private int youer$unloadDepth;
    @Unique private long youer$drops, youer$reclaims, youer$retries, youer$stale;

    // During save-all and shutdown no extra work may depend on a later tick.
    @Redirect(method="saveAllChunks", at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ChunkMap;processUnloads(Ljava/util/function/BooleanSupplier;)V"), require=1)
    private void youer$flush(ChunkMap owner, BooleanSupplier time) {
        boolean before = youer$flushing;
        youer$flushing = true;
        try { processUnloads(time); }
        finally { youer$flushing = before; }
    }

    @Inject(method="processUnloads", at=@At("HEAD"), require=1)
    private void youer$drain(BooleanSupplier time, CallbackInfo ci) {
        if (Selection.COMPACT_DROPS) {
            ++youer$unloadDepth;
            int queued = toDrop.size();
            if (queued > 256) youer$quietPasses = 0;
            youer$peakQueue = Math.max(youer$peakQueue, queued);
        }
        youer$window.begin(Selection.ADAPTIVE, pendingUnloads.size());
        if (youer$window.pending()) {
            youer$window.drain(youer$flushing, pendingUnloads::get,
                h -> h.isReadyForSaving() || h.getSaveSyncFuture().isCompletedExceptionally(),
                this::scheduleUnload);
        }
    }

    @Inject(method="processUnloads", at=@At("RETURN"), require=1)
    private void youer$report(BooleanSupplier time, CallbackInfo ci) {
        // Fastutil iterator removals can leave a large bucket array behind.
        // Never rehash a live queue or touch a mod's replacement implementation.
        if (Selection.COMPACT_DROPS && --youer$unloadDepth == 0 && !youer$flushing
                && level.getServer().isSameThread() && toDrop.getClass() == LongOpenHashSet.class) {
            if (youer$quietPasses < 200) ++youer$quietPasses;
            if (youer$quietPasses >= 200 && toDrop.isEmpty()) {
                youer$quietPasses = 0;
                ++youer$trimCalls;
                // true also includes the already-small case.
                if (!((LongOpenHashSet) toDrop).trim(256)) ++youer$trimFailures;
            }
        }
        if (++youer$passes < 600 && !youer$flushing) return;
        youer$passes = 0;
        if (Selection.COMPACT_DROPS && (youer$peakQueue != 0 || youer$drops != 0)) {
            com.mojang.logging.LogUtils.getLogger().info(
                "[Youer Drops] {} peakQueue={} trimCalls={} trimFailures={}",
                level.dimension().location(), youer$peakQueue, youer$trimCalls, youer$trimFailures);
            youer$peakQueue = youer$trimCalls = youer$trimFailures = 0;
        }
        if ((youer$drops | youer$reclaims | youer$retries) == 0 && !youer$window.hasStats()) return;
        com.mojang.logging.LogUtils.getLogger().info(
            "[Youer Chunks] {} mode={} drops={} reclaims={} retries={} stale={} pending={} {}",
            level.dimension().location(), Selection.MODE, youer$drops, youer$reclaims,
            youer$retries, youer$stale, pendingUnloads.size(), youer$window.summary());
        youer$drops = youer$reclaims = youer$retries = youer$stale = 0;
    }

    @Redirect(method="updateChunkScheduling", at=@At(value="INVOKE",
        target="Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;remove(J)Ljava/lang/Object;"), require=1)
    private Object youer$reclaim(Long2ObjectLinkedOpenHashMap<ChunkHolder> from, long key) {
        ChunkHolder holder = from.remove(key);
        if (holder != null && from == pendingUnloads) {
            youer$reclaims++;
            youer$window.reclaimed(key, holder);
        }
        return holder;
    }

    @Redirect(method="processUnloads", at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ChunkMap;scheduleUnload(JLnet/minecraft/server/level/ChunkHolder;)V"), require=1)
    private void youer$drop(ChunkMap owner, long pos, ChunkHolder holder) {
        youer$drops++;
        if (Selection.ADAPTIVE && !youer$flushing && holder.isReadyForSaving()
                && !holder.getSaveSyncFuture().isCompletedExceptionally()
                && youer$window.delay(pos, holder)) return;
        scheduleUnload(pos, holder);
    }

    // Only the retry in the pinned Youer callback. Leave the save and unload body intact.
    @Redirect(method="lambda$scheduleUnload$12", at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ChunkMap;scheduleUnload(JLnet/minecraft/server/level/ChunkHolder;)V"), require=1)
    private void youer$retry(ChunkMap owner, long pos, ChunkHolder holder) {
        youer$retries++;
        if (pendingUnloads.get(pos) != holder) {
            youer$stale++;
            if (Selection.OPTIMIZE) return;
        } else if (Selection.OPTIMIZE && !youer$flushing) {
            var sync = holder.getSaveSyncFuture();
            if (sync.isDone() && !sync.isCompletedExceptionally() && !holder.isReadyForSaving()
                    && youer$window.deferRetry(pos, holder)) return;
        }
        scheduleUnload(pos, holder);
    }
}
