package dev.youer.light.mixin;

import dev.youer.light.TrafficHooks;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;

@Mixin(ChunkMap.class)
abstract class CandidateMap implements TrafficHooks.Candidates {
    @Shadow @Final public ServerLevel level;
    @Shadow public volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;
    @Shadow protected abstract Iterable<ChunkHolder> getChunks();

    @Unique private Object youer$visible;
    @Unique private List<ChunkHolder> youer$candidates;
    @Unique private int youer$size, youer$ticks, youer$builds, youer$hits;
    @Unique private long youer$skipped;
    @Unique private volatile boolean youer$foreignUpdates;

    @Override public void youer$invalidate() {
        if (!level.getServer().isSameThread()) {
            youer$foreignUpdates = true;
            return;
        }
        // Keep outstanding iterators intact; discard the reference.
        youer$visible = null;
        youer$candidates = null;
    }

    @Override public Iterable<ChunkHolder> youer$tickView() {
        if (!getClass().equals(ChunkMap.class) || !level.getServer().isSameThread())
            return getChunks();
        if (++youer$ticks == 1200) {
            System.getLogger("Youer Light").log(System.Logger.Level.INFO,
                "[Youer Traffic] " + level.dimension().location() + " builds=" + youer$builds
                + " hits=" + youer$hits + " skipped=" + youer$skipped
                + " offThread=" + youer$foreignUpdates + " lightTotal=" + TrafficHooks.LIGHT.sum()
                + " missTotal=" + TrafficHooks.MISS.sum());
            youer$ticks = youer$hits = youer$builds = 0;
            youer$skipped = 0;
        }
        var visible = visibleChunkMap;
        if (youer$foreignUpdates || youer$visible != visible || youer$size != visible.size()) {
            youer$visible = youer$foreignUpdates ? null : visible;
            youer$size = visible.size();
            youer$candidates = null;
            // Do not build a throwaway list when the visible map changes every tick.
            return getChunks();
        }
        if (youer$candidates != null) {
            ++youer$hits;
            youer$skipped += youer$size - youer$candidates.size();
            return youer$candidates;
        }
        if (youer$size < 64) return getChunks();
        ArrayList<ChunkHolder> kept = new ArrayList<>();
        int count = 0;
        for (ChunkHolder h : getChunks()) {
            ++count;
            // Subclasses (including plot holders) can supply ticking chunks independently.
            // Keep every real future, even an incomplete one. The caller still queries it.
            if (h.getClass() != ChunkHolder.class || !((TrafficHooks.Holder)h).youer$unloaded())
                kept.add(h);
        }
        if (youer$visible != visibleChunkMap || count != youer$size || youer$foreignUpdates)
            return getChunks();
        ++youer$builds;
        youer$candidates = kept;
        return kept;
    }
}
