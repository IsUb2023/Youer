package dev.youer.light.chunks;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.function.LongFunction;
import java.util.function.Predicate;

/** Server-thread state for a single ChunkMap. No tickets or save futures are created here. */
public final class UnloadWindow<H> {
    private static final int MAX_GRACE = 64;
    private static final int MAX_BLOCKED = 128;
    private static final int SAMPLE = 128;

    @FunctionalInterface
    public interface Schedule<H> { void accept(long pos, H holder); }
    private record Entry<H>(H holder, long admitted) {}
    private final Long2ObjectLinkedOpenHashMap<Entry<H>> grace = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2ObjectLinkedOpenHashMap<H> blocked = new Long2ObjectLinkedOpenHashMap<>();
    private long pass;
    private int window = 2, outcomes, hits;
    private boolean pressure;
    private long delayed, reused, expired, held, released, overflow, bypassed;

    public void begin(boolean adaptive, int backlog) {
        ++pass;
        if (!adaptive) return;
        Runtime vm = Runtime.getRuntime();
        long used = vm.totalMemory() - vm.freeMemory();
        long max = vm.maxMemory();
        if (used >= max * 0.85 || backlog >= 2000) pressure = true;
        else if (used <= max * 0.70 && backlog < 1000) pressure = false;
    }

    public boolean delay(long key, H holder) {
        if (pressure) {
            bypassed++;
            return false;
        }
        if (grace.size() >= MAX_GRACE) {
            overflow++;
            return false;
        }
        grace.put(key, new Entry<>(holder, pass));
        delayed++;
        return true;
    }

    // Only successful removals from pendingUnloads on reactivation count as hits.
    public void reclaimed(long key, Object holder) {
        blocked.remove(key);
        Entry<H> previous = grace.remove(key);
        if (previous != null && previous.holder() == holder) {
            reused++;
            outcome(true);
        }
    }

    private void outcome(boolean hit) {
        if (hit) hits++;
        if (++outcomes < SAMPLE) return;
        if (hits >= SAMPLE / 4) window = Math.min(10, window + 1);
        else if (hits < SAMPLE / 16) window = Math.max(1, window - 1);
        outcomes = hits = 0;
    }

    public boolean deferRetry(long key, H holder) {
        if (blocked.get(key) == holder) return true;
        if (blocked.size() >= MAX_BLOCKED) {
            overflow++;
            return false;
        }
        blocked.put(key, holder);
        held++;
        return true;
    }

    public boolean pending() { return !blocked.isEmpty() || !grace.isEmpty(); }

    public void drain(boolean flush, LongFunction<H> pending,
                      Predicate<H> resume, Schedule<H> schedule) {
        // Count once. A generation-dependent retry cannot cycle in this pass.
        for (int i = blocked.size(); i > 0; i--) {
            long key = blocked.firstLongKey();
            H holder = blocked.get(key);
            if (pending.apply(key) != holder) {
                blocked.removeFirst();
            } else if (flush || resume.test(holder)) {
                blocked.removeFirst();
                released++;
                schedule.accept(key, holder);
            } else {
                blocked.getAndMoveToLast(key);
            }
        }
        while (!grace.isEmpty()) {
            long key = grace.firstLongKey();
            Entry<H> entry = grace.get(key);
            if (!flush && !pressure && pass - entry.admitted() < window) break;
            grace.removeFirst();
            if (pending.apply(key) != entry.holder()) continue;
            expired++;
            if (!flush && !pressure) outcome(false);
            schedule.accept(key, entry.holder());
        }
    }

    public boolean hasStats() {
        return pending() || (delayed | reused | expired | held | released | overflow | bypassed) != 0;
    }

    public String summary() {
        String line = "windowPasses=" + window + " delayed=" + delayed + " reused=" + reused
            + " expired=" + expired + " generationWaits=" + held + " resumed=" + released
            + " overflow=" + overflow + " pressureBypass=" + bypassed
            + " grace=" + grace.size() + " blocked=" + blocked.size();
        delayed = reused = expired = held = released = overflow = bypassed = 0;
        return line;
    }
}
