package dev.youer.light;

import jdk.jfr.*;

public final class Timings {
    private Timings() {}

    @Name("youer.ChunkWait") @Label("Main thread chunk wait")
    @Category("Youer") @Threshold("1 ms") @StackTrace(true)
    public static final class Wait extends Event {
        public String dimension;
        public String status;
        public boolean create;
    }

    @Name("youer.ChunkLight") @Label("Chunk lighting including queue")
    @Category("Youer") @Threshold("1 ms") @StackTrace(false)
    public static final class Light extends Event {
        public boolean alreadyLit;
        @Timespan(Timespan.NANOSECONDS) public long queueNanos;
        @Timespan(Timespan.NANOSECONDS) public long workNanos;
    }

    private static final EventType WAIT = EventType.getEventType(Wait.class);
    private static final EventType LIGHT = EventType.getEventType(Light.class);

    public static Wait waiting() {
        if (!WAIT.isEnabled()) return null;
        Wait event = new Wait();
        event.begin();
        return event;
    }

    public static Runnable lighting(Runnable work, boolean lit) {
        if (!LIGHT.isEnabled()) return work;
        Light event = new Light();
        event.alreadyLit = lit;
        event.begin();
        long queued = System.nanoTime();
        return () -> {
            long start = System.nanoTime();
            try { work.run(); }
            finally {
                event.queueNanos = start - queued;
                event.workNanos = System.nanoTime() - start;
                event.commit();
            }
        };
    }
}
