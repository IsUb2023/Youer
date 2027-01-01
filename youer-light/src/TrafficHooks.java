package dev.youer.light;

import java.util.concurrent.atomic.LongAdder;
import net.minecraft.server.level.ChunkHolder;

/** Optional hooks are specific to the three call sites in the dedicated server. */
public final class TrafficHooks {
    private TrafficHooks() {}

    public interface Candidates {
        void youer$invalidate();
        Iterable<ChunkHolder> youer$tickView();
    }

    public interface Holder {
        boolean youer$unloaded();
    }

    public interface Section {
        boolean youer$definitelyEmpty(Class<?> type);
    }

    public static final LongAdder LIGHT = new LongAdder();
    public static final LongAdder MISS = new LongAdder();
}
