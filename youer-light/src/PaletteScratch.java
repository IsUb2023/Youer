package dev.youer.light;

import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;

/** At most one 16 KiB block scratch array per packing thread. Never cache packed output. */
public final class PaletteScratch {
    private static final int BLOCKS = 4096;
    private static final ThreadLocal<PaletteScratch> LOCAL = ThreadLocal.withInitial(PaletteScratch::new);
    private int[] cells;
    private int depth;

    private PaletteScratch() {}

    public static int[] unpack(int size, BitStorage storage) {
        PaletteScratch slot = LOCAL.get();
        int[] values;
        if (++slot.depth == 1 && size == BLOCKS
                && (storage.getClass() == SimpleBitStorage.class || storage.getClass() == ZeroBitStorage.class)
                && storage.getSize() == BLOCKS) {
            if (slot.cells == null) slot.cells = new int[BLOCKS];
            values = slot.cells;
        } else {
            values = new int[size];
        }
        // Both supported implementations overwrite the complete array.
        // On an exceptional exit leave the slot unavailable, never reuse live data.
        storage.unpack(values);
        return values;
    }

    public static void release() {
        --LOCAL.get().depth;
    }
}
